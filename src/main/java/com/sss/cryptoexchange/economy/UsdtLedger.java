package com.sss.cryptoexchange.economy;

import static com.sss.cryptoeconomy.DiagnosticProbe.reject;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.EnumMap;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.zip.CRC32;

import static java.nio.file.StandardOpenOption.CREATE;
import static java.nio.file.StandardOpenOption.READ;
import static java.nio.file.StandardOpenOption.WRITE;

/** World-scoped USDT journal. Run opening, mutations and closing on the storage worker. */
public final class UsdtLedger implements AutoCloseable {
    private static final int MAGIC = 0x50454331; // PEC1
    private static final int HEADER_SIZE = 3 * Integer.BYTES;
    private static final int LEGACY_RECORD_SIZE = 512;
    private static final int MAX_RECORD_SIZE = 2048; // bounded batch of at most 32 member UUIDs
    static final int HISTORY_LIMIT = 1000;
    static final int DISPLAY_CATEGORY_LIMIT = 200;
    private static final String WALLET_ZERO="0.00000000";
    private static final Duration MINUTE = Duration.ofMinutes(1);
    private static final Duration HOUR = Duration.ofHours(1);

    public enum Operation { SET, GIVE, TAKE, TRANSFER, PAYOUT, BUY_USDT, SELL_USDT, COMMIT_EMC, ABORT_EMC,
        CHAT_DELIVERED, SPOT_BUY, SPOT_SELL, SPOT_LIMIT, SPOT_ORDER, SPOT_CANCEL, SPOT_PEAK,
        FUT_OPEN, FUT_INCREASE, FUT_MARGIN, FUT_CLOSE, FUT_AUTO_CLOSE, FUT_LIQUIDATE, FUT_PROTECT,
        FUT_TRAIL, FUT_LIMIT, FUT_CANCEL_LIMIT, FUT_FILL_LIMIT, SPOT_TRANSFER, GAME_WALLET, MINING_CREDIT,
        SHOP_PURCHASE, SHOP_SALE, REALTY_PURCHASE, REALTY_REFUND,
        REALTY_FUND_ORDER, REALTY_CAPTURE_FEE, REALTY_RELEASE_FEE,
        ME_RESERVE, ME_CAPTURE, ME_RELEASE,
        TEAM_DEPOSIT, TEAM_WITHDRAW, TEAM_SHOP_BUY, TEAM_STUDY, TEAM_SALE_PIN, TEAM_SHOP_SALE, TEAM_OBLIGATION_PIN, TEAM_OBLIGATION_RELEASE, TEAM_SALE_RELEASE, TEAM_MERGE, TEAM_DISBAND }

    public record Balance(BigDecimal available, BigDecimal pending) {
        private static final Balance EMPTY = new Balance(BigDecimal.ZERO, BigDecimal.ZERO);

        private Balance credit(BigDecimal amount) {
            BigDecimal next = available.add(amount);
            if (next.compareTo(ExchangeRates.MAX_USDT) > 0) {
                throw new IllegalArgumentException("USDT balance limit exceeded");
            }
            return new Balance(next, pending);
        }

        private Balance fill(BigDecimal next) {
            BigDecimal moved = pending.min(ExchangeRates.MAX_USDT.subtract(next));
            return new Balance(next.add(moved), pending.subtract(moved));
        }

        private Balance debit(BigDecimal amount) {
            if (available.compareTo(amount) < 0) {
                throw new IllegalArgumentException("Insufficient available USDT");
            }
            return fill(available.subtract(amount));
        }
    }

    public record Entry(UUID id, Instant time, Operation operation, UUID player, UUID other, BigDecimal amount,
                        String details,UUID fundingTeam,UUID recipientTeam) {
        public Entry(UUID id, Instant time, Operation operation, UUID player, UUID other, BigDecimal amount) {
            this(id,time,operation,player,other,amount,null,null,null);
        }
        public Entry(UUID id, Instant time, Operation operation, UUID player, UUID other, BigDecimal amount,String details) {
            this(id,time,operation,player,other,amount,details,null,null);
        }
        Entry funded(UUID source,UUID target){
            return new Entry(id,time,operation,player,other,amount,details,source,target);
        }
    }

    private record Change(Entry entry, Balance first, Balance second, FuturesBook.Update futures,Map<UUID,Balance> merged) {
        Change(Entry entry, Balance first, Balance second) {this(entry,first,second,null,null);}
        Change(Entry entry, Balance first, Balance second,FuturesBook.Update futures){this(entry,first,second,futures,null);}
    }

    private final FileChannel journal;
    private final FileLock lock;
    private final Clock clock;
    private final Map<UUID, Balance> balances = new HashMap<>();
    // Separate namespace: a team ID can never become a player account or own another player's orders.
    private final Map<UUID, Balance> teamBalances = new HashMap<>();
    private final java.util.Set<UUID> closedTeams = new java.util.HashSet<>();
    private final Map<UUID, Entry> teamSalePins = new HashMap<>();
    private final Map<UUID, BigDecimal> teamIncoming = new HashMap<>();
    private final Map<UUID, ArrayDeque<Instant>> teamTransfers = new HashMap<>();
    private record FundingOrder(UUID actor,UUID id) {}
    private final Map<FundingOrder,UUID> spotFunding=new HashMap<>();
    private final Map<FundingOrder,UUID> futureFunding=new HashMap<>();
    private final Map<FundingOrder,UUID> realtyFunding=new HashMap<>();
    private final Map<UUID,BigDecimal> teamReserved=new HashMap<>();
    private final Map<UUID,Entry> teamObligations=new HashMap<>();

    private final Map<UUID, TradingStats> statistics = new HashMap<>();
    private record LegacyMiningKey(UUID player,MarketAsset asset) {}
    private final Map<LegacyMiningKey,BigDecimal> confirmedLegacyMining=new HashMap<>();
    private final Map<UUID,AchievementTradeBasis> achievementBooks=new HashMap<>();
    private AchievementTradeBasis achievementBook(UUID owner){
        return achievementBooks.computeIfAbsent(owner,unused->new AchievementTradeBasis());
    }
    synchronized BigDecimal achievementTradingProfit(UUID player){
        ensureReadable();
        var book=achievementBooks.get(player);
        return book==null?BigDecimal.ZERO:book.realized();
    }
    private final Map<UUID, MiningAchievementTotals> miningAchievementTotals = new HashMap<>();
    record MiningAchievementTotals(long receipts, BigDecimal valuedUsdt, boolean partial) {
        static final MiningAchievementTotals EMPTY = new MiningAchievementTotals(0,BigDecimal.ZERO,false);
        MiningAchievementTotals add(BigDecimal quantity, BigDecimal quote) {
            return new MiningAchievementTotals(receipts == Long.MAX_VALUE ? receipts : receipts+1,
                    quote == null ? valuedUsdt : valuedUsdt.add(quantity.multiply(quote)),partial || quote == null);
        }
    }
    synchronized MiningAchievementTotals miningAchievementTotals(UUID player) {
        ensureReadable(); return miningAchievementTotals.getOrDefault(player, MiningAchievementTotals.EMPTY);
    }
    /** Same effective supply used by the ownership rule, rounded to tradable units. */
    synchronized BigDecimal achievementSupply(MarketAsset asset, BigDecimal circulating) {
        ensureReadable();
        BigDecimal cap=spotLimits.getOrDefault(asset,circulating);
        return cap==null?null:cap.setScale(8,RoundingMode.DOWN);
    }
    synchronized boolean ownsEntireSupply(UUID player,MarketAsset asset,BigDecimal circulating) {
        BigDecimal cap=spotLimits.getOrDefault(asset,circulating),owned=spotBalance(player,asset);
        // Only representable units can be owned. A cap falling BELOW current holdings is not ownership.
        return cap!=null && cap.signum()>0 && owned.signum()>0
                && owned.compareTo(cap.setScale(8,RoundingMode.DOWN))==0
                && owned.compareTo(serverSpotHoldings(asset))==0;
    }
    private final Map<UUID,ShopFlows> shopFlows=new HashMap<>();
    record ShopTotals(BigDecimal received,BigDecimal spent,BigDecimal realtySpent){
        static final ShopTotals ZERO=new ShopTotals(BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal.ZERO);
        ShopTotals plus(ShopTotals other){return new ShopTotals(received.add(other.received),spent.add(other.spent),realtySpent.add(other.realtySpent));}
    }
    private static final class ShopFlows{
        final java.util.NavigableMap<Instant,ShopTotals> changes=new java.util.TreeMap<>();
        ShopTotals lifetime=ShopTotals.ZERO;
        void prune(Instant oldest){
            changes.headMap(oldest,false).clear();
        }
        void add(Entry entry,Instant oldest){
            prune(oldest);
            var zero=BigDecimal.ZERO;
            var delta=switch(entry.operation()){
                case SHOP_SALE -> new ShopTotals(entry.amount(),zero,zero);
                case SHOP_PURCHASE -> new ShopTotals(zero,entry.amount(),zero);
                case REALTY_PURCHASE -> new ShopTotals(zero,zero,entry.amount());
                default -> throw new IllegalStateException("Unexpected commerce receipt");
            };
            // Replay and late classification must affect the lifetime total, but need no
            // per-receipt sample if already outside all three displayed time windows.
            if(!entry.time().isBefore(oldest))changes.merge(entry.time(),delta,ShopTotals::plus);
            lifetime=lifetime.plus(delta);
        }
    }
    record HistoryRow(Entry entry, boolean alternate, MarketAsset asset, BigDecimal turnover, BigDecimal signedQuantity,
                      BigDecimal profit) {
        HistoryRow withStripe(boolean stripe){return new HistoryRow(entry,stripe,asset,turnover,signedQuantity,profit);}
    }
    private final LedgerDisplayHistory displayHistory = new LedgerDisplayHistory();

    private final com.sss.cryptoeconomy.ShopHistory.StampCache shopStampCache=new com.sss.cryptoeconomy.ShopHistory.StampCache();

    private void publishShopStamp(Entry entry){
        if(entry.operation()!=Operation.SHOP_PURCHASE&&entry.operation()!=Operation.SHOP_SALE)return;
        try{
            UUID receipt=entry.operation()==Operation.SHOP_SALE&&entry.details()!=null
                    ?UUID.fromString(entry.details()):entry.id();
            shopStampCache.add(new com.sss.cryptoeconomy.ShopHistory.Stamp(receipt,entry.player(),
                    entry.operation()==Operation.SHOP_PURCHASE,entry.amount().movePointRight(2).toBigIntegerExact(),
                    entry.time().toEpochMilli()));
        }catch(RuntimeException ignored){/* this auxiliary display cache cannot fail a recorded payment */}
    }

    com.sss.cryptoeconomy.ShopHistory.Stamp recentShopStamp(UUID receipt){return shopStampCache.get(receipt);}

    /** Exact immutable journal lookup, used only by the storage worker for rare old receipts and legacy details. */
    synchronized com.sss.cryptoeconomy.ShopHistory.Stamp verifiedShopStamp(UUID owner,UUID receipt){
        ensureReadable();
        var entry=entries.get(receipt);
        if(entry!=null&&(entry.operation()==Operation.TEAM_SHOP_BUY||entry.operation()==Operation.TEAM_SHOP_SALE)){
            if(!owner.equals(entry.player())||entry.amount().signum()<=0)return null;
            return new com.sss.cryptoeconomy.ShopHistory.Stamp(receipt,owner,entry.operation()==Operation.TEAM_SHOP_BUY,
                    entry.amount().movePointRight(2).toBigIntegerExact(),entry.time().toEpochMilli());
        }
        if(entry!=null&&entry.operation()!=Operation.SHOP_PURCHASE&&entry.operation()!=Operation.SHOP_SALE
                &&entry.operation()!=Operation.ME_CAPTURE){
            var classified=entries.get(shopClassificationId(receipt));
            if(classified!=null&&receipt.toString().equals(classified.details()))entry=classified;
        }
        if(entry==null||!owner.equals(entry.player())||entry.other()!=null||entry.amount().signum()<=0)return null;
        boolean purchase=entry.operation()==Operation.SHOP_PURCHASE||entry.operation()==Operation.ME_CAPTURE;
        if(!purchase&&entry.operation()!=Operation.SHOP_SALE)return null;
        return new com.sss.cryptoeconomy.ShopHistory.Stamp(receipt,owner,purchase,
                entry.amount().movePointRight(2).toBigIntegerExact(),entry.time().toEpochMilli());
    }

    synchronized com.sss.cryptoeconomy.ShopHistory.Result shopItemHistory(UUID owner,
            com.sss.cryptoeconomy.ShopHistory.Snapshot details){
        ensureReadable();
        var legacy=new ArrayList<com.sss.cryptoeconomy.ShopHistory.StampDetail>();
        for(var item:details.legacy().entrySet()){
            var stamp=verifiedShopStamp(owner,item.getKey());
            if(stamp==null)continue;
            long since=stamp.purchase()?details.sinceBuy():details.sinceSell();
            if(since>=0&&stamp.time()>=since)continue;
            legacy.add(new com.sss.cryptoeconomy.ShopHistory.StampDetail(stamp,item.getValue()));
        }
        var old=com.sss.cryptoeconomy.ShopHistory.legacyGroups(legacy);
        var purchases=new ArrayList<>(details.current().purchases());purchases.addAll(old.purchases());
        var sales=new ArrayList<>(details.current().sales());sales.addAll(old.sales());
        var newest=Comparator.comparingLong(com.sss.cryptoeconomy.ShopHistory.Row::time).reversed();
        purchases.sort(newest);sales.sort(newest);
        int limit=com.sss.cryptoeconomy.ShopHistory.LIMIT;
        return new com.sss.cryptoeconomy.ShopHistory.Result(
                purchases.subList(0,Math.min(limit,purchases.size())),sales.subList(0,Math.min(limit,sales.size())),
                details.current().partial()||old.partial());
    }

    synchronized List<HistoryRow> displayHistory(UUID player, String category, int offset) {
        ensureReadable();
        return displayHistory.page(player, category, offset);
    }

    private final Map<UUID, ArrayDeque<HistoryRow>> history = new HashMap<>();
    private final Map<UUID, BigDecimal> historyProfit = new HashMap<>();
    private final Map<UUID, Entry> entries = new HashMap<>();
    private record RealtyOrderKey(UUID owner, UUID order) {}
    private final Map<RealtyOrderKey, RealtyWallet.FeeState> realtyFeeStates = new HashMap<>();
    private final Map<UUID, BigDecimal> realtyReserved = new HashMap<>();
    // Durable ME holds reserve money from every wallet operation. An unresolved
    // external storage transfer is never refunded merely because the server stopped.
    private final Map<UUID, Entry> meHolds = new LinkedHashMap<>();
    private final Map<UUID, BigDecimal> meReserved = new HashMap<>();
    private final java.util.Set<UUID> recoveredMeHolds = new java.util.HashSet<>();
    private volatile long meRevision;
    private static final int MAX_ME_HOLDS = 2048;
    private static final int MAX_ME_NONTAIL_RELEASES = 250_000;
    private static final int RECENT_ME_TAIL_ABORTS = 2048;
    private record MeTail(long start, long end) {}
    private final Map<UUID, MeTail> meTail = new HashMap<>();
    // A bounded process-local acknowledgement cache, never a proof of delivery.
    private final LinkedHashMap<UUID, Entry> meRecentTailAborts = new LinkedHashMap<>();
    private int meNonTailReleases;
    private boolean meReleaseLimitLogged;
    private final Map<UUID, LinkedHashMap<UUID, Entry>> unreadTransfers = new HashMap<>();
    private final Map<UUID, EnumMap<MarketAsset, BigDecimal>> spotHoldings = new HashMap<>();
    private final Map<MarketAsset, BigDecimal> spotTotals = new EnumMap<>(MarketAsset.class);
    private final Map<MarketAsset, BigDecimal> spotLimits = new EnumMap<>(MarketAsset.class);
    private final Map<MarketAsset, BigDecimal> miningReservedTotals = new EnumMap<>(MarketAsset.class);
    private final Map<MarketAsset, Map<UUID, BigDecimal>> miningReserved = new EnumMap<>(MarketAsset.class);
    private final Map<UUID, LinkedHashMap<UUID, SpotOrder>> playerOrders = new HashMap<>();
    private final Map<MarketAsset, LinkedHashMap<UUID, SpotOrder>> marketOrders = new EnumMap<>(MarketAsset.class);
    private final FuturesBook futures = new FuturesBook();
    private final Map<UUID, Entry> prepared = new HashMap<>();
    private final Map<UUID, UUID> committedMarkers = new HashMap<>();
    private final Map<UUID, Entry> decisions = new HashMap<>();
    private final Map<UUID, ArrayDeque<Instant>> userOperations = new HashMap<>();
    private volatile boolean unusable;
    // Tick-thread advice only. Writes/reservations still consult authoritative state under the ledger monitor.
    private static final BigDecimal MINING_BASE_UNIT = BigDecimal.valueOf(1,8);
    private record SupplyView(BigDecimal override, BigDecimal committedAndReserved, BigDecimal minimumAvailableCap) {}
    private final java.util.concurrent.atomic.AtomicReferenceArray<SupplyView> supplyViews =
            new java.util.concurrent.atomic.AtomicReferenceArray<>(MarketAsset.values().length);

    public UsdtLedger(Path path) throws IOException {
        this(path, Clock.systemUTC());
    }

    /** Return a usable wallet only when both the journal and outstanding mining claims are restored. */
    static UsdtLedger openRestored(Path path, List<MiningWallet.Outstanding> outstanding) throws IOException {
        var opened = new UsdtLedger(path);
        try {
            opened.restoreMiningReservations(outstanding);
            return opened;
        } catch (RuntimeException failure) {
            try {
                opened.close();
            } catch (IOException closeError) {
                failure.addSuppressed(closeError);
            }
            throw failure;
        }
    }

    UsdtLedger(Path path, Clock clock) throws IOException {
        this.clock = clock;
        journal = FileChannel.open(path, CREATE, READ, WRITE);
        try {
            lock = journal.tryLock();
            if (lock == null) {
                throw new IOException("Exchange journal is already locked");
            }
            replay();
            recoveredMeHolds.addAll(meHolds.keySet());
            for (MarketAsset asset : MarketAsset.values()) publishSupplyView(asset);
            for (var iterator = userOperations.values().iterator(); iterator.hasNext();) {
                ArrayDeque<Instant> timestamps = iterator.next();
                expire(timestamps, clock.instant());
                if (timestamps.isEmpty()) {
                    iterator.remove();
                }
            }
        } catch (IOException | RuntimeException error) {
            try {
                journal.close();
            } catch (IOException closeError) {
                error.addSuppressed(closeError);
            }
            throw error;
        }
    }

    public synchronized Balance balance(UUID player) {
        ensureReadable();
        return balances.getOrDefault(player, Balance.EMPTY);
    }

    public synchronized List<Entry> history(UUID player, int offset, int limit) {
        return history(player, offset, limit, entry -> true);
    }

    synchronized List<Entry> history(UUID player, int offset, int limit, java.util.function.Predicate<Entry> filter) {
        return historyRows(player, offset, limit, filter).stream().map(HistoryRow::entry).toList();
    }

    synchronized List<HistoryRow> historyRows(UUID player, int offset, int limit, java.util.function.Predicate<Entry> filter) {
        ensureReadable();
        if (offset < 0 || limit < 1 || limit > HISTORY_LIMIT) {
            throw new IllegalArgumentException("Invalid history page");
        }
        ArrayDeque<HistoryRow> available = history.get(player);
        return available == null ? List.of() : available.stream().filter(row -> filter.test(row.entry())).skip(offset).limit(limit).toList();
    }

    synchronized BigDecimal historyProfit(UUID entry) { return historyProfit.get(entry); }

    synchronized List<ShopTotals> shopTotals(UUID player){
        ensureReadable();
        var flow=shopFlows.get(player);
        Instant now=clock.instant(),day=now.minus(Duration.ofDays(1)),week=now.minus(Duration.ofDays(7)),month=now.minus(Duration.ofDays(30));
        // The access fee is an older unique wallet receipt, not a construction order.
        // Look it up by owner once per stats query rather than hashing every gambling transaction.
        var access=entries.get(RealtyAccess.receipt(player));
        var paid=legacyRealtyAmount(access,player,true);
        boolean includeAccess=paid!=null && !entries.containsKey(realtyClassificationId(access.id()));
        ShopTotals fee=includeAccess?new ShopTotals(BigDecimal.ZERO,BigDecimal.ZERO,paid):ShopTotals.ZERO;
        ShopTotals daily=includeAccess&&!access.time().isBefore(day)?fee:ShopTotals.ZERO;
        ShopTotals weekly=includeAccess&&!access.time().isBefore(week)?fee:ShopTotals.ZERO;
        ShopTotals monthly=includeAccess&&!access.time().isBefore(month)?fee:ShopTotals.ZERO;
        if(flow==null)return List.of(daily,weekly,monthly,fee);
        flow.prune(month);
        for(var e:flow.changes.tailMap(month,true).entrySet()){
            if(!e.getKey().isBefore(day))daily=daily.plus(e.getValue());
            if(!e.getKey().isBefore(week))weekly=weekly.plus(e.getValue());
            monthly=monthly.plus(e.getValue());
        }
        return List.of(daily,weekly,monthly,flow.lifetime.plus(fee));
    }

    synchronized TradingStats.View stats(UUID player) {
        ensureReadable();
        var values = statistics.get(player);
        return values == null ? new TradingStats().view() : values.view();
    }

    synchronized BigDecimal spotCostBasis(UUID player, MarketAsset asset) {
        ensureReadable();
        var values = statistics.get(player);
        return values == null ? BigDecimal.ZERO : values.costBasis(asset);
    }

    private void ensureReadable() {
        if (unusable || !journal.isOpen()) {
            throw new IllegalStateException("Exchange journal is unavailable");
        }
    }

    public synchronized boolean apply(UUID id, Operation operation, UUID player, UUID other, BigDecimal amount)
            throws IOException {
        if (operation.ordinal() >= Operation.BUY_USDT.ordinal()) {
            throw new IllegalArgumentException("EMC transactions require a player checkpoint");
        }
        if (unusable || !journal.isOpen()) {
            throw new IOException("Exchange journal is unavailable");
        }
        Entry entry = new Entry(Objects.requireNonNull(id), clock.instant(), Objects.requireNonNull(operation),
                Objects.requireNonNull(player), other, normalize(operation, amount));
        return record(entry);
    }

    synchronized boolean transfer(UUID id, UUID sender, String senderName, UUID recipient, String recipientName,
                                  MarketAsset asset, BigDecimal amount, BigDecimal price) throws IOException {
        return transfer(id,sender,senderName,recipient,recipientName,asset,amount,price,false);
    }
    synchronized boolean transfer(UUID id,UUID sender,String senderName,UUID recipient,String recipientName,
                                  MarketAsset asset,BigDecimal amount,BigDecimal price,boolean free) throws IOException {
        return transfer(id,sender,senderName,recipient,recipientName,asset,amount,price,free,null,null);
    }
    synchronized boolean transfer(UUID id,UUID sender,String senderName,UUID recipient,String recipientName,
                                  MarketAsset asset,BigDecimal amount,BigDecimal price,boolean free,UUID sourceTeam,UUID targetTeam)throws IOException{
        var operation = asset == null ? Operation.TRANSFER : Operation.SPOT_TRANSFER;
        if(asset!=null){sourceTeam=null;targetTeam=null;}
        BigDecimal gross = normalize(operation, amount);
        var details = new TransferRecord(asset, senderName, recipientName, TransferTerms.of(gross, asset,free).fee(), price);
        return record(new Entry(id,clock.instant(),operation,sender,recipient,gross,details.encode()).funded(sourceTeam,targetTeam));
    }

    synchronized boolean transferAsset(UUID id, UUID sender, UUID recipient, MarketAsset asset, BigDecimal amount)
            throws IOException {
        return record(new Entry(id, clock.instant(), Operation.SPOT_TRANSFER, sender, recipient,
                tokenQuantity(amount, false).setScale(8), asset.name()));
    }

    synchronized boolean hasGameWalletChange(UUID id, UUID player) {
        ensureReadable();
        Entry previous = entries.get(id);
        return previous != null && player.equals(previous.player()) && (previous.operation() == Operation.GAME_WALLET
                || isRealtyWallet(previous.operation()) && previous.details() == null
                || previous.operation() == Operation.REALTY_FUND_ORDER);
    }

    /** Caller supplies the access-purpose receipt. It must identify this owner's positive debit, with no payout. */
    synchronized boolean hasGameWalletDebit(UUID id, UUID player) {
        ensureReadable();
        return legacyRealtyAmount(entries.get(id), player, true) != null;
    }

    synchronized void gameWallet(UUID id, UUID player, BigDecimal spend, BigDecimal payout) throws IOException {
        gameWallet(id,player,spend,payout,null);
    }
    synchronized void gameWallet(UUID id,UUID player,BigDecimal spend,BigDecimal payout,UUID team)throws IOException{
        ensureReadable();
        BigDecimal debit = normalize(Operation.GAME_WALLET, spend);
        BigDecimal credit = normalize(Operation.GAME_WALLET, payout);
        // Zero-delta losses still need a receipt so recovery never refunds a completed round.
        record(new Entry(Objects.requireNonNull(id), clock.instant(), Operation.GAME_WALLET,
                Objects.requireNonNull(player),null,debit,credit.toPlainString()).funded(team,null));
    }

    synchronized void realtyWallet(UUID id, UUID player, boolean purchase, BigDecimal value) throws IOException {
        realtyWallet(id,player,purchase,value,null);
    }
    synchronized void realtyWallet(UUID id,UUID player,boolean purchase,BigDecimal value,UUID team)throws IOException{
        ensureReadable();
        Objects.requireNonNull(id);
        Objects.requireNonNull(player);
        Operation operation = purchase ? Operation.REALTY_PURCHASE : Operation.REALTY_REFUND;
        BigDecimal normalized = normalize(operation, value);
        if (normalized.stripTrailingZeros().scale() > 2 || id.version() != 3)
            throw new IllegalArgumentException("Invalid realty receipt");
        Entry existing = entries.get(id);
        if (existing != null && existing.operation() == Operation.REALTY_FUND_ORDER) {
            if (!purchase || !player.equals(existing.player()) || existing.amount().compareTo(normalized) != 0
                    ||!Objects.equals(existing.fundingTeam(),team))
                throw new IllegalArgumentException("Operation ID is already in use");
            return;
        }
        if (existing != null && existing.operation() == Operation.GAME_WALLET) {
            BigDecimal legacy = legacyRealtyAmount(existing, player, purchase);
            if (legacy == null || legacy.compareTo(normalized) != 0||existing.fundingTeam()!=null||team!=null)
                throw new IllegalArgumentException("Operation ID is already in use");
            // A pre-upgrade order has already changed the balance. Recover only its history row.
            record(new Entry(realtyClassificationId(id), existing.time(), operation, player, null, normalized, id.toString()));
            return;
        }
        record(new Entry(id,clock.instant(),operation,player,null,normalized).funded(team,null));
    }

    synchronized RealtyWallet.UpgradePayment realtySpeedPayment(UUID id,UUID owner,BigDecimal value,boolean apply)
            throws IOException {
        return realtySpeedPayment(id,owner,value,true,apply);
    }

    synchronized RealtyWallet.UpgradePayment realtySpeedPayment(UUID id,UUID owner,BigDecimal value,boolean debit,boolean apply)
            throws IOException {
        return realtySpeedPayment(id,owner,value,debit,apply,null);
    }
    synchronized RealtyWallet.UpgradePayment realtySpeedPayment(UUID id,UUID owner,BigDecimal value,boolean debit,boolean apply,UUID team)throws IOException{
        ensureReadable();
        var operation=debit?Operation.REALTY_PURCHASE:Operation.REALTY_REFUND;
        Objects.requireNonNull(id);
        Objects.requireNonNull(owner);
        BigDecimal normalized = normalize(operation, value);
        if (normalized.signum() <= 0 || normalized.stripTrailingZeros().scale() > 2 || id.version() != 3)
            throw new IllegalArgumentException("Invalid realty speed receipt");
        Entry existing = entries.get(id);
        if(existing!=null){
            if(existing.operation()!=operation||existing.details()!=null
                    ||!owner.equals(existing.player())||existing.amount().compareTo(normalized)!=0||!Objects.equals(existing.fundingTeam(),team))
                throw new IllegalArgumentException("Realty speed receipt differs from the original");
            return RealtyWallet.UpgradePayment.APPLIED;
        }
        if(!apply)return RealtyWallet.UpgradePayment.ABSENT;
        if(debit&&freeUsdt(owner,team).compareTo(normalized)<0)return RealtyWallet.UpgradePayment.INSUFFICIENT;
        // Reuse the typed journal encoding, with a different order-scoped ID from the base purchase.
        realtyWallet(id,owner,debit,normalized,team);
        return RealtyWallet.UpgradePayment.APPLIED;
    }

    synchronized RealtyWallet.FeeState realtyOrderFeeState(UUID owner, UUID order) {
        ensureReadable();
        return realtyFeeStates.getOrDefault(new RealtyOrderKey(Objects.requireNonNull(owner),
                Objects.requireNonNull(order)), RealtyWallet.FeeState.ABSENT);
    }

    /** Atomically records the ordinary purchase and reserves, but does not spend, the order fee. */
    synchronized void fundRealtyOrder(UUID id, UUID owner, UUID order, BigDecimal base) throws IOException {
        fundRealtyOrder(id,owner,order,base,null);
    }
    synchronized void fundRealtyOrder(UUID id,UUID owner,UUID order,BigDecimal base,UUID team)throws IOException{
        ensureReadable();
        var op = Operation.REALTY_FUND_ORDER;
        record(new Entry(Objects.requireNonNull(id), clock.instant(), op, Objects.requireNonNull(owner),
                null,normalize(op,base),Objects.requireNonNull(order).toString()).funded(team,null));
    }

    synchronized void settleRealtyOrderFee(UUID owner, UUID order, boolean capture) throws IOException {
        ensureReadable();
        var op = capture ? Operation.REALTY_CAPTURE_FEE : Operation.REALTY_RELEASE_FEE;
        UUID id = RealtyWallet.orderFeeReceipt(Objects.requireNonNull(owner), Objects.requireNonNull(order), capture);
        Entry prior=entries.get(id);
        UUID team=prior==null?realtyFunding.get(new FundingOrder(owner,order)):prior.fundingTeam();
        record(new Entry(id,clock.instant(),op,owner,null,normalize(op,RealtyWallet.ORDER_FEE),order.toString()).funded(team,null));
    }

    private static boolean isRealtyFeeOperation(Operation operation) {
        return operation == Operation.REALTY_FUND_ORDER || operation == Operation.REALTY_CAPTURE_FEE
                || operation == Operation.REALTY_RELEASE_FEE;
    }

    private static boolean isRealtyWallet(Operation operation) {
        return operation == Operation.REALTY_PURCHASE || operation == Operation.REALTY_REFUND;
    }

    private static UUID realtyClassificationId(UUID receipt) { return uuidVersion(receipt, 9); }

    private static BigDecimal legacyRealtyAmount(Entry entry, UUID player, boolean purchase) {
        if (entry == null || entry.id().version() != 3 || entry.operation() != Operation.GAME_WALLET
                || !player.equals(entry.player()) || entry.other() != null || entry.details() == null) return null;
        BigDecimal credit = normalize(Operation.GAME_WALLET, new BigDecimal(entry.details()));
        BigDecimal debit = entry.amount();
        if (purchase && debit.signum() > 0 && credit.signum() == 0) return debit;
        if (!purchase && debit.signum() == 0 && credit.signum() > 0) return credit;
        return null;
    }

    private static boolean teamOperation(Operation op){
        return op==Operation.TEAM_DEPOSIT||op==Operation.TEAM_WITHDRAW||op==Operation.TEAM_SHOP_BUY
                ||op==Operation.TEAM_STUDY||op==Operation.TEAM_SALE_PIN||op==Operation.TEAM_SHOP_SALE||op==Operation.TEAM_OBLIGATION_PIN||op==Operation.TEAM_OBLIGATION_RELEASE||op==Operation.TEAM_SALE_RELEASE||op==Operation.TEAM_MERGE||op==Operation.TEAM_DISBAND;
    }

    synchronized BigDecimal teamUsdt(UUID team){
        ensureReadable();
        return teamBalances.getOrDefault(team,Balance.EMPTY).available();
    }
    synchronized boolean teamCanDisband(UUID team){
        Balance b=fundedBalance(team,team);
        return b.available().signum()==0&&b.pending().signum()==0&&teamUnobligated(team);
    }
    private boolean teamUnobligated(UUID team){
        return !closedTeams.contains(team)&&teamIncoming.getOrDefault(team,BigDecimal.ZERO).signum()==0
                &&teamReserved.getOrDefault(team,BigDecimal.ZERO).signum()==0
                &&!spotFunding.containsValue(team)&&!futureFunding.containsValue(team)&&!realtyFunding.containsValue(team)
                &&teamObligations.values().stream().noneMatch(entry->team.equals(entry.other()));
    }
    synchronized boolean teamDisbandPreflight(UUID team,UUID founder){
        ensureReadable();
        if(team==null||team.version()!=8||founder==null||founder.equals(team)||founder.equals(new UUID(0,0))
                ||!teamUnobligated(team)||prepared.containsKey(founder))return false;
        Balance shared=teamBalances.getOrDefault(team,Balance.EMPTY),personal=balance(founder);
        BigDecimal value=shared.available().add(shared.pending());
        return value.signum()==0||personal.available().add(personal.pending()).add(value).compareTo(ExchangeRates.MAX_USDT)<=0;
    }
    synchronized TeamWallet.Result teamDisband(UUID transition,UUID team,UUID founder)throws IOException{
        ensureReadable();if(transition==null||transition.version()!=4)return TeamWallet.Result.REJECTED;
        UUID id=UUID.nameUUIDFromBytes(("crypto_economy:team-disband:"+transition).getBytes(StandardCharsets.UTF_8));
        Entry entry=new Entry(id,clock.instant(),Operation.TEAM_DISBAND,founder,team,normalize(Operation.TEAM_DISBAND,BigDecimal.ZERO));
        Entry previous=entries.get(id);
        if(previous!=null)return previous.operation()==entry.operation()&&previous.player().equals(founder)&&Objects.equals(previous.other(),team)
                &&previous.amount().signum()==0&&previous.details()==null?TeamWallet.Result.APPLIED:TeamWallet.Result.CONFLICT;
        if(closedTeams.contains(team))return TeamWallet.Result.CONFLICT;
        if(!teamDisbandPreflight(team,founder))return TeamWallet.Result.REJECTED;
        record(entry);return TeamWallet.Result.APPLIED;
    }
    private Change evaluateDisband(Entry e){
        if(e.amount().signum()!=0||e.details()!=null||e.fundingTeam()!=null||e.recipientTeam()!=null||!teamDisbandPreflight(e.other(),e.player()))
            throw new IllegalArgumentException("Invalid team disband receipt");
        Balance shared=teamBalances.getOrDefault(e.other(),Balance.EMPTY),personal=balance(e.player());
        return new Change(e,personal.credit(shared.available().add(shared.pending())),Balance.EMPTY);
    }
    synchronized void teamTransfer(UUID id,UUID actor,UUID team,boolean withdraw,BigDecimal value)throws IOException{
        ensureReadable();
        var op=withdraw?Operation.TEAM_WITHDRAW:Operation.TEAM_DEPOSIT;
        record(new Entry(id,clock.instant(),op,actor,team,normalize(op,value)));
    }
    /** Membership transition IDs live in the mod-owned durable team file; UUIDs are sorted
     * so exact retries are stable independent of roster/map iteration order. */
    private static List<UUID> mergeMembers(UUID team,List<UUID> members){
        if(team==null||team.version()!=8||members==null||members.isEmpty()||members.size()>32)
            throw new IllegalArgumentException("Invalid merge roster");
        var sorted=new java.util.TreeSet<UUID>();
        for(UUID member:members)if(member==null||member.equals(team)||member.equals(new UUID(0,0))||!sorted.add(member))
            throw new IllegalArgumentException("Invalid merge member");
        return List.copyOf(sorted);
    }
    private static String mergeDetails(List<UUID> members){
        return String.join(",",members.stream().map(UUID::toString).toList());
    }
    private static List<UUID> mergeMembers(Entry e){
        if(e.details()==null||e.amount().signum()!=0||e.fundingTeam()!=null||e.recipientTeam()!=null)
            throw new IllegalArgumentException("Invalid merge receipt");
        var members=mergeMembers(e.other(),java.util.Arrays.stream(e.details().split(",",-1)).map(UUID::fromString).toList());
        if(!mergeDetails(members).equals(e.details())||!members.getFirst().equals(e.player()))
            throw new IllegalArgumentException("Noncanonical merge roster");
        return members;
    }
    synchronized boolean teamMergePreflight(UUID team,List<UUID> members){
        ensureReadable();
        return !closedTeams.contains(team)&&mergeMembers(team,members).stream().noneMatch(prepared::containsKey);
    }
    synchronized TeamWallet.Result teamMerge(UUID transition,UUID team,List<UUID> members)throws IOException{
        ensureReadable();
        if(transition==null||transition.equals(new UUID(0,0)))return TeamWallet.Result.REJECTED;
        var sorted=mergeMembers(team,members);
        UUID id=UUID.nameUUIDFromBytes(("crypto_economy:team-merge:"+transition).getBytes(StandardCharsets.UTF_8));
        var entry=new Entry(id,clock.instant(),Operation.TEAM_MERGE,sorted.getFirst(),team,normalize(Operation.TEAM_MERGE,BigDecimal.ZERO),mergeDetails(sorted));
        Entry previous=entries.get(id);
        if(previous!=null){
            return previous.operation()==entry.operation()&&previous.player().equals(entry.player())
                    &&Objects.equals(previous.other(),entry.other())&&Objects.equals(previous.details(),entry.details())
                    &&previous.amount().signum()==0?TeamWallet.Result.APPLIED:TeamWallet.Result.CONFLICT;
        }
        if(!teamMergePreflight(team,sorted))return TeamWallet.Result.REJECTED;
        record(entry);
        return TeamWallet.Result.APPLIED;
    }
    private Change evaluateMerge(Entry e){
        var members=mergeMembers(e);
        var balancesAfter=new LinkedHashMap<UUID,Balance>();
        BigDecimal transferred=BigDecimal.ZERO;
        for(UUID member:members){
            if(prepared.containsKey(member))throw new IllegalArgumentException("Personal wallet recovery pending");
            var personal=balance(member);
            BigDecimal reserved=reservedUsdt(member,null);
            // Old commitments remain entirely personal. Settled overflow is real money,
            // not a reservation: merge that too, without truncating to cents or MAX.
            if(reserved.signum()<0||personal.available().compareTo(reserved)<0)
                throw new IllegalArgumentException("Invalid personal reservation");
            transferred=transferred.add(personal.available().subtract(reserved)).add(personal.pending());
            balancesAfter.put(member,new Balance(reserved,BigDecimal.ZERO));
        }
        var shared=fundedBalance(e.player(),e.other());
        var next=clipTeamBalance(new Balance(shared.available(),shared.pending().add(transferred)),teamIncoming.getOrDefault(e.other(),BigDecimal.ZERO));
        return new Change(e,null,next,null,Map.copyOf(balancesAfter));
    }

    static UUID teamSalePinId(UUID receipt){
        return UUID.nameUUIDFromBytes(("crypto_economy:team-sale-pin:"+receipt).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
    synchronized void teamPinSale(UUID actor,UUID team,UUID receipt,BigDecimal value)throws IOException {
        ensureReadable();
        if(entries.containsKey(teamSaleReleaseId(receipt)))throw new IllegalArgumentException("Sale already released");
        record(new Entry(teamSalePinId(receipt),clock.instant(),Operation.TEAM_SALE_PIN,actor,team,
                normalize(Operation.TEAM_SALE_PIN,value),receipt.toString()));
    }
    synchronized boolean freshTeamSalePin(UUID actor,UUID team,UUID receipt,BigDecimal value)throws IOException{
        ensureReadable();
        if(entries.containsKey(receipt)||entries.containsKey(teamSalePinId(receipt))||entries.containsKey(teamSaleReleaseId(receipt)))
            return false;
        teamPinSale(actor,team,receipt,value);
        return true;
    }
    private static UUID teamSaleReleaseId(UUID receipt){
        return UUID.nameUUIDFromBytes(("crypto_economy:team-sale-release:"+receipt).getBytes(StandardCharsets.UTF_8));
    }
    /** Called only after authoritative native untouched proof, never merely absence of payment. */
    synchronized boolean teamReleaseSalePin(UUID actor,UUID team,UUID receipt,BigDecimal value)throws IOException{
        ensureReadable();
        if(team==null||entries.containsKey(receipt))return false;
        UUID id=teamSaleReleaseId(receipt);
        Entry previous=entries.get(id);
        if(previous!=null)
            return previous.operation()==Operation.TEAM_SALE_RELEASE&&actor.equals(previous.player())
                    &&team.equals(previous.other())&&value.compareTo(previous.amount())==0&&receipt.toString().equals(previous.details());
        Entry pin=teamSalePins.get(receipt);
        if(pin==null||!actor.equals(pin.player())||!team.equals(pin.other())||value.compareTo(pin.amount())!=0)return false;
        record(new Entry(id,clock.instant(),Operation.TEAM_SALE_RELEASE,actor,team,
                normalize(Operation.TEAM_SALE_RELEASE,value),receipt.toString()));
        return true;
    }
    synchronized boolean releaseProvenUntouchedSale(UUID actor,UUID receipt,BigDecimal value)throws IOException{
        ensureReadable();
        Entry pin=teamSalePins.get(receipt);
        Entry released=entries.get(teamSaleReleaseId(receipt));
        Entry source=pin!=null?pin:released;
        return source!=null&&teamReleaseSalePin(actor,source.other(),receipt,value);
    }
    synchronized java.util.List<TeamWallet.SalePin> pendingSalePins(UUID team){
        ensureReadable();
        return teamSalePins.entrySet().stream().filter(row->team.equals(row.getValue().other()))
                .map(row->new TeamWallet.SalePin(row.getValue().player(),row.getKey(),team,
                        row.getValue().amount().movePointRight(2).toBigIntegerExact(),row.getValue().time())).toList();
    }
    synchronized void teamShopSale(UUID actor,UUID team,UUID receipt,BigDecimal value)throws IOException {
        ensureReadable();
        record(new Entry(receipt,clock.instant(),Operation.TEAM_SHOP_SALE,actor,team,
                normalize(Operation.TEAM_SHOP_SALE,value)));
    }
    synchronized UUID teamSaleAccount(UUID receipt){
        ensureReadable();
        Entry applied=entries.get(receipt);
        if(applied!=null&&applied.operation()==Operation.TEAM_SHOP_SALE)return applied.other();
        Entry pin=teamSalePins.get(receipt);
        if(pin!=null)return pin.other();
        // A positively released pin is terminal, not a new unowned personal sale.
        // Keep its account identity even after capacity is returned to the treasury.
        Entry released=entries.get(teamSaleReleaseId(receipt));
        return released!=null&&released.operation()==Operation.TEAM_SALE_RELEASE
                &&receipt.toString().equals(released.details())?released.other():null;
    }
    synchronized UUID receiptFunding(UUID actor,UUID receipt){
        ensureReadable();
        Entry e=entries.get(receipt);
        if(e==null||!actor.equals(e.player()))throw new IllegalArgumentException("Unknown actor receipt");
        return teamOperation(e.operation())?e.other():e.fundingTeam();
    }
    synchronized UUID obligationFunding(UUID actor,UUID id){
        ensureReadable();
        Entry e=teamObligations.get(id);
        if(e==null)return null;
        if(!actor.equals(e.player()))throw new IllegalArgumentException("Obligation owner mismatch");
        return e.other();
    }
    private static UUID teamObligationId(UUID id,boolean release){
        return UUID.nameUUIDFromBytes(("crypto_economy:team-obligation:"+id+":"+release).getBytes(StandardCharsets.UTF_8));
    }
    synchronized boolean teamPinObligation(UUID actor,UUID team,UUID obligationId)throws IOException{
        ensureReadable();
        if(team==null)return true;
        if(entries.containsKey(teamObligationId(obligationId,true)))throw new IllegalArgumentException("Obligation already terminal");
        record(new Entry(teamObligationId(obligationId,false),clock.instant(),Operation.TEAM_OBLIGATION_PIN,actor,team,
                normalize(Operation.TEAM_OBLIGATION_PIN,BigDecimal.ONE),obligationId.toString()));
        return true;
    }
    synchronized boolean teamReleaseObligation(UUID actor,UUID team,UUID obligationId)throws IOException{
        ensureReadable();
        if(team==null)return true;
        Entry active=teamObligations.get(obligationId);
        if(active==null){
            Entry prior=entries.get(teamObligationId(obligationId,false));
            if(prior==null)return true;
            Entry terminal=entries.get(teamObligationId(obligationId,true));
            return terminal!=null&&actor.equals(terminal.player())&&team.equals(terminal.other());
        }
        record(new Entry(teamObligationId(obligationId,true),clock.instant(),Operation.TEAM_OBLIGATION_RELEASE,actor,team,
                normalize(Operation.TEAM_OBLIGATION_RELEASE,BigDecimal.ONE),obligationId.toString()));
        return true;
    }
    synchronized Balance fundedBalance(UUID actor,UUID team){
        ensureReadable();
        return team==null?balance(actor):teamBalances.getOrDefault(team,Balance.EMPTY);
    }
    synchronized BigDecimal freeUsdt(UUID actor,UUID team){
        return team==null?freeUsdt(actor):fundedBalance(actor,team).available().subtract(teamReserved.getOrDefault(team,BigDecimal.ZERO));
    }
    private BigDecimal reservedFunded(UUID actor,UUID team,UUID exceptSpot){
        if(team==null)return reservedUsdt(actor,exceptSpot);
        BigDecimal value=teamReserved.getOrDefault(team,BigDecimal.ZERO);
        if(exceptSpot!=null&&team.equals(spotFunding.get(new FundingOrder(actor,exceptSpot))))
            value=value.subtract(requireOrder(actor,exceptSpot).reservedUsdt());
        return value;
    }
    private void adjustTeamReserved(UUID team,BigDecimal delta){
        if(team==null||delta.signum()==0)return;
        teamReserved.compute(team,(k,old)->{
            BigDecimal next=(old==null?BigDecimal.ZERO:old).add(delta);
            if(next.signum()<0)throw new IllegalStateException("Negative treasury reservation");
            return next.signum()==0?null:next;
        });
    }
    private static Balance clipTeamBalance(Balance balance,BigDecimal incoming){
        BigDecimal cap=ExchangeRates.MAX_USDT.subtract(incoming);
        if(cap.signum()<0)throw new IllegalStateException("Team capacity exceeded");
        BigDecimal total=balance.available().add(balance.pending());
        BigDecimal available=total.min(cap);
        return new Balance(available,total.subtract(available));
    }
    private void storeFundedBalance(UUID actor,UUID team,Balance balance){
        if(team==null)balances.put(actor,balance);
        else teamBalances.put(team,clipTeamBalance(balance,teamIncoming.getOrDefault(team,BigDecimal.ZERO)));
    }
    private Change evaluateTeam(Entry e){
        if(e.operation()==Operation.TEAM_DISBAND)return evaluateDisband(e);
        if(closedTeams.contains(e.other()))throw new IllegalArgumentException("Closed treasury");
        if(e.operation()==Operation.TEAM_MERGE)return evaluateMerge(e);
        UUID actor=e.player(),team=e.other();
        BigDecimal value=e.amount();
        if(team==null||team.version()!=8||value.signum()<=0||value.stripTrailingZeros().scale()>2
                ||(e.operation()!=Operation.TEAM_SALE_PIN&&e.operation()!=Operation.TEAM_OBLIGATION_PIN
                &&e.operation()!=Operation.TEAM_OBLIGATION_RELEASE&&e.operation()!=Operation.TEAM_SALE_RELEASE&&e.details()!=null)||e.fundingTeam()!=null||e.recipientTeam()!=null)
            throw new IllegalArgumentException("Invalid team receipt");
        Balance personal=balance(actor),shared=teamBalances.getOrDefault(team,Balance.EMPTY);
        BigDecimal incoming=teamIncoming.getOrDefault(team,BigDecimal.ZERO);
        return switch(e.operation()){
            case TEAM_DEPOSIT -> {
                if(prepared.containsKey(actor)||shared.available().add(shared.pending()).add(incoming).add(value).compareTo(ExchangeRates.MAX_USDT)>0)
                    throw new IllegalArgumentException("Team deposit unavailable");
                yield new Change(e,debit(personal,freeUsdt(actor),value),shared.credit(value));
            }
            case TEAM_WITHDRAW -> {
                if(prepared.containsKey(actor))throw new IllegalArgumentException("Personal wallet recovery pending");
                yield new Change(e,personal.credit(value),debit(shared,freeUsdt(actor,team),value));
            }
            case TEAM_SHOP_BUY,TEAM_STUDY -> new Change(e,personal,debit(shared,freeUsdt(actor,team),value));
            case TEAM_SALE_PIN -> {
                if(e.details()==null)throw new IllegalArgumentException("Missing sale receipt");
                UUID sale=UUID.fromString(e.details());
                if(!sale.toString().equals(e.details())||!e.id().equals(teamSalePinId(sale))||entries.containsKey(sale)
                        ||teamSalePins.containsKey(sale)||shared.available().add(shared.pending()).add(incoming).add(value).compareTo(ExchangeRates.MAX_USDT)>0)
                    throw new IllegalArgumentException("Team sale cannot reserve capacity");
                yield new Change(e,personal,shared);
            }
            case TEAM_SALE_RELEASE -> {
                if(e.details()==null)throw new IllegalArgumentException("Missing release receipt");
                UUID sale=UUID.fromString(e.details());
                Entry pin=teamSalePins.get(sale);
                if(!e.id().equals(teamSaleReleaseId(sale))||entries.containsKey(sale)||pin==null
                        ||!actor.equals(pin.player())||!team.equals(pin.other())||value.compareTo(pin.amount())!=0)
                    throw new IllegalArgumentException("Unmatched sale release");
                yield new Change(e,personal,shared);
            }
            case TEAM_SHOP_SALE -> {
                Entry pin=teamSalePins.get(e.id());
                if(pin==null||!actor.equals(pin.player())||!team.equals(pin.other())||value.compareTo(pin.amount())!=0)
                    throw new IllegalArgumentException("Missing exact team sale pin");
                yield new Change(e,personal,shared.credit(value));
            }
            case TEAM_OBLIGATION_PIN,TEAM_OBLIGATION_RELEASE -> {
                UUID obligation=UUID.fromString(e.details());
                boolean release=e.operation()==Operation.TEAM_OBLIGATION_RELEASE;
                if(!e.id().equals(teamObligationId(obligation,release))||value.compareTo(BigDecimal.ONE)!=0)
                    throw new IllegalArgumentException("Invalid obligation marker");
                Entry prior=teamObligations.get(obligation);
                if(release?(prior==null||!actor.equals(prior.player())||!team.equals(prior.other())):prior!=null)
                    throw new IllegalArgumentException("Unmatched obligation");
                yield new Change(e,personal,shared);
            }
            default -> throw new IllegalArgumentException("Not a team operation");
        };
    }

    private void publishTeam(Change change){
        Entry e=change.entry();
        UUID team=e.other();
        switch(e.operation()){
            case TEAM_MERGE -> balances.putAll(change.merged());
            case TEAM_DISBAND -> {balances.put(e.player(),change.first());closedTeams.add(team); }
            case TEAM_DEPOSIT,TEAM_WITHDRAW -> {
                balances.put(e.player(),change.first());
                ArrayDeque<Instant> times=teamTransfers.computeIfAbsent(e.player(),unused->new ArrayDeque<>());
                Instant time=effectiveTime(times,e.time());expire(times,time);times.addLast(time);
            }
            case TEAM_SALE_PIN -> {
                teamSalePins.put(UUID.fromString(e.details()),e);
                teamIncoming.merge(team,e.amount(),BigDecimal::add);
            }
            case TEAM_SALE_RELEASE -> {
                teamSalePins.remove(UUID.fromString(e.details()));
                teamIncoming.compute(team,(key,total)->{
                    BigDecimal next=total.subtract(e.amount());return next.signum()==0?null:next;});
            }
            case TEAM_SHOP_SALE -> {
                teamSalePins.remove(e.id());
                teamIncoming.compute(team,(key,total)->{
                    BigDecimal next=total.subtract(e.amount());
                    return next.signum()==0?null:next;
                });
                publishTeamCommerce(e,Operation.SHOP_SALE);
            }
            case TEAM_SHOP_BUY -> publishTeamCommerce(e,Operation.SHOP_PURCHASE);
            case TEAM_OBLIGATION_PIN -> teamObligations.put(UUID.fromString(e.details()),e);
            case TEAM_OBLIGATION_RELEASE -> teamObligations.remove(UUID.fromString(e.details()));
            case TEAM_STUDY -> { }
            default -> throw new IllegalArgumentException("Not a team operation");
        }
        storeFundedBalance(e.player(),team,change.second());
    }
    private void publishTeamCommerce(Entry e,Operation op){
        // Personal action history, not a second payment. The durable entry still carries its real account.
        Entry display=new Entry(e.id(),e.time(),op,e.player(),null,e.amount()).funded(e.other(),null);
        statistics.computeIfAbsent(e.player(),unused->new TradingStats()).walletReceipt(display);
        countCommerceReceipt(display);
        addHistory(e.player(),display);
    }

    /** Exact typed receipt lookup. A conflicting ID is never mistaken for a missing payment. */
    synchronized ShopWallet.ReceiptState shopReceiptState(UUID owner,UUID receipt,ShopWallet.ReceiptKind kind,BigDecimal value) {
        ensureReadable();
        if(owner==null||receipt==null||kind==null||value==null||value.signum()<=0)
            return ShopWallet.ReceiptState.CONFLICT;
        var entry=entries.get(receipt);
        if(entry==null)return ShopWallet.ReceiptState.ABSENT;
        if(!owner.equals(entry.player()))return ShopWallet.ReceiptState.CONFLICT;
        if(teamOperation(entry.operation())){
            boolean exact=entry.other()!=null&&entry.amount().compareTo(value)==0&&switch(kind){
                case PURCHASE -> entry.operation()==Operation.TEAM_SHOP_BUY;
                case STUDY -> entry.operation()==Operation.TEAM_STUDY;
                case SALE -> entry.operation()==Operation.TEAM_SHOP_SALE;
            };
            return exact?ShopWallet.ReceiptState.APPLIED:ShopWallet.ReceiptState.CONFLICT;
        }
        if(entry.other()!=null)return ShopWallet.ReceiptState.CONFLICT;
        boolean exact=switch(kind) {
            case PURCHASE -> entry.operation()==Operation.SHOP_PURCHASE && entry.details()==null
                    && entry.amount().compareTo(value)==0;
            case SALE -> (entry.operation()==Operation.SHOP_SALE && entry.details()==null
                    && entry.amount().compareTo(value)==0)||hasLegacyShopSale(receipt,owner,value);
            case STUDY -> entry.operation()==Operation.GAME_WALLET && entry.amount().compareTo(value)==0
                    && entry.details()!=null && new BigDecimal(entry.details()).signum()==0;
        };
        return exact?ShopWallet.ReceiptState.APPLIED:ShopWallet.ReceiptState.CONFLICT;
    }

    /** Fresh-only debit while holding the same ledger monitor as the exact receipt check. */
    synchronized ShopWallet.MarketDebit shopDebitOnce(UUID owner,UUID receipt,ShopWallet.ReceiptKind kind,
                                                      BigDecimal value) throws IOException {
        return shopDebitOnce(owner,receipt,kind,value,null);
    }

    synchronized ShopWallet.MarketDebit shopDebitOnce(UUID owner,UUID receipt,ShopWallet.ReceiptKind kind,
                                                      BigDecimal value,UUID team) throws IOException {
        if(kind!=ShopWallet.ReceiptKind.PURCHASE&&kind!=ShopWallet.ReceiptKind.STUDY)
            return ShopWallet.MarketDebit.REJECTED;
        switch(shopReceiptState(owner,receipt,kind,value)){
            case APPLIED -> {reject("shop","debit","already_applied");return ShopWallet.MarketDebit.ALREADY;}
            case CONFLICT -> {reject("shop","debit","receipt_conflict");return ShopWallet.MarketDebit.CONFLICT;}
            case UNAVAILABLE -> {return ShopWallet.MarketDebit.RETRY;}
            case ABSENT -> { }
        }
        try {
            if(team!=null){
                Operation op=kind==ShopWallet.ReceiptKind.PURCHASE?Operation.TEAM_SHOP_BUY:Operation.TEAM_STUDY;
                record(new Entry(receipt,clock.instant(),op,owner,team,normalize(op,value)));
            }else if(kind==ShopWallet.ReceiptKind.PURCHASE)shopPurchase(receipt,owner,value);
            else gameWallet(receipt,owner,value,BigDecimal.ZERO);
            return ShopWallet.MarketDebit.NEW;
        }catch(IllegalArgumentException rejected){return ShopWallet.MarketDebit.REJECTED;}
    }

    synchronized void shopPurchase(UUID id,UUID player,BigDecimal value) throws IOException {
        ensureReadable();
        record(new Entry(Objects.requireNonNull(id),clock.instant(),Operation.SHOP_PURCHASE,
                Objects.requireNonNull(player),null,normalize(Operation.SHOP_PURCHASE,value)));
    }

    synchronized boolean hasLegacyShopSale(UUID id,UUID player,BigDecimal value) {
        ensureReadable();
        var previous=entries.get(id);
        return id.version()==3&&previous!=null&&previous.operation()==Operation.GAME_WALLET&&player.equals(previous.player())
                &&previous.amount().signum()==0&&previous.details()!=null
                &&new BigDecimal(previous.details()).compareTo(value)==0;
    }

    synchronized void shopSale(UUID id,UUID player,BigDecimal value) throws IOException {
        ensureReadable();
        if(teamSaleAccount(id)!=null)throw new IllegalArgumentException("Team sale requires its exact pinned settlement");
        BigDecimal normalized=normalize(Operation.SHOP_SALE,value);
        if(hasLegacyShopSale(id,player,normalized)){
            // Only a reserved sale that still carries the original shop operation UUID can prove this receipt.
            var previous=entries.get(id);
            record(new Entry(shopClassificationId(id),previous.time(),Operation.SHOP_SALE,
                    player,null,normalized,id.toString()));
            return;
        }
        if(!entries.containsKey(id)&&balance(player).available().add(normalized).compareTo(ExchangeRates.MAX_USDT)>0)
            throw new IllegalArgumentException("USDT balance limit exceeded");
        record(new Entry(Objects.requireNonNull(id),clock.instant(),Operation.SHOP_SALE,
                Objects.requireNonNull(player),null,normalized));
    }

    private static UUID shopClassificationId(UUID receipt) {return uuidVersion(receipt,8);}

    private static UUID uuidVersion(UUID receipt,int version){
        return new UUID((receipt.getMostSignificantBits()&~0xf000L)|((long)version<<12),receipt.getLeastSignificantBits());
    }

    synchronized BigDecimal miningCredit(UUID recipient, MarketAsset asset, BigDecimal paid,
                                         BigDecimal due, BigDecimal supply) throws IOException {
        return miningCredit(recipient,asset,paid,due,supply,null);
    }

    synchronized BigDecimal miningCredit(UUID recipient, MarketAsset asset, BigDecimal paid,
                                         BigDecimal due, BigDecimal supply, BigDecimal quote) throws IOException {
        ensureReadable();
        String key = recipient + ":" + asset + ":" + paid.stripTrailingZeros().toPlainString();
        UUID issuer = miningId("issuer:" + recipient + ":" + asset);
        UUID id = miningId(key + ":send");
        Entry previous = entries.get(id);
        if (previous != null) {
            boolean direct = previous.operation() == Operation.MINING_CREDIT && recipient.equals(previous.player());
            boolean legacy = previous.operation() == Operation.SPOT_TRANSFER && issuer.equals(previous.player())
                    && recipient.equals(previous.other());
            if ((!direct && !legacy) || (direct ? MiningReceiptValue.parse(previous.details()).asset() != asset : !asset.name().equals(previous.details())))
                throw new IllegalArgumentException("Mining checkpoint ID is already in use");
            return previous.amount();
        }
        Entry purchased = entries.get(miningId(key + ":issue"));
        if (purchased != null) {
            if (purchased.operation() != Operation.SPOT_BUY || !issuer.equals(purchased.player()))
                throw new IllegalArgumentException("Invalid legacy mining purchase");
            SpotAmount trade = spotAmount(purchased);
            if (trade.asset() != asset || trade.order() != null)
                throw new IllegalArgumentException("Invalid legacy mining purchase");
            transferAsset(id, issuer, recipient, asset, trade.tokens());
            consumeMiningReservation(recipient,asset,trade.tokens());
            publishSupplyView(asset);
            return trade.tokens();
        }
        BigDecimal amount = tokenQuantity(due, false).setScale(8);
        BigDecimal raw = rawSpotSupply(asset, supply);
        BigDecimal reserved = miningReserved.getOrDefault(asset, Map.of()).getOrDefault(recipient, BigDecimal.ZERO);
        if(reserved.signum()>0 && raw!=null){
            // A smaller admin cap can leave old valid claims queued. Fit the next receipt to the real remaining space.
            BigDecimal otherFree=availableSpotSupply(asset,supply).setScale(8,java.math.RoundingMode.DOWN);
            amount=amount.min(reserved.add(otherFree)).min(raw.setScale(8,java.math.RoundingMode.DOWN));
            if(amount.signum()==0)throw new IllegalArgumentException("Spot asset supply exhausted");
        }else requireSpotSupply(asset, amount, supply);
        record(new Entry(id, clock.instant(), Operation.MINING_CREDIT, recipient, null, amount, MiningReceiptValue.encode(asset,quote)));
        consumeMiningReservation(recipient,asset,amount);
        // Publish once holdings and the matching reservation have BOTH advanced.
        publishSupplyView(asset);
        return amount;
    }

    /** Old mining used a synthetic issuer buy followed by a checkpoint-keyed transfer. An
     * ordinary transfer, the synthetic purchase alone, or a retry is not a payout. The
     * synthetic purchase price was not a recorded market valuation. */
    private boolean confirmLegacyMining(Entry transfer,MarketAsset asset){
        if(!asset.name().equals(transfer.details()) || transfer.id().version()!=3) return false;
        UUID owner=transfer.other(),issuer=transfer.player();
        if(!miningId("issuer:"+owner+":"+asset).equals(issuer))return false;
        var index=new LegacyMiningKey(owner,asset);
        var paid=confirmedLegacyMining.getOrDefault(index,BigDecimal.ZERO);
        String key=owner+":"+asset+":"+paid.stripTrailingZeros().toPlainString();
        if(!transfer.id().equals(miningId(key+":send")))return false;
        Entry buy=entries.get(miningId(key+":issue"));
        if(buy==null||buy.operation()!=Operation.SPOT_BUY||!issuer.equals(buy.player()))return false;
        SpotAmount issue=spotAmount(buy);
        if(issue.asset()!=asset||issue.order()!=null||issue.tokens().compareTo(transfer.amount())!=0)return false;
        confirmedLegacyMining.put(index,paid.add(transfer.amount()));
        miningAchievementTotals.compute(owner,(id,total)->(total==null?MiningAchievementTotals.EMPTY:total).add(transfer.amount(),null));
        return true;
    }

    private static UUID miningId(String key) {
        return UUID.nameUUIDFromBytes(("project_mining:" + key).getBytes(StandardCharsets.UTF_8));
    }

    public synchronized BigDecimal spotBalance(UUID player, MarketAsset asset) {
        ensureReadable();
        var holdings = spotHoldings.get(player);
        return holdings == null ? BigDecimal.ZERO : holdings.getOrDefault(asset, BigDecimal.ZERO);
    }

    synchronized BigDecimal serverSpotHoldings(MarketAsset asset) {
        ensureReadable();
        return spotTotals.getOrDefault(asset, BigDecimal.ZERO);
    }

    synchronized BigDecimal availableSpotSupply(MarketAsset asset, BigDecimal circulating) {
        ensureReadable();
        BigDecimal raw=rawSpotSupply(asset,circulating);
        return raw==null?null:raw.subtract(miningReservedTotals.getOrDefault(asset,BigDecimal.ZERO)).max(BigDecimal.ZERO);
    }

    /** Published on each supply mutation. Never use to authorize an order or a mining reservation. */
    BigDecimal miningSupplyView(MarketAsset asset, BigDecimal circulating) {
        if (unusable || !journal.isOpen()) return null;
        SupplyView view = supplyViews.get(asset.ordinal());
        BigDecimal cap = view.override() == null ? circulating : view.override();
        return cap == null ? null : cap.subtract(view.committedAndReserved()).max(BigDecimal.ZERO);
    }

    /** Equivalent to testing free supply against one base unit, without per-rig decimal subtraction.
     * Advisory only: every acceptance still uses the authoritative, synchronized reservation. */
    int miningSupplyStatus(MarketAsset asset, BigDecimal circulating) {
        if (unusable || !journal.isOpen()) return 7;
        SupplyView view = supplyViews.get(asset.ordinal());
        BigDecimal cap = view.override() == null ? circulating : view.override();
        return cap == null ? 7 : cap.compareTo(view.minimumAvailableCap()) < 0 ? 6 : 0;
    }

    private void publishSupplyView(MarketAsset asset) {
        BigDecimal allocated = spotTotals.getOrDefault(asset, BigDecimal.ZERO)
                .add(miningReservedTotals.getOrDefault(asset, BigDecimal.ZERO));
        supplyViews.set(asset.ordinal(), new SupplyView(spotLimits.get(asset), allocated, allocated.add(MINING_BASE_UNIT)));
    }

    private BigDecimal rawSpotSupply(MarketAsset asset, BigDecimal circulating) {
        BigDecimal limit = spotLimits.getOrDefault(asset, circulating);
        return limit == null ? null : limit.subtract(serverSpotHoldings(asset)).max(BigDecimal.ZERO);
    }

    synchronized BigDecimal reserveMining(UUID recipient, MarketAsset asset, BigDecimal requested, BigDecimal supply){
        BigDecimal available=availableSpotSupply(asset,supply);
        if(available==null)return BigDecimal.ZERO;
        BigDecimal accepted=available.min(requested).setScale(8,java.math.RoundingMode.DOWN);
        if(accepted.signum()>0)addMiningReservation(recipient,asset,accepted);
        return accepted;
    }

    synchronized void restoreMiningReservations(java.util.List<MiningWallet.Outstanding> claims){
        for(var claim:claims){
            MarketAsset asset=MarketAsset.valueOf(claim.symbol());
            BigDecimal checkpoint=claim.paid(),due=claim.due();
            UUID issuer=miningId("issuer:"+claim.player()+":"+asset);
            // The journal can be newer than the world's claims save after an interrupted shutdown.
            while(due.signum()>0){
                Entry receipt=entries.get(miningId(claim.player()+":"+asset+":"+checkpoint.stripTrailingZeros().toPlainString()+":send"));
                if(receipt==null||receipt.amount().signum()<=0)break;
                if(receipt.operation()==Operation.MINING_CREDIT ? MiningReceiptValue.parse(receipt.details()).asset()!=asset : !asset.name().equals(receipt.details()))break;
                boolean valid=receipt.operation()==Operation.MINING_CREDIT&&claim.player().equals(receipt.player())
                        ||receipt.operation()==Operation.SPOT_TRANSFER&&issuer.equals(receipt.player())&&claim.player().equals(receipt.other());
                if(!valid)break;
                checkpoint=checkpoint.add(receipt.amount());
                due=due.subtract(receipt.amount());
            }
            if(due.signum()>0)addMiningReservation(claim.player(),asset,due);
        }
    }

    private void addMiningReservation(UUID recipient,MarketAsset asset,BigDecimal amount){
        miningReserved.computeIfAbsent(asset,ignored->new java.util.HashMap<>()).merge(recipient,amount,BigDecimal::add);
        miningReservedTotals.merge(asset,amount,BigDecimal::add);
        publishSupplyView(asset);
    }

    private void consumeMiningReservation(UUID recipient,MarketAsset asset,BigDecimal amount){
        var accounts=miningReserved.get(asset);
        if(accounts==null)return;
        BigDecimal prior=accounts.get(recipient);
        if(prior==null)return;
        BigDecimal consumed=prior.min(amount);
        if(prior.compareTo(consumed)==0)accounts.remove(recipient);
        else accounts.put(recipient,prior.subtract(consumed));
        miningReservedTotals.computeIfPresent(asset,(ignored,total)->total.subtract(consumed));
    }

    long meWalletRevision() { return unusable || !journal.isOpen() ? -1 : meRevision; }

    synchronized MeMarketWallet.Budget meBudget(UUID owner) {return meBudget(owner,null);}
    synchronized MeMarketWallet.Budget meBudget(UUID owner,UUID team){
        return new MeMarketWallet.Budget(meWalletRevision(),prepared.containsKey(owner)?BigInteger.ZERO:freeUsdt(owner,team).max(BigDecimal.ZERO).movePointRight(2).toBigInteger());
    }

    /** Returns only a positively persisted hold, never an old or ambiguous receipt. */
    synchronized MeMarketWallet.Hold meReserve(UUID owner, MeMarketWallet.Price price, long requested,
                                               String description) throws IOException {
        return meReserve(owner,price,requested,description,null);
    }
    synchronized MeMarketWallet.Hold meReserve(UUID owner,MeMarketWallet.Price price,long requested,String description,UUID team)throws IOException{
        ensureReadable();
        long count = price.affordable(freeUsdt(owner,team).movePointRight(2).toBigInteger(), requested);
        if (count <= 0 || prepared.containsKey(owner) || meHolds.size() >= MAX_ME_HOLDS) return null;
        if (meNonTailReleases >= MAX_ME_NONTAIL_RELEASES) {
            if (!meReleaseLimitLogged) {
                meReleaseLimitLogged = true;
                com.mojang.logging.LogUtils.getLogger().warn("ME market: generic transaction release archive limit reached. New generic reservations are paused; direct AE2 purchases and recovery decisions remain available. See /crypto_economy me_market recovery status.");
            }
            return null;
        }
        BigInteger cents = price.cost(count);
        UUID id = UUID.randomUUID();
        try {
            long start = journal.position();
            if (!record(new Entry(id, clock.instant(), Operation.ME_RESERVE, owner, null,
                    normalize(Operation.ME_RESERVE,new BigDecimal(cents,2)),MeMarketWallet.detail(description,count)).funded(team,null))) return null;
            meTail.put(id, new MeTail(start, journal.position()));
            return new MeMarketWallet.Hold(id, owner, count, cents);
        } catch (IllegalArgumentException denied) { return null; }
    }

    /** AE2's explicit MODULATE operation is final (not a NeoForge savepoint). */
    synchronized MeMarketWallet.Purchase meDirectPurchase(UUID owner,MeMarketWallet.Price price,long requested)throws IOException{
        return meDirectPurchase(owner,price,requested,null);
    }
    synchronized MeMarketWallet.Purchase meDirectPurchase(UUID owner,MeMarketWallet.Price price,long requested,UUID team)throws IOException{
        ensureReadable();
        long count = price.affordable(freeUsdt(owner,team).movePointRight(2).toBigInteger(), requested);
        if (count <= 0) return null;
        UUID receipt = UUID.nameUUIDFromBytes(("crypto_economy:me-direct:" + owner + ":" + UUID.randomUUID())
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        BigInteger cents = price.cost(count);
        return shopDebitOnce(owner,receipt,ShopWallet.ReceiptKind.PURCHASE,new BigDecimal(cents,2),team)
                == ShopWallet.MarketDebit.NEW ? new MeMarketWallet.Purchase(receipt, count) : null;
    }

    synchronized boolean meFinish(MeMarketWallet.Hold hold, boolean capture) throws IOException {
        ensureReadable();
        if (hold == null) return false;
        UUID id = MeMarketWallet.decisionId(hold.id(), capture);
        var operation = capture ? Operation.ME_CAPTURE : Operation.ME_RELEASE;
        var amount = normalize(operation, new BigDecimal(hold.cents(), 2));
        var existing = entries.get(id);
        if (existing != null)
            return existing.operation() == operation && existing.player().equals(hold.owner())
                    && existing.amount().equals(amount) && existing.details().equals(hold.id().toString());
        var active = meHolds.get(hold.id());
        if (active == null) {
            var aborted = capture ? null : meRecentTailAborts.get(hold.id());
            return aborted != null && aborted.player().equals(hold.owner()) && aborted.amount().equals(amount);
        }
        if (!active.player().equals(hold.owner()) || !active.amount().equals(amount)) return false;
        if (!capture && abortMeTail(active)) return true;
        record(new Entry(id,clock.instant(),operation,hold.owner(),null,amount,hold.id().toString()).funded(active.fundingTeam(),null));
        return true;
    }

    /**
     * A normal, positively aborted savepoint may discard its last durable reserve.
     * Only the exact tail can be removed; never rewrite/compact other receipts.
     * On disk failure, keep the in-memory hold and fail closed until journal replay.
     */
    private boolean abortMeTail(Entry active) throws IOException {
        var tail = meTail.get(active.id());
        if (tail == null || recoveredMeHolds.contains(active.id())) return false;
        try {
            if (journal.position() != tail.end() || journal.size() != tail.end()) return false;
            journal.truncate(tail.start());
            journal.position(tail.start());
            journal.force(true);
        } catch (IOException error) {
            unusable = true;
            throw error;
        }
        entries.remove(active.id());
        removeMeReservation(active.id(), active.player(), active.amount());
        meRecentTailAborts.put(active.id(), active);
        if (meRecentTailAborts.size() > RECENT_ME_TAIL_ABORTS)
            meRecentTailAborts.remove(meRecentTailAborts.keySet().iterator().next());
        meRevision++;
        if (hudFeed != null) {
            try {
                hudFeed.sample(this, active.player());
                if(active.fundingTeam()!=null)hudFeed.sampleTeam(this,active.fundingTeam());
            }
            catch (RuntimeException unavailable) { com.mojang.logging.LogUtils.getLogger().debug("ME hold HUD refresh unavailable", unavailable); }
        }
        return true;
    }

    private void removeMeReservation(UUID hold, UUID owner, BigDecimal value) {
        Entry active=meHolds.remove(hold);
        meTail.remove(hold);
        recoveredMeHolds.remove(hold);
        if(active!=null&&active.fundingTeam()!=null)adjustTeamReserved(active.fundingTeam(),value.negate());
        else meReserved.compute(owner, (id, amount) -> {
            BigDecimal left = amount.subtract(value);
            return left.signum() == 0 ? null : left;
        });
    }

    synchronized MeMarketWallet.Maintenance meMaintenance() {
        ensureReadable();
        return new MeMarketWallet.Maintenance(meNonTailReleases, MAX_ME_NONTAIL_RELEASES,
                recoveredMeHolds.size(), meNonTailReleases >= MAX_ME_NONTAIL_RELEASES);
    }

    synchronized List<MeMarketWallet.Recovery> meRecovery() {
        ensureReadable();
        return meHolds.values().stream().filter(entry -> recoveredMeHolds.contains(entry.id()))
                .map(entry -> new MeMarketWallet.Recovery(entry.id(), entry.player(),
                        entry.amount().movePointRight(2).toBigIntegerExact(), entry.details())).toList();
    }

    // Only holds recovered from the journal may be decided by an admin. A current
    // root or nested transaction can never have its reservation released by a command.
    synchronized boolean meRecover(UUID id, boolean capture) throws IOException {
        ensureReadable();
        var entry = meHolds.get(id);
        if (entry == null || !recoveredMeHolds.contains(id)) return false;
        return meFinish(new MeMarketWallet.Hold(id, entry.player(), 1,
                entry.amount().movePointRight(2).toBigIntegerExact()), capture);
    }

    synchronized BigDecimal freeUsdt(UUID player) {
        return balance(player).available().subtract(reservedUsdt(player, null));
    }

    synchronized List<FuturesPosition> futuresPositions(UUID owner) {
        ensureReadable();
        return futures.positions(owner);
    }

    synchronized List<FuturesBook.Limit> futuresLimits(UUID owner) {
        ensureReadable();
        return futures.limits(owner);
    }

    synchronized FuturesPosition futuresPosition(UUID owner, UUID id) {
        ensureReadable();
        return futures.position(owner, id);
    }

    synchronized FuturesBook.Limit futuresLimit(UUID owner, UUID id) {
        ensureReadable();
        return futures.limit(owner, id);
    }

    synchronized FuturesPosition openFuture(UUID owner, UUID id, MarketAsset asset, FuturesPosition.Side side,
                                            int leverage, BigDecimal margin, BigDecimal lastPrice) throws IOException {
        return openFuture(owner, id, asset, side, leverage, margin, lastPrice, BigDecimal.ZERO, BigDecimal.ZERO);
    }

    synchronized FuturesPosition openFuture(UUID owner, UUID id, MarketAsset asset, FuturesPosition.Side side,
                                            int leverage, BigDecimal margin, BigDecimal lastPrice, BigDecimal stop,
                                            BigDecimal take) throws IOException {
        return openFuture(owner,id,asset,side,leverage,margin,lastPrice,stop,take,null);
    }
    synchronized FuturesPosition openFuture(UUID owner,UUID id,MarketAsset asset,FuturesPosition.Side side,int leverage,
                                            BigDecimal margin,BigDecimal lastPrice,BigDecimal stop,BigDecimal take,UUID team)throws IOException{
        record(futureEntry(id,owner,Operation.FUT_OPEN,margin,id,asset,side,leverage,lastPrice,stop,take).funded(team,null));
        return futures.position(owner, id);
    }

    synchronized FuturesPosition increaseFuture(UUID owner, UUID id, BigDecimal amount, BigDecimal lastPrice)
            throws IOException {
        return increaseFuture(owner,id,amount,lastPrice,null);
    }
    synchronized FuturesPosition increaseFuture(UUID owner,UUID id,BigDecimal amount,BigDecimal lastPrice,UUID activeTeam)throws IOException{
        UUID team=futureFunding.get(new FundingOrder(owner,id));
        if(!Objects.equals(team,activeTeam))throw new IllegalArgumentException("Position belongs to another funding account");
        record(futureEntry(UUID.randomUUID(), owner, Operation.FUT_INCREASE, amount, id, lastPrice));
        return futures.position(owner, id);
    }

    synchronized FuturesPosition addFutureMargin(UUID owner, UUID id, BigDecimal amount) throws IOException {
        return addFutureMargin(owner,id,amount,null);
    }
    synchronized FuturesPosition addFutureMargin(UUID owner,UUID id,BigDecimal amount,UUID activeTeam)throws IOException{
        UUID team=futureFunding.get(new FundingOrder(owner,id));
        if(!Objects.equals(team,activeTeam))throw new IllegalArgumentException("Position belongs to another funding account");
        record(futureEntry(UUID.randomUUID(), owner, Operation.FUT_MARGIN, amount, id));
        return futures.position(owner, id);
    }

    synchronized void protectFuture(UUID owner, UUID id, FuturesPosition.Rule rule, BigDecimal threshold,
                                    BigDecimal mark) throws IOException {
        record(futureEntry(UUID.randomUUID(), owner, Operation.FUT_PROTECT, BigDecimal.ZERO, id, rule, mark, threshold));
    }

    synchronized void saveFutureLimit(FuturesBook.Limit limit) throws IOException {
        saveFutureLimit(limit,null);
    }
    synchronized void saveFutureLimit(FuturesBook.Limit limit,UUID activeTeam)throws IOException{
        var old=futures.limits(limit.owner()).stream().filter(l->l.id().equals(limit.id())).findFirst().orElse(null);
        if(old!=null&&!Objects.equals(futureFunding.get(new FundingOrder(limit.owner(),limit.id())),activeTeam))
            throw new IllegalArgumentException("Limit belongs to another funding account");
        record(futureEntry(UUID.randomUUID(),limit.owner(),Operation.FUT_LIMIT,limit.margin(),limit.id(),
                limit.asset(),limit.side(),limit.leverage(),limit.price(),limit.protection().stop(),limit.protection().take()).funded(activeTeam,null));
    }

    synchronized void cancelFutureLimit(UUID owner, UUID id) throws IOException {
        record(futureEntry(UUID.randomUUID(), owner, Operation.FUT_CANCEL_LIMIT, BigDecimal.ZERO, id));
    }

    synchronized Entry closeFuture(UUID owner, UUID id, BigDecimal lastPrice, BigDecimal mark) throws IOException {
        FuturesPosition position = futures.position(owner, id);
        return settleFuture(position, position.liquidatable(mark) ? Operation.FUT_LIQUIDATE : Operation.FUT_CLOSE,
                position.liquidatable(mark) ? mark : lastPrice);
    }

    private Entry settleFuture(FuturesPosition position, Operation operation, BigDecimal price) throws IOException {
        return settleFuture(position, operation, price, null);
    }

    private Entry settleFuture(FuturesPosition position, Operation operation, BigDecimal price, FuturesPosition.Rule reason)
            throws IOException {
        BigDecimal payout = operation == Operation.FUT_LIQUIDATE ? BigDecimal.ZERO : position.payout(price);
        Entry entry = reason == null ? futureEntry(UUID.randomUUID(), position.owner(), operation, payout, position.id(), price)
                : futureEntry(UUID.randomUUID(), position.owner(), operation, payout, position.id(), price, reason);
        record(entry);
        return entry;
    }

    synchronized List<Entry> processFutures(MarketAsset asset, java.util.function.Supplier<BigDecimal> markPrice,
                                           java.util.function.Supplier<BigDecimal> lastPrice) throws IOException {
        return processFutures(asset,markPrice,lastPrice,limit->true);
    }
    synchronized List<Entry> processFutures(MarketAsset asset,java.util.function.Supplier<BigDecimal> markPrice,
                                           java.util.function.Supplier<BigDecimal> lastPrice,java.util.function.Predicate<FuturesBook.Limit> allowed) throws IOException {
        var results = new java.util.ArrayList<Entry>();
        for (FuturesPosition position : futures.positions(asset)) {
            BigDecimal mark = markPrice.get();
            if (mark == null) {
                break;
            }
            var protection = position.triggeredRule(mark);
            if (position.liquidatable(mark)) {
                results.add(settleFuture(position, Operation.FUT_LIQUIDATE, mark));
            } else if (protection != null) {
                BigDecimal last = lastPrice.get();
                if (last != null && !prepared.containsKey(position.owner())) {
                    results.add(settleFuture(position, Operation.FUT_AUTO_CLOSE, last, protection));
                }
            } else if (position.advancesTrail(mark)) {
                record(futureEntry(UUID.randomUUID(), position.owner(), Operation.FUT_TRAIL, BigDecimal.ZERO,
                        position.id(), mark));
            }
        }
        for (FuturesBook.Limit limit : futures.limits(asset)) {
            if(!allowed.test(limit))continue;
            BigDecimal mark = markPrice.get();
            BigDecimal last = lastPrice.get();
            if (mark == null || last == null) {
                break;
            }
            if (!limit.executable(last) || prepared.containsKey(limit.owner()) || !futures.hasPositionSpace(limit.owner())) {
                continue;
            }
            var preview = FuturesPosition.open(limit.id(), limit.owner(), limit.asset(), limit.side(), limit.leverage(),
                    limit.margin(), last);
            try {
                preview = limit.protection().apply(preview);
            } catch (IllegalArgumentException invalidProtection) {
                continue;
            }
            if (!preview.liquidatable(mark) && !preview.protectedExit(mark)) {
                Entry fill = futureEntry(UUID.randomUUID(), limit.owner(), Operation.FUT_FILL_LIMIT, limit.margin(),
                        limit.id(), last);
                record(fill);
                results.add(fill);
            }
        }
        return results;
    }

    private Entry futureEntry(UUID event, UUID owner, Operation operation, BigDecimal amount, Object... details) {
        String payload = java.util.Arrays.stream(details).map(detail -> detail instanceof BigDecimal decimal
                ? decimal.stripTrailingZeros().toPlainString() : detail.toString())
                .collect(java.util.stream.Collectors.joining(":"));
        return new Entry(event,clock.instant(),operation,owner,null,normalize(operation,amount),payload)
                .funded(futureFunding.get(new FundingOrder(owner,UUID.fromString(details[0].toString()))),null);
    }

    private static boolean isFutures(Operation operation) {
        return operation.ordinal() >= Operation.FUT_OPEN.ordinal() && operation.ordinal() <= Operation.FUT_FILL_LIMIT.ordinal();
    }

    private static boolean futuresUserOperation(Operation operation) {
        return switch (operation) {
            case FUT_OPEN, FUT_INCREASE, FUT_MARGIN, FUT_CLOSE, FUT_PROTECT, FUT_LIMIT, FUT_CANCEL_LIMIT -> true;
            default -> false;
        };
    }

    synchronized BigDecimal freeTokens(UUID player, MarketAsset asset) {
        return spotBalance(player, asset).subtract(reservedTokens(player, asset, null));
    }

    synchronized SpotOrder spotOrder(UUID owner, UUID id) {
        ensureReadable();
        return requireOrder(owner, id);
    }

    synchronized void requireSpotSupply(MarketAsset asset, BigDecimal quantity, BigDecimal circulating) {
        BigDecimal available = availableSpotSupply(asset, circulating);
        if (available == null || quantity.compareTo(available) > 0) {
            reject("exchange","spot_buy","supply_limit_or_unknown");
            throw new IllegalArgumentException("Spot asset supply limit exceeded or unknown");
        }
    }

    synchronized boolean hasFuturePositionSpace(UUID owner) {
        return futures.hasPositionSpace(owner);
    }

    synchronized int freeOrderSlots(UUID owner) {
        return futures.orderSlots(owner, spotOrders(owner).size());
    }

    synchronized void setSpotLimit(UUID id, UUID administrator, MarketAsset asset, BigDecimal limit) throws IOException {
        record(new Entry(id, clock.instant(), Operation.SPOT_LIMIT, administrator, null,
                tokenQuantity(limit, true), asset.name()));
    }

    synchronized BigDecimal spotTrade(UUID id, UUID player, MarketAsset asset, boolean buy, BigDecimal quantity,
                                     BigDecimal price, BigDecimal circulating) throws IOException {
        return spotTrade(id,player,asset,buy,quantity,price,circulating,null);
    }

    synchronized BigDecimal spotTrade(UUID id,UUID player,MarketAsset asset,boolean buy,BigDecimal quantity,
                                     BigDecimal price,BigDecimal circulating,UUID team)throws IOException{
        return spotTradePinned(id,player,asset,buy,quantity,price,circulating,null,team);
    }
    private BigDecimal spotTradePinned(UUID id,UUID player,MarketAsset asset,boolean buy,BigDecimal quantity,
                                       BigDecimal price,BigDecimal circulating,UUID order,UUID team)throws IOException{
        BigDecimal tokens = tokenQuantity(quantity, false);
        BigDecimal value = tokens.multiply(price);
        if (value.compareTo(ExchangeRates.MIN_SPOT_TRADE_USDT) < 0) {
            throw new IllegalArgumentException("Spot trade minimum is "+ExchangeRates.MIN_SPOT_TRADE_USDT+" USDT");
        }
        BigDecimal settlement = SpotMath.settle(value, buy);
        Operation operation = buy ? Operation.SPOT_BUY : Operation.SPOT_SELL;
        Entry entry = new Entry(id, clock.instant(), operation, player, null, normalize(operation, settlement),
                asset.name()+":"+tokens.toPlainString()+(order==null?"":":"+order)).funded(team,null);
        if (buy && !entries.containsKey(id)) {
            requireSpotSupply(asset, tokens, circulating);
        }
        record(entry);
        return settlement;
    }

    synchronized List<SpotOrder> spotOrders(UUID player) {
        ensureReadable();
        var owned = playerOrders.get(player);
        return owned == null ? List.of() : List.copyOf(owned.values());
    }

    synchronized void saveSpotOrder(SpotOrder order)throws IOException{saveSpotOrder(order,null);}
    synchronized void saveSpotOrder(SpotOrder order,UUID team)throws IOException{
        // Apply the bound to new/edit requests, not to legacy journal replay.
        if (order.buy() && order.reservedUsdt().compareTo(SpotMath.MAX_BUY_USDT) > 0) {
            throw new IllegalArgumentException("Spot buy limit exceeds the maximum settlement");
        }
        record(new Entry(UUID.randomUUID(), clock.instant(), Operation.SPOT_ORDER, order.owner(), null,
                tokenQuantity(order.quantity(),false),order.journalDetails()).funded(team,null));
    }

    synchronized void cancelSpotOrder(UUID player, UUID id) throws IOException {
        record(new Entry(UUID.randomUUID(), clock.instant(), Operation.SPOT_CANCEL, player, null,
                BigDecimal.ZERO,id.toString()).funded(spotFunding.get(new FundingOrder(player,id)),null));
    }

    synchronized void processSpotOrders(MarketAsset asset, BigDecimal price, BigDecimal circulating) throws IOException {
        processSpotOrders(asset, () -> price, circulating);
    }

    synchronized List<Entry> processSpotOrders(MarketAsset asset, java.util.function.Supplier<BigDecimal> currentPrice,
                                        BigDecimal circulating) throws IOException {
        var listed = marketOrders.get(asset);
        if (listed == null) {
            return List.of();
        }
        var events = new java.util.ArrayList<Entry>();
        for (SpotOrder order : List.copyOf(listed.values())) {
            if (prepared.containsKey(order.owner())) {
                continue;
            }
            BigDecimal price = currentPrice.get();
            if (price == null) {
                break;
            }
            if (order.trailing() && price.compareTo(order.peak()) > 0) {
                SpotOrder updated = order.withPeak(price);
                record(new Entry(UUID.randomUUID(), clock.instant(), Operation.SPOT_PEAK, updated.owner(), null,
                        updated.quantity(),updated.journalDetails()).funded(spotFunding.get(new FundingOrder(updated.owner(),updated.id())),null));
            } else if (order.executable(price)) {
                try {
                    UUID event = UUID.randomUUID();
                    spotTradePinned(event,order.owner(),asset,order.buy(),order.quantity(),price,
                            circulating,order.id(),spotFunding.get(new FundingOrder(order.owner(),order.id())));
                    events.add(entries.get(event));
                } catch (IllegalArgumentException unavailable) {
                    // Supply or minimum trade value can temporarily prevent an otherwise triggered order.
                }
            }
        }
        return events;
    }

    private static BigDecimal tokenQuantity(BigDecimal amount, boolean allowZero) {
        BigDecimal value = amount.stripTrailingZeros();
        if (value.signum() < 0 || (!allowZero && value.signum() == 0) || value.scale() > 8
                || value.compareTo(ExchangeRates.MAX_TOKEN_QUANTITY) > 0) {
            throw new IllegalArgumentException("Invalid token quantity");
        }
        return value;
    }

    record SpotAmount(MarketAsset asset, BigDecimal tokens, UUID order) {}

    static SpotAmount spotAmount(Entry entry) {
        String[] parts = entry.details().split(":", -1);
        return new SpotAmount(MarketAsset.valueOf(parts[0]), tokenQuantity(new BigDecimal(parts[1]), false),
                parts.length == 3 ? UUID.fromString(parts[2]) : null);
    }

    private static boolean isSpotTrade(Operation operation) {
        return operation == Operation.SPOT_BUY || operation == Operation.SPOT_SELL;
    }

    synchronized List<Entry> unreadTransfers(UUID recipient) {
        ensureReadable();
        var unread = unreadTransfers.get(recipient);
        return unread == null ? List.of() : unread.values().stream().limit(25).toList();
    }

    synchronized void acknowledgeTransfer(UUID recipient, UUID id) throws IOException {
        var unread = unreadTransfers.get(recipient);
        if (unread == null || !unread.containsKey(id)) {
            return;
        }
        Entry acknowledgment = new Entry(id, clock.instant(), Operation.CHAT_DELIVERED, recipient, null, BigDecimal.ZERO);
        append(acknowledgment);
        removeUnread(acknowledgment);
    }

    private void removeUnread(Entry entry) {
        var unread = unreadTransfers.get(entry.player());
        if (unread == null || unread.remove(entry.id()) == null) {
            throw new IllegalArgumentException("Unknown transfer notice");
        }
        if (unread.isEmpty()) {
            unreadTransfers.remove(entry.player());
        }
    }

    private boolean record(Entry entry) throws IOException {
        Entry previous = entries.get(entry.id());
        if (previous != null) {
            if (previous.operation() != entry.operation() || !previous.player().equals(entry.player())
                    || !Objects.equals(previous.other(), entry.other()) || !previous.amount().equals(entry.amount())
                    || !Objects.equals(previous.details(), entry.details())||!Objects.equals(previous.fundingTeam(),entry.fundingTeam())||!Objects.equals(previous.recipientTeam(),entry.recipientTeam())) {
                reject("wallet","receipt","operation_id_conflict");
                throw new IllegalArgumentException("Operation ID is already in use");
            }
            return false;
        }

        Change change = evaluate(entry);
        if(entry.operation()==Operation.TEAM_DEPOSIT||entry.operation()==Operation.TEAM_WITHDRAW){
            var times=teamTransfers.get(entry.player());
            if(times!=null){
                Instant time=effectiveTime(times,entry.time());expire(times,time);
                if(times.size()>=500||times.stream().filter(at->at.isAfter(time.minus(MINUTE))).count()>=20)
                    throw new IllegalArgumentException("Team transfer rate limit exceeded");
            }
        }
        if (entry.operation() == Operation.TRANSFER || entry.operation() == Operation.SPOT_TRANSFER
                || entry.operation() == Operation.SPOT_ORDER
                || entry.operation() == Operation.SPOT_CANCEL
                || (isSpotTrade(entry.operation()) && spotAmount(entry).order() == null)
                || futuresUserOperation(entry.operation())) {
            checkRate(entry.player(), entry.time());
        }
        append(entry);
        publish(change);
        return true;
    }

    synchronized Entry prepareExchange(UUID id, UUID player, boolean buy, BigDecimal amount) throws IOException {
        return prepareExchange(id, player, buy, amount, null);
    }

    synchronized Entry prepareExchange(UUID id, UUID player, boolean buy, BigDecimal amount,
                                       BigDecimal withdrawalFee) throws IOException {
        return prepareExchange(id,player,buy,amount,withdrawalFee,null);
    }
    synchronized Entry prepareExchange(UUID id,UUID player,boolean buy,BigDecimal amount,BigDecimal withdrawalFee,UUID team)throws IOException{
        Operation operation = buy ? Operation.BUY_USDT : Operation.SELL_USDT;
        Entry entry = new Entry(Objects.requireNonNull(id), clock.instant(), operation,
                Objects.requireNonNull(player), null, normalize(operation, amount),
                buy||withdrawalFee==null?null:"fee:"+withdrawalFee.toPlainString()).funded(team,null);
        if (entries.containsKey(id) || decisions.containsKey(id)) {
            throw new IllegalArgumentException("Operation ID is already in use");
        }
        evaluate(entry);
        checkRate(player, entry.time());
        append(entry);
        registerPreparation(entry);
        return entry;
    }

    synchronized void finishExchange(Entry entry, boolean commit) throws IOException {
        Entry previous = decisions.get(entry.id());
        Operation outcome = commit ? Operation.COMMIT_EMC : Operation.ABORT_EMC;
        if (previous != null && previous.operation() == outcome && entry.equals(entries.get(entry.id()))) {
            return;
        }
        Entry decision = new Entry(entry.id(), clock.instant(), outcome, entry.player(), null, BigDecimal.ZERO);
        Entry pending = validateDecision(decision);
        if (!pending.equals(entry)) {
            throw new IllegalArgumentException("EMC preparation does not match");
        }
        append(decision);
        publishDecision(decision, pending);
    }

    synchronized Entry pendingExchange(UUID player) {
        ensureReadable();
        return prepared.get(player);
    }

    synchronized UUID committedMarker(UUID player) {
        ensureReadable();
        return committedMarkers.get(player);
    }

    private void append(Entry entry) throws IOException {
        if (unusable || !journal.isOpen()) {
            throw new IOException("Exchange journal is unavailable");
        }
        byte[] bytes = encode(entry);
        if(bytes.length>(entry.operation()==Operation.TEAM_MERGE?MAX_RECORD_SIZE:LEGACY_RECORD_SIZE))throw new IOException("Journal record exceeds bounded encoding");
        ByteBuffer record = ByteBuffer.allocate(HEADER_SIZE + bytes.length);
        record.putInt(MAGIC).putInt(bytes.length).putInt(checksum(bytes)).put(bytes).flip();
        try {
            while (record.hasRemaining()) {
                journal.write(record);
            }
            journal.force(true);
        } catch (IOException error) {
            unusable = true;
            throw error;
        }
    }

    private Change evaluate(Entry entry) {
        if(teamOperation(entry.operation()))return evaluateTeam(entry);
        if(closedTeams.contains(entry.fundingTeam())||closedTeams.contains(entry.recipientTeam()))throw new IllegalArgumentException("Closed treasury");
        boolean transfer = entry.operation() == Operation.TRANSFER || entry.operation() == Operation.SPOT_TRANSFER;
        if (transfer != (entry.other() != null) || entry.player().equals(entry.other())) {
            reject("wallet","transfer","invalid_recipient");
            throw new IllegalArgumentException("Invalid transfer recipient");
        }
        if (entry.operation() != Operation.SPOT_LIMIT && entry.operation() != Operation.FUT_LIQUIDATE
                && entry.operation() != Operation.FUT_TRAIL
                && entry.operation() != Operation.ME_CAPTURE && entry.operation() != Operation.ME_RELEASE
                && (prepared.containsKey(entry.player()) || (transfer && prepared.containsKey(entry.other())))) {
            reject("wallet","user_operation","recovery_pending");
            throw new IllegalArgumentException("An EMC exchange is awaiting recovery");
        }
        UUID team=entry.fundingTeam(),recipientTeam=entry.recipientTeam();
        if((team!=null&&team.version()!=8)||(recipientTeam!=null&&recipientTeam.version()!=8))
            throw new IllegalArgumentException("Invalid funding account");
        if(recipientTeam!=null&&entry.operation()!=Operation.TRANSFER)throw new IllegalArgumentException("Unexpected recipient account");
        if(team!=null&&!(isFutures(entry.operation())||isSpotTrade(entry.operation())
                ||entry.operation()==Operation.SPOT_ORDER||entry.operation()==Operation.SPOT_PEAK||entry.operation()==Operation.SPOT_CANCEL
                ||entry.operation()==Operation.TRANSFER||entry.operation()==Operation.GAME_WALLET
                ||isRealtyFeeOperation(entry.operation())||isRealtyWallet(entry.operation())
                ||entry.operation()==Operation.ME_RESERVE||entry.operation()==Operation.ME_CAPTURE||entry.operation()==Operation.ME_RELEASE
                ||entry.operation()==Operation.BUY_USDT||entry.operation()==Operation.SELL_USDT))
            throw new IllegalArgumentException("Unexpected team funding");
        if(entry.operation()==Operation.TRANSFER&&team!=null&&team.equals(recipientTeam))
            throw new IllegalArgumentException("Same treasury transfer");
        Balance first = fundedBalance(entry.player(),team);
        BigDecimal amount = entry.amount();
        if (isFutures(entry.operation())) {
            UUID position=UUID.fromString(entry.details().split(":",2)[0]);
            UUID pinned=futureFunding.get(new FundingOrder(entry.player(),position));
            if(entry.operation()!=Operation.FUT_OPEN&&!(entry.operation()==Operation.FUT_LIMIT
                    &&futures.limits(entry.player()).stream().noneMatch(limit->limit.id().equals(position)))
                    &&!Objects.equals(pinned,team))throw new IllegalArgumentException("Futures funding mismatch");
            BigDecimal free = first.available().subtract(reservedFunded(entry.player(),team,null));
            var update = futures.evaluate(entry, free, spotOrders(entry.player()).size());
            Balance next = first;
            if (update.debit().signum() > 0) {
                BigDecimal allowance = update.removeLimit() == null ? BigDecimal.ZERO
                        : futures.limit(entry.player(), update.removeLimit()).margin();
                next = debit(first, free.add(allowance), update.debit());
            } else if (update.credit().signum() > 0) {
                next = new Balance(first.available(), first.pending().add(update.credit())).fill(first.available());
            }
            return new Change(entry, next, null, update);
        }
        SpotAmount spot = isSpotTrade(entry.operation()) ? spotAmount(entry) : null;
        UUID matchingOrder = spot == null ? null : spot.order();
        if (matchingOrder != null) {
            SpotOrder order = requireOrder(entry.player(), matchingOrder);
            if (order.asset() != spot.asset() || order.quantity().compareTo(spot.tokens()) != 0
                    || order.buy() != (entry.operation() == Operation.SPOT_BUY)
                    ||!Objects.equals(spotFunding.get(new FundingOrder(entry.player(),order.id())),team)) {
                throw new IllegalArgumentException("Order and settlement do not match");
            }
        }
        BigDecimal available = first.available().subtract(reservedFunded(entry.player(),team,matchingOrder));
        return switch (entry.operation()) {
            case SET -> {
                if (amount.compareTo(reservedUsdt(entry.player(), null)) < 0) {
                    throw new IllegalArgumentException("USDT is reserved");
                }
                yield new Change(entry, first.fill(amount), null);
            }
            case GIVE, BUY_USDT -> {
                if(team!=null&&first.available().add(first.pending()).add(teamIncoming.getOrDefault(team,BigDecimal.ZERO)).add(amount).compareTo(ExchangeRates.MAX_USDT)>0)
                    throw new IllegalArgumentException("Team capacity reserved");
                yield new Change(entry,first.credit(amount),null);
            }
            case TAKE, SELL_USDT, SPOT_BUY -> new Change(entry, debit(first, available, amount), null);
            case SHOP_PURCHASE -> new Change(entry,walletChange(first,available,amount,BigDecimal.ZERO),null);
            case ME_RESERVE, ME_CAPTURE, ME_RELEASE -> evaluateMeHold(entry, first, available);
            case REALTY_FUND_ORDER, REALTY_CAPTURE_FEE, REALTY_RELEASE_FEE -> evaluateRealtyOrder(entry, first, available);
            case REALTY_PURCHASE, REALTY_REFUND -> {
                boolean purchase = entry.operation() == Operation.REALTY_PURCHASE;
                if (entry.other() != null || amount.stripTrailingZeros().scale() > 2)
                    throw new IllegalArgumentException("Invalid realty receipt");
                if (entry.details() != null) {
                    if(team!=null)throw new IllegalArgumentException("Invalid funded history marker");
                    UUID original = UUID.fromString(entry.details());
                    Entry legacy = entries.get(original);
                    BigDecimal previous = legacyRealtyAmount(legacy, entry.player(), purchase);
                    if (!realtyClassificationId(original).equals(entry.id()) || previous == null
                            || previous.compareTo(amount) != 0 || !legacy.time().equals(entry.time()))
                        throw new IllegalArgumentException("Invalid legacy realty receipt");
                    yield new Change(entry, first, null);
                }
                if (entry.id().version() != 3) throw new IllegalArgumentException("Invalid realty receipt ID");
                yield new Change(entry, walletChange(first, available, purchase ? amount : BigDecimal.ZERO,
                        purchase ? BigDecimal.ZERO : amount), null);
            }
            case SHOP_SALE -> {
                if(teamSaleAccount(entry.id())!=null)throw new IllegalArgumentException("Personal credit conflicts with team sale namespace");
                if(entry.details()==null)yield new Change(entry,walletChange(first,available,BigDecimal.ZERO,amount),null);
                UUID original=UUID.fromString(entry.details());
                if(!shopClassificationId(original).equals(entry.id())
                        ||!hasLegacyShopSale(original,entry.player(),amount)
                        ||!entries.get(original).time().equals(entry.time())) {
                    throw new IllegalArgumentException("Invalid legacy shop sale");
                }
                // The old record already funded the wallet. This is classification only.
                yield new Change(entry,first,null);
            }
            case SPOT_SELL -> {
                if (spotBalance(entry.player(), spot.asset()).subtract(reservedTokens(entry.player(), spot.asset(), matchingOrder))
                        .compareTo(spot.tokens()) < 0) {
                    reject("exchange","spot_sell","insufficient_tokens");
                    throw new IllegalArgumentException("Insufficient token quantity");
                }
                yield new Change(entry, new Balance(first.available(), first.pending().add(amount))
                        .fill(first.available()), null);
            }
            case GAME_WALLET -> {
                BigDecimal payout = normalize(Operation.GAME_WALLET, new BigDecimal(entry.details()));
                yield new Change(entry,walletChange(first,available,amount,payout),null);
            }
            case MINING_CREDIT -> {
                MiningReceiptValue.parse(entry.details());
                yield new Change(entry, first, null);
            }
            case SPOT_LIMIT -> new Change(entry, first, null);
            case SPOT_ORDER, SPOT_PEAK -> {
                verifyOrder(entry);
                yield new Change(entry, first, null);
            }
            case SPOT_CANCEL -> {
                UUID order=UUID.fromString(entry.details());
                requireOrder(entry.player(),order);
                if(!Objects.equals(spotFunding.get(new FundingOrder(entry.player(),order)),team))
                    throw new IllegalArgumentException("Spot funding mismatch");
                yield new Change(entry, first, null);
            }
            case TRANSFER -> {
                Balance target=fundedBalance(entry.other(),recipientTeam);
                BigDecimal net=TransferRecord.read(entry).net(amount);
                if(recipientTeam!=null&&target.available().add(target.pending()).add(teamIncoming.getOrDefault(recipientTeam,BigDecimal.ZERO)).add(net).compareTo(ExchangeRates.MAX_USDT)>0)
                    throw new IllegalArgumentException("Recipient treasury capacity reserved");
                yield new Change(entry,debit(first,available,amount),target.credit(net));
            }
            case SPOT_TRANSFER -> {
                MarketAsset asset = TransferRecord.read(entry).asset();
                if (freeTokens(entry.player(), asset).compareTo(amount) < 0) {
                    reject("wallet","transfer","insufficient_tokens");
                    throw new IllegalArgumentException("Insufficient free tokens");
                }
                yield new Change(entry, first, balance(entry.other()));
            }
            case PAYOUT -> new Change(entry, new Balance(first.available(), first.pending().add(amount))
                    .fill(first.available()), null);
            default -> throw new IllegalArgumentException("Unexpected journal entry");
        };
    }

    private Change evaluateMeHold(Entry entry, Balance first, BigDecimal free) {
        if (entry.amount().signum() <= 0 || entry.amount().stripTrailingZeros().scale() > 2
                || entry.details() == null) throw new IllegalArgumentException("Invalid ME market hold");
        if (entry.operation() == Operation.ME_RESERVE) {
            if (!MeMarketWallet.validDetail(entry.details()) || meHolds.size() >= MAX_ME_HOLDS
                    || free.compareTo(entry.amount()) < 0)
                throw new IllegalArgumentException("ME market reserve unavailable");
            return new Change(entry, first, null);
        }
        UUID hold = UUID.fromString(entry.details());
        Entry active = meHolds.get(hold);
        boolean capture = entry.operation() == Operation.ME_CAPTURE;
        if (active == null || !entry.player().equals(active.player()) || !entry.amount().equals(active.amount())
                || !Objects.equals(active.fundingTeam(),entry.fundingTeam())
                || !entry.id().equals(MeMarketWallet.decisionId(hold, capture)))
            throw new IllegalArgumentException("Unmatched ME market decision");
        return new Change(entry, capture ? debit(first, free.add(entry.amount()), entry.amount()) : first, null);
    }

    private Change evaluateRealtyOrder(Entry entry, Balance first, BigDecimal free) {
        if (entry.details() == null) throw new IllegalArgumentException("Missing realty order ID");
        UUID order = UUID.fromString(entry.details());
        if (!order.toString().equals(entry.details()) || entry.amount().stripTrailingZeros().scale() > 2)
            throw new IllegalArgumentException("Invalid realty order receipt");
        var current = realtyOrderFeeState(entry.player(), order);
        if(entry.operation()!=Operation.REALTY_FUND_ORDER&&!Objects.equals(realtyFunding.get(new FundingOrder(entry.player(),order)),entry.fundingTeam()))
            throw new IllegalArgumentException("Realty fee funding mismatch");
        if (entry.operation() == Operation.REALTY_FUND_ORDER) {
            if (entry.id().version() != 3 || current != RealtyWallet.FeeState.ABSENT)
                throw new IllegalArgumentException("Realty order already funded or invalid receipt");
            return new Change(entry, debit(first, free.subtract(RealtyWallet.ORDER_FEE), entry.amount()), null);
        }
        boolean capture = entry.operation() == Operation.REALTY_CAPTURE_FEE;
        if (current != RealtyWallet.FeeState.HELD || entry.amount().compareTo(RealtyWallet.ORDER_FEE) != 0
                || !entry.id().equals(RealtyWallet.orderFeeReceipt(entry.player(), order, capture)))
            throw new IllegalArgumentException("No matching active realty order fee hold");
        Balance next = capture ? debit(first, free.add(RealtyWallet.ORDER_FEE), entry.amount()) : first;
        return new Change(entry, next, null);
    }

    private static Balance walletChange(Balance first,BigDecimal available,BigDecimal debit,BigDecimal credit){
        Balance remainder=debit(first,available,debit);
        return new Balance(remainder.available(),remainder.pending().add(credit)).fill(remainder.available());
    }

    private static Balance debit(Balance balance, BigDecimal available, BigDecimal amount) {
        if (amount.compareTo(available) > 0) {
            reject("wallet","debit","insufficient_unreserved_usdt");
            throw new IllegalArgumentException("Insufficient unreserved USDT");
        }
        return balance.debit(amount);
    }

    private BigDecimal reservedUsdt(UUID owner, UUID except) {
        return spotOrders(owner).stream().filter(order -> !order.id().equals(except)&&!spotFunding.containsKey(new FundingOrder(owner,order.id())))
                .map(SpotOrder::reservedUsdt).reduce(futures.limits(owner).stream()
                        .filter(limit->!futureFunding.containsKey(new FundingOrder(owner,limit.id())))
                        .map(FuturesBook.Limit::margin).reduce(BigDecimal.ZERO,BigDecimal::add)
                        .add(realtyReserved.getOrDefault(owner, BigDecimal.ZERO))
                        .add(meReserved.getOrDefault(owner, BigDecimal.ZERO)), BigDecimal::add);
    }

    private BigDecimal reservedTokens(UUID owner, MarketAsset asset, UUID except) {
        return spotOrders(owner).stream().filter(order -> !order.id().equals(except) && !order.buy() && order.asset() == asset)
                .map(SpotOrder::quantity).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private SpotOrder requireOrder(UUID owner, UUID id) {
        var owned = playerOrders.get(owner);
        SpotOrder order = owned == null ? null : owned.get(id);
        if (order == null) {
            reject("exchange","spot_order","unknown_order");
            throw new IllegalArgumentException("Unknown spot order");
        }
        return order;
    }

    private void verifyOrder(Entry entry) {
        SpotOrder order = SpotOrder.fromJournal(entry);
        var owned = playerOrders.get(order.owner());
        SpotOrder previous = owned == null ? null : owned.get(order.id());
        if (previous == null && (entry.operation() == Operation.SPOT_PEAK
                || freeOrderSlots(order.owner()) <= 0)
                || previous != null && (previous.asset() != order.asset() || previous.kind() != order.kind()
                || previous.buy() != order.buy())) {
            reject("exchange","spot_order","invalid_change_or_order_limit");
            throw new IllegalArgumentException("Invalid order change or maximum order count reached");
        }
        UUID team=entry.fundingTeam();
        if(previous!=null&&!Objects.equals(spotFunding.get(new FundingOrder(order.owner(),order.id())),team))
            throw new IllegalArgumentException("Spot order funding cannot change");
        if (order.buy()) {
            if (fundedBalance(order.owner(),team).available().subtract(reservedFunded(order.owner(),team,previous==null?null:order.id()))
                    .compareTo(order.reservedUsdt()) < 0) {
                reject("exchange","spot_order","insufficient_usdt");
                throw new IllegalArgumentException("Insufficient USDT for spot order");
            }
        } else if (spotBalance(order.owner(), order.asset()).subtract(reservedTokens(order.owner(), order.asset(), order.id()))
                .compareTo(order.quantity()) < 0) {
            reject("exchange","spot_order","insufficient_tokens");
            throw new IllegalArgumentException("Insufficient tokens for spot order");
        }
    }

    private void removeOrder(UUID owner, UUID id) {
        SpotOrder removed = playerOrders.get(owner).remove(id);
        UUID team=spotFunding.remove(new FundingOrder(owner,id));
        adjustTeamReserved(team,removed.reservedUsdt().negate());
        marketOrders.get(removed.asset()).remove(id);
    }

    private void registerPreparation(Entry entry) {
        prepared.put(entry.player(), entry);
        if(entry.fundingTeam()!=null){
            if(entry.operation()==Operation.SELL_USDT)adjustTeamReserved(entry.fundingTeam(),entry.amount());
            else teamIncoming.merge(entry.fundingTeam(),entry.amount(),BigDecimal::add);
        }
        entries.put(entry.id(), entry);
        meRevision++;
        refreshPreparedHud(entry);
    }

    private void refreshPreparedHud(Entry entry){
        if(hudFeed==null)return;
        try{
            hudFeed.sample(this,entry.player());
            if(entry.fundingTeam()!=null)hudFeed.sampleTeam(this,entry.fundingTeam());
        }catch(RuntimeException unavailable){com.mojang.logging.LogUtils.getLogger().debug("EMC account HUD refresh unavailable",unavailable);}
    }

    private Entry validateDecision(Entry decision) {
        Entry pending = prepared.get(decision.player());
        if (pending == null || !pending.id().equals(decision.id()) || decision.other() != null
                || decision.amount().signum() != 0) {
            throw new IllegalArgumentException("Exchange decision without matching preparation");
        }
        return pending;
    }

    private void publishDecision(Entry decision, Entry pending) {
        prepared.remove(pending.player());
        if(pending.fundingTeam()!=null){
            if(pending.operation()==Operation.SELL_USDT)adjustTeamReserved(pending.fundingTeam(),pending.amount().negate());
            else teamIncoming.compute(pending.fundingTeam(),(key,total)->{
                BigDecimal left=total.subtract(pending.amount());return left.signum()==0?null:left;});
        }
        decisions.put(pending.id(), decision);
        meRevision++;
        if (decision.operation() == Operation.COMMIT_EMC) {
            if(pending.fundingTeam()!=null&&pending.operation()==Operation.BUY_USDT){
                // PREPARE already reserved incoming capacity. Another actor may have earned
                // a payout into pending USDT meanwhile. Never reject a committed native
                // exchange by re-running the new-credit capacity check after writing COMMIT.
                Balance first=fundedBalance(pending.player(),pending.fundingTeam());
                Balance credited=new Balance(first.available(),first.pending().add(pending.amount())).fill(first.available());
                publish(new Change(pending,credited,null));
            }else publish(evaluate(pending));
            committedMarkers.put(pending.player(), pending.id());
        }else{
            // Releasing incoming capacity lets already-owned overflow become spendable.
            if(pending.fundingTeam()!=null)
                storeFundedBalance(pending.player(),pending.fundingTeam(),fundedBalance(pending.player(),pending.fundingTeam()));
            refreshPreparedHud(pending);
        }
    }

    // Installed after journal replay. Never used to authorize transactions.
    private WalletHudFeed hudFeed;
    private java.util.function.BiConsumer<UsdtLedger,UUID> achievementObserver;
    synchronized void attachHudFeed(WalletHudFeed feed) { hudFeed=feed; }
    synchronized void attachAchievementObserver(java.util.function.BiConsumer<UsdtLedger,UUID> observer){achievementObserver=observer;}

    private void publish(Change change) {
        publishState(change);
        if(hudFeed!=null){
            UUID source=teamOperation(change.entry().operation())?change.entry().other():change.entry().fundingTeam();
            UUID target=change.entry().recipientTeam();
            if(source!=null)hudFeed.sampleTeam(this,source);
            if(target!=null&&!target.equals(source))hudFeed.sampleTeam(this,target);
        }
        if(teamOperation(change.entry().operation())){
            // Only explicit transfers change personal holdings; team receipts do not grant personal achievements.
            if(change.entry().operation()==Operation.TEAM_MERGE){
                if(hudFeed!=null)for(UUID member:change.merged().keySet())hudFeed.sample(this,member);
                // Membership publication refreshes the active balance; do not grant any
                // personal achievements merely because another member deposited funds.
            }
            if(change.entry().operation()==Operation.TEAM_DEPOSIT||change.entry().operation()==Operation.TEAM_WITHDRAW||change.entry().operation()==Operation.TEAM_DISBAND){
                if(hudFeed!=null)hudFeed.sample(this,change.entry().player());
                if(achievementObserver!=null){try{achievementObserver.accept(this,change.entry().player());}
                    catch(RuntimeException ignored){}}
            }
            return;
        }
        if(hudFeed!=null){
            hudFeed.sample(this,change.entry().player());
            if(change.second()!=null&&change.entry().other()!=null)hudFeed.sample(this,change.entry().other());
        }
        // Reserving/unreserving money does not change holdings or achievement progress.
        if (change.entry().operation() == Operation.ME_RESERVE || change.entry().operation() == Operation.ME_RELEASE) return;
        if(achievementObserver!=null){try{
            achievementObserver.accept(this,change.entry().player());
            if(change.second()!=null&&change.entry().other()!=null)achievementObserver.accept(this,change.entry().other());
        }catch(RuntimeException unavailable){com.mojang.logging.LogUtils.getLogger().debug("Achievement snapshot failed",unavailable);}}
    }

    private void publishState(Change change) {
        Entry entry = change.entry();
        entries.put(entry.id(), entry);
        meRevision++;
        if(teamOperation(entry.operation())){publishTeam(change);return;}
        if (entry.operation() == Operation.ME_RESERVE) {
            meHolds.put(entry.id(), entry);
            if(entry.fundingTeam()==null)meReserved.merge(entry.player(), entry.amount(), BigDecimal::add);
            else adjustTeamReserved(entry.fundingTeam(),entry.amount());
            return;
        }
        if (entry.operation() == Operation.ME_CAPTURE || entry.operation() == Operation.ME_RELEASE) {
            UUID hold = UUID.fromString(entry.details());
            removeMeReservation(hold, entry.player(), entry.amount());
            if (entry.operation() == Operation.ME_RELEASE && meNonTailReleases < MAX_ME_NONTAIL_RELEASES) meNonTailReleases++;
            if (entry.operation() == Operation.ME_CAPTURE) {
                storeFundedBalance(entry.player(),entry.fundingTeam(),change.first());
                Entry purchase = new Entry(entry.id(), entry.time(), Operation.SHOP_PURCHASE, entry.player(), null, entry.amount());
                statistics.computeIfAbsent(entry.player(), unused -> new TradingStats()).walletReceipt(purchase);
                countCommerceReceipt(purchase);
                addHistory(entry.player(), purchase);
            }
            return;
        }
        if (entry.operation() == Operation.GAME_WALLET) {
            storeFundedBalance(entry.player(),entry.fundingTeam(),change.first());
            return;
        }
        if(entry.operation()==Operation.SHOP_PURCHASE||entry.operation()==Operation.SHOP_SALE){
            storeFundedBalance(entry.player(),entry.fundingTeam(),change.first());
            statistics.computeIfAbsent(entry.player(),unused->new TradingStats()).walletReceipt(entry);
            countCommerceReceipt(entry);
            if(entry.details()==null)addHistory(entry.player(),entry);
            else addRecoveredWalletHistory(entry);
            return;
        }
        if (isRealtyFeeOperation(entry.operation())) {
            publishRealtyOrder(change);
            return;
        }
        if (isRealtyWallet(entry.operation())) {
            storeFundedBalance(entry.player(),entry.fundingTeam(),change.first());
            statistics.computeIfAbsent(entry.player(), unused -> new TradingStats()).walletReceipt(entry);
            if(entry.operation()==Operation.REALTY_PURCHASE) countCommerceReceipt(entry);
            if (entry.details() == null) addHistory(entry.player(), entry);
            else addRecoveredWalletHistory(entry);
            return;
        }
        if (entry.operation() == Operation.MINING_CREDIT) {
            var valuation = MiningReceiptValue.parse(entry.details());
            MarketAsset asset = valuation.asset();
            achievementBook(entry.player()).mined(asset,entry.amount(),valuation.quote());
            miningAchievementTotals.compute(entry.player(),(key,prior)->
                    (prior==null?MiningAchievementTotals.EMPTY:prior).add(entry.amount(),valuation.quote()));
            spotHoldings.computeIfAbsent(entry.player(), unused -> new EnumMap<>(MarketAsset.class))
                    .merge(asset, entry.amount(), BigDecimal::add);
            spotTotals.merge(asset, entry.amount(), BigDecimal::add);
            addHistory(entry.player(), entry, asset, null, entry.amount());
            return;
        }
        if (change.futures() != null) {
            var update = change.futures();
            var next = update.position();
            var oldId = update.removePosition();
            var previous = oldId != null ? futures.position(entry.player(), oldId)
                    : entry.operation() == Operation.FUT_INCREASE ? futures.position(entry.player(), next.id()) : null;
            BigDecimal turnover = next == null && previous == null ? null
                    : statistics.computeIfAbsent(entry.player(), unused -> new TradingStats()).futures(entry, next, previous);
            if (previous != null && (entry.operation() == Operation.FUT_CLOSE
                    || entry.operation() == Operation.FUT_AUTO_CLOSE || entry.operation() == Operation.FUT_LIQUIDATE)) {
                var profit=entry.amount().subtract(previous.margin());
                historyProfit.put(entry.id(),profit);
                achievementBook(entry.player()).profit(profit);
            }
            MarketAsset asset = next != null ? next.asset() : previous != null ? previous.asset()
                    : update.limit() != null ? update.limit().asset()
                    : update.removeLimit() != null ? futures.limit(entry.player(), update.removeLimit()).asset() : null;
            UUID team=entry.fundingTeam();
            if(update.removeLimit()!=null){
                var oldLimit=futures.limit(entry.player(),update.removeLimit());
                adjustTeamReserved(team,oldLimit.margin().negate());
                futureFunding.remove(new FundingOrder(entry.player(),update.removeLimit()));
            }
            if(update.removePosition()!=null)futureFunding.remove(new FundingOrder(entry.player(),update.removePosition()));
            if(update.limit()!=null){
                var limit=update.limit();
                var existing=futures.limits(entry.player()).stream().filter(l->l.id().equals(limit.id())).findFirst().orElse(null);
                adjustTeamReserved(team,limit.margin().subtract(existing==null?BigDecimal.ZERO:existing.margin()));
                if(team!=null)futureFunding.put(new FundingOrder(entry.player(),limit.id()),team);
            }
            if(update.position()!=null&&team!=null)futureFunding.put(new FundingOrder(entry.player(),update.position().id()),team);
            futures.publish(entry.player(), update);
            storeFundedBalance(entry.player(),entry.fundingTeam(),change.first());
            if (futuresUserOperation(entry.operation())) {
                addUserOperation(entry);
            }
            if (entry.operation() != Operation.FUT_TRAIL) {
                var traded = next == null ? previous : next;
                BigDecimal quantity = null;
                if (turnover != null) {
                    quantity = traded.quantity();
                    if (entry.operation() == Operation.FUT_INCREASE) quantity = quantity.subtract(previous.quantity());
                    if (traded.side() == FuturesPosition.Side.SHORT) quantity = quantity.negate();
                }
                addHistory(entry.player(), entry, asset, turnover, quantity);
            }
            return;
        }
        if (entry.operation() == Operation.SPOT_LIMIT) {
            MarketAsset asset = MarketAsset.valueOf(entry.details());
            spotLimits.put(asset, entry.amount());
            publishSupplyView(asset);
            return;
        }
        if (entry.operation() == Operation.SPOT_ORDER || entry.operation() == Operation.SPOT_PEAK) {
            SpotOrder order = SpotOrder.fromJournal(entry);
            UUID team=entry.fundingTeam();
            SpotOrder previous=playerOrders.computeIfAbsent(order.owner(), unused -> new LinkedHashMap<>()).put(order.id(),order);
            adjustTeamReserved(team,order.reservedUsdt().subtract(previous==null?BigDecimal.ZERO:previous.reservedUsdt()));
            if(team!=null)spotFunding.put(new FundingOrder(order.owner(),order.id()),team);
            marketOrders.computeIfAbsent(order.asset(), unused -> new LinkedHashMap<>()).put(order.id(), order);
            if (entry.operation() == Operation.SPOT_ORDER) {
                addUserOperation(entry);
            }
            return;
        }
        if (entry.operation() == Operation.SPOT_CANCEL) {
            removeOrder(entry.player(), UUID.fromString(entry.details()));
            addUserOperation(entry);
            return;
        }
        if (isSpotTrade(entry.operation())) {
            SpotAmount traded = spotAmount(entry);
            BigDecimal profit = statistics.computeIfAbsent(entry.player(), unused -> new TradingStats()).spot(traded.asset(),
                    spotBalance(entry.player(), traded.asset()), traded.tokens(),
                    entry.operation() == Operation.SPOT_BUY, entry.amount());
            if (profit != null) historyProfit.put(entry.id(), profit);
            var book=achievementBook(entry.player());
            if(entry.operation()==Operation.SPOT_BUY)book.buy(traded.asset(),entry.amount());
            else book.sell(traded.asset(),spotBalance(entry.player(),traded.asset()),traded.tokens(),entry.amount());
            BigDecimal changeInQuantity = entry.operation() == Operation.SPOT_BUY ? traded.tokens() : traded.tokens().negate();
            spotHoldings.computeIfAbsent(entry.player(), unused -> new EnumMap<>(MarketAsset.class))
                    .merge(traded.asset(), changeInQuantity, BigDecimal::add);
            spotTotals.merge(traded.asset(), changeInQuantity, BigDecimal::add);
            publishSupplyView(traded.asset());
            if (traded.order() != null) {
                removeOrder(entry.player(), traded.order());
            }
        }
        if (entry.operation() == Operation.TRANSFER || entry.operation() == Operation.SPOT_TRANSFER) {
            var transfer = TransferRecord.read(entry);
            if (transfer.fee().signum() > 0) {
                statistics.computeIfAbsent(entry.player(), unused -> new TradingStats()).transferFee(transfer.feeUsdt());
            }
            if (transfer.asset() != null) {
                MarketAsset asset = transfer.asset();
                BigDecimal net = transfer.net(entry.amount());
                BigDecimal basis = statistics.computeIfAbsent(entry.player(), unused -> new TradingStats()).takeBasis(
                        asset, spotBalance(entry.player(), asset), entry.amount());
                BigDecimal receivedBasis = transfer.fee().signum() == 0 ? basis
                        : basis.multiply(net).divide(entry.amount(), 16, RoundingMode.HALF_EVEN);
                statistics.computeIfAbsent(entry.other(), unused -> new TradingStats()).receiveBasis(asset, receivedBasis);
                boolean legacyPayout=confirmLegacyMining(entry,asset);
                achievementBook(entry.player()).transfer(asset,spotBalance(entry.player(),asset),
                        entry.amount(),net,achievementBook(entry.other()),legacyPayout);
                spotHoldings.get(entry.player()).merge(asset, entry.amount().negate(), BigDecimal::add);
                spotHoldings.computeIfAbsent(entry.other(), unused -> new EnumMap<>(MarketAsset.class))
                        .merge(asset, net, BigDecimal::add);
                if (transfer.fee().signum() > 0) {
                    spotTotals.merge(asset, transfer.fee().negate(), BigDecimal::add);
                    publishSupplyView(asset);
                }
            }
        }
        storeFundedBalance(entry.player(),entry.fundingTeam(),change.first());
        if (entry.operation() == Operation.BUY_USDT || entry.operation() == Operation.SELL_USDT) {
            statistics.computeIfAbsent(entry.player(), unused -> new TradingStats()).exchange(entry);
        }
        addHistory(entry.player(), entry);
        if (change.second() != null) {
            storeFundedBalance(entry.other(),entry.recipientTeam(),change.second());
            addHistory(entry.other(), entry);
            if (entry.operation() == Operation.TRANSFER && entry.details() != null) {
                unreadTransfers.computeIfAbsent(entry.other(), unused -> new LinkedHashMap<>()).put(entry.id(), entry);
            }
        }
        if (change.second() != null || entry.operation() == Operation.BUY_USDT || entry.operation() == Operation.SELL_USDT
                || (isSpotTrade(entry.operation()) && spotAmount(entry).order() == null)) {
            addUserOperation(entry);
        }
    }

    private void countCommerceReceipt(Entry receipt) {
        shopFlows.computeIfAbsent(receipt.player(),unused->new ShopFlows()).add(receipt,clock.instant().minus(Duration.ofDays(30)));
    }

    private void publishRealtyOrder(Change change) {
        Entry entry = change.entry();
        UUID owner = entry.player();
        var key = new RealtyOrderKey(owner, UUID.fromString(entry.details()));
        boolean fund = entry.operation() == Operation.REALTY_FUND_ORDER;
        boolean capture = entry.operation() == Operation.REALTY_CAPTURE_FEE;
        UUID team=entry.fundingTeam();
        storeFundedBalance(owner,team,change.first());
        if (fund) {
            realtyFeeStates.put(key, RealtyWallet.FeeState.HELD);
            if(team==null)realtyReserved.merge(owner, RealtyWallet.ORDER_FEE, BigDecimal::add);
            else {
                realtyFunding.put(new FundingOrder(owner,key.order()),team);
                adjustTeamReserved(team,RealtyWallet.ORDER_FEE);
            }
        } else {
            realtyFeeStates.put(key, capture ? RealtyWallet.FeeState.CAPTURED : RealtyWallet.FeeState.RELEASED);
            if(team!=null){
                realtyFunding.remove(new FundingOrder(owner,key.order()));
                adjustTeamReserved(team,RealtyWallet.ORDER_FEE.negate());
            }else realtyReserved.computeIfPresent(owner, (id, amount) -> {
                BigDecimal left = amount.subtract(RealtyWallet.ORDER_FEE);
                return left.signum() == 0 ? null : left;
            });
        }
        if (fund || capture) {
            // Display only money actually spent. Holds and releases are not balance/history events.
            var purchase = new Entry(entry.id(), entry.time(), Operation.REALTY_PURCHASE, owner, null, entry.amount());
            statistics.computeIfAbsent(owner, unused -> new TradingStats()).walletReceipt(purchase);
            countCommerceReceipt(purchase);
            addHistory(owner, purchase);
        }
    }

    private void addUserOperation(Entry entry) {
        ArrayDeque<Instant> timestamps = userOperations.computeIfAbsent(entry.player(), unused -> new ArrayDeque<>());
        Instant time = effectiveTime(timestamps, entry.time());
        expire(timestamps, time);
        timestamps.addLast(time);
    }

    private void checkRate(UUID sender, Instant now) {
        ArrayDeque<Instant> timestamps = userOperations.get(sender);
        if (timestamps == null) {
            return;
        }
        Instant time = effectiveTime(timestamps, now);
        expire(timestamps, time);
        Instant minuteAgo = time.minus(MINUTE);
        if (timestamps.size() >= 500 || timestamps.stream().filter(at -> at.isAfter(minuteAgo)).count() >= 20) {
            reject("wallet","user_operation","rate_limit");
            throw new IllegalArgumentException("USDT transfer rate limit exceeded");
        }
    }

    private static Instant effectiveTime(ArrayDeque<Instant> timestamps, Instant now) {
        Instant latest = timestamps.peekLast();
        return latest != null && latest.isAfter(now) ? latest : now;
    }

    private static void expire(ArrayDeque<Instant> timestamps, Instant now) {
        Instant hourAgo = now.minus(HOUR);
        while (!timestamps.isEmpty() && !timestamps.peekFirst().isAfter(hourAgo)) {
            timestamps.removeFirst();
        }
    }

    private void addHistory(UUID player, Entry entry) { addHistory(player, entry, null, null, null); }

    private void addHistory(UUID player, Entry entry, MarketAsset asset, BigDecimal turnover, BigDecimal signedQuantity) {
        ArrayDeque<HistoryRow> recent = history.computeIfAbsent(player, unused -> new ArrayDeque<>());
        var newest = recent.peekFirst();
        var row=new HistoryRow(entry,newest!=null&&!newest.alternate(),asset,turnover,signedQuantity,historyProfit.get(entry.id()));
        recent.addFirst(row);
        displayHistory.add(player, row, false);
        publishShopStamp(entry);
        if (recent.size() > HISTORY_LIMIT) {
            historyProfit.remove(recent.removeLast().entry().id());
        }
    }

    private void addRecoveredWalletHistory(Entry entry) {
        var recent=history.computeIfAbsent(entry.player(),unused->new ArrayDeque<>());
        var rows=new ArrayList<>(recent);
        var restored=new HistoryRow(entry,false,null,null,null,null);
        rows.add(restored);
        displayHistory.add(entry.player(), restored, true);
        publishShopStamp(entry);
        rows.sort(Comparator.comparing((HistoryRow row)->row.entry().time()).reversed());
        if(rows.size()>HISTORY_LIMIT)historyProfit.remove(rows.remove(HISTORY_LIMIT).entry().id());
        recent.clear();
        boolean alternate=false;
        for(var row:rows){
            recent.addLast(row.withStripe(alternate));
            alternate=!alternate;
        }
    }

    private void replay() throws IOException {
        long end = journal.size();
        long offset = 0;
        ByteBuffer header = ByteBuffer.allocate(HEADER_SIZE);
        while (offset < end) {
            if (end - offset < HEADER_SIZE) {
                break;
            }
            header.clear();
            readFully(header);
            int magic = header.getInt();
            int length = header.getInt();
            int crc = header.getInt();
            if (magic != MAGIC || length < 1 || length > MAX_RECORD_SIZE) {
                throw new IOException("Invalid exchange journal header at " + offset);
            }
            if (end - offset - HEADER_SIZE < length) {
                break;
            }
            ByteBuffer payload = ByteBuffer.allocate(length);
            readFully(payload);
            if (checksum(payload.array()) != crc) {
                throw new IOException("Exchange journal checksum mismatch at " + offset);
            }
            try {
                Entry entry = decode(payload.array());
                if(length>LEGACY_RECORD_SIZE&&entry.operation()!=Operation.TEAM_MERGE)throw new IllegalArgumentException("Oversized legacy journal record");
                if (entry.operation() == Operation.CHAT_DELIVERED) {
                    removeUnread(entry);
                } else if (entry.operation() == Operation.COMMIT_EMC || entry.operation() == Operation.ABORT_EMC) {
                    publishDecision(entry, validateDecision(entry));
                } else {
                    if (entries.containsKey(entry.id())) {
                        throw new IllegalArgumentException("Repeated journal operation ID");
                    }
                    Change change = evaluate(entry);
                    if (entry.operation() == Operation.BUY_USDT || entry.operation() == Operation.SELL_USDT) {
                        registerPreparation(entry);
                    } else {
                        publish(change);
                    }
                }
            } catch (RuntimeException error) {
                throw new IOException("Invalid exchange journal record at " + offset, error);
            }
            offset += HEADER_SIZE + length;
        }
        if (offset < end) {
            journal.truncate(offset);
            journal.force(true);
        }
        journal.position(offset);
    }

    private void readFully(ByteBuffer buffer) throws IOException {
        while (buffer.hasRemaining()) {
            if (journal.read(buffer) < 0) {
                throw new IOException("Unexpected end of exchange journal");
            }
        }
        buffer.flip();
    }

    private static BigDecimal normalize(Operation operation, BigDecimal amount) {
        BigDecimal canonical = amount.stripTrailingZeros();
        int sign = canonical.signum();
        BigDecimal maximum = switch (operation) {
            case FUT_CLOSE, FUT_AUTO_CLOSE -> BigDecimal.TEN.pow(180);
            case PAYOUT, SPOT_SELL -> BigDecimal.TEN.pow(100);
            case SPOT_BUY -> SpotMath.MAX_BUY_USDT;
            case SPOT_LIMIT, SPOT_ORDER, SPOT_PEAK, SPOT_CANCEL, SPOT_TRANSFER, MINING_CREDIT -> ExchangeRates.MAX_TOKEN_QUANTITY;
            case FUT_OPEN, FUT_INCREASE, FUT_MARGIN, FUT_LIQUIDATE, FUT_PROTECT, FUT_TRAIL,
                    FUT_LIMIT, FUT_CANCEL_LIMIT, FUT_FILL_LIMIT -> ExchangeRates.MAX_FUTURES_MARGIN_USDT;
            default -> ExchangeRates.MAX_USDT;
        };
        if (sign < 0 || (sign == 0 && operation != Operation.SET && operation != Operation.SPOT_LIMIT
                && operation != Operation.SPOT_CANCEL && operation != Operation.FUT_CLOSE
                && operation != Operation.FUT_AUTO_CLOSE && operation != Operation.FUT_LIQUIDATE
                && operation != Operation.FUT_PROTECT && operation != Operation.FUT_TRAIL
                && operation != Operation.FUT_CANCEL_LIMIT && operation != Operation.GAME_WALLET && operation != Operation.TEAM_MERGE && operation != Operation.TEAM_DISBAND) || canonical.scale() > 8
                || canonical.compareTo(maximum) > 0) {
            throw new IllegalArgumentException("Invalid USDT amount");
        }
        return canonical.setScale(8, RoundingMode.UNNECESSARY);
    }

    private static byte[] encode(Entry entry) {
        // Fee holds are deliberately new journal operations. An older reader must fail closed rather
        // than forget a live reservation. Rollback requires the matching pre-upgrade world/journal backup.
        String operation=entry.operation().name(),debit=entry.amount().toPlainString(),details=entry.details();
        if(entry.fundingTeam()!=null||entry.recipientTeam()!=null){
            return String.join("\t",entry.id().toString(),Long.toString(entry.time().toEpochMilli()),operation,
                    entry.player().toString(),Objects.toString(entry.other(),""),debit,Objects.toString(details,""),
                    Objects.toString(entry.fundingTeam(),""),Objects.toString(entry.recipientTeam(),"")).getBytes(StandardCharsets.US_ASCII);
        }
        // Previous readers accept exactly six or seven columns and normalize the debit as BigDecimal.
        // A leading plus identifies a typed shop receipt without changing its number, UUID, or canonical payout
        // text. Prior versions apply the same money and recognize a retried sale as the same receipt.
        if(entry.operation()==Operation.SHOP_PURCHASE){
            operation=Operation.GAME_WALLET.name();
            debit="+"+debit;
            details=WALLET_ZERO;
        }else if(entry.operation()==Operation.SHOP_SALE){
            operation=Operation.GAME_WALLET.name();
            debit="+"+WALLET_ZERO;
            details=details==null?entry.amount().toPlainString():WALLET_ZERO;
        }
        // Realty uses leading zeroes instead of Shop's leading plus. An older reader sees the
        // same debit/credit under the same game-wallet UUID and applies any history marker as zero.
        if (isRealtyWallet(entry.operation())) {
            operation = Operation.GAME_WALLET.name();
            boolean fresh = entry.details() == null;
            boolean purchase = entry.operation() == Operation.REALTY_PURCHASE;
            debit = "00" + (fresh && purchase ? debit : WALLET_ZERO);
            details = fresh && !purchase ? entry.amount().toPlainString() : WALLET_ZERO;
        }
        String base = String.join("\t", entry.id().toString(), Long.toString(entry.time().toEpochMilli()),
                operation, entry.player().toString(), Objects.toString(entry.other(), ""), debit);
        return (details == null ? base : base + "\t" + details).getBytes(StandardCharsets.US_ASCII);
    }

    private Entry decode(byte[] bytes) {
        String[] fields = new String(bytes, StandardCharsets.US_ASCII).split("\t", -1);
        if (fields.length != 6 && fields.length != 7 && fields.length != 9) {
            throw new IllegalArgumentException("Invalid journal fields");
        }
        Operation operation = Operation.valueOf(fields[2]);
        String details = fields.length >= 7 && !fields[6].isEmpty() ? fields[6] : null;
        UUID fundingTeam=fields.length==9&&!fields[7].isEmpty()?UUID.fromString(fields[7]):null;
        UUID recipientTeam=fields.length==9&&!fields[8].isEmpty()?UUID.fromString(fields[8]):null;
        if(fields.length==9&&fundingTeam==null&&recipientTeam==null)throw new IllegalArgumentException("Empty funding fields");
        if (details != null && operation != Operation.TRANSFER && operation != Operation.SPOT_TRANSFER
                && operation != Operation.GAME_WALLET && operation != Operation.MINING_CREDIT
                && !(isRealtyFeeOperation(operation) && details.matches("[0-9a-f-]{36}"))
                && !(operation == Operation.ME_RESERVE && MeMarketWallet.validDetail(details))
                && !((operation == Operation.ME_CAPTURE || operation == Operation.ME_RELEASE) && details.matches("[0-9a-f-]{36}"))
                && !(operation == Operation.SHOP_SALE && details.matches("[0-9a-f-]{36}"))
                && !((operation==Operation.TEAM_SALE_PIN||operation==Operation.TEAM_OBLIGATION_PIN||operation==Operation.TEAM_OBLIGATION_RELEASE||operation==Operation.TEAM_SALE_RELEASE)&&details.matches("[0-9a-f-]{36}"))
                && !(isSpotTrade(operation) && details.matches("[A-Z]+:[0-9]+(\\.[0-9]{1,8})?(:[0-9a-f-]{36})?"))
                && operation!=Operation.TEAM_MERGE
                && !(operation == Operation.SPOT_LIMIT && details.matches("[A-Z]+"))
                && !(operation == Operation.SELL_USDT && details.matches("fee:[0-9]+(\\.[0-9]+)?"))
                && operation != Operation.SPOT_ORDER && operation != Operation.SPOT_PEAK && operation != Operation.SPOT_CANCEL
                && !isFutures(operation)) {
            throw new IllegalArgumentException("Invalid journal details");
        }
        BigDecimal amount = new BigDecimal(fields[5]);
        if (operation != Operation.COMMIT_EMC && operation != Operation.ABORT_EMC && operation != Operation.CHAT_DELIVERED) {
            amount = normalize(operation, amount);
        }
        UUID id=UUID.fromString(fields[0]),player=UUID.fromString(fields[3]);
        Instant time=Instant.ofEpochMilli(Long.parseLong(fields[1]));
        UUID other=fields[4].isEmpty()?null:UUID.fromString(fields[4]);
        if (fields.length!=9 && operation == Operation.GAME_WALLET && fields[5].startsWith("00")) {
            if (other != null || details == null || !fields[5].equals("00" + amount.toPlainString()))
                throw new IllegalArgumentException("Invalid realty receipt encoding");
            BigDecimal credit = normalize(Operation.GAME_WALLET, new BigDecimal(details));
            if (!details.equals(credit.toPlainString()))
                throw new IllegalArgumentException("Invalid realty credit encoding");
            if (amount.signum() > 0 && credit.signum() == 0)
                return new Entry(id, time, Operation.REALTY_PURCHASE, player, null, amount);
            if (amount.signum() == 0 && credit.signum() > 0)
                return new Entry(id, time, Operation.REALTY_REFUND, player, null, credit);
            if (amount.signum() == 0 && credit.signum() == 0 && id.version() == 9) {
                UUID original = uuidVersion(id, 3);
                Entry legacy = entries.get(original);
                boolean purchase = legacy != null && legacy.amount().signum() > 0;
                BigDecimal previous = legacyRealtyAmount(legacy, player, purchase);
                if (previous != null) return new Entry(id, time, purchase ? Operation.REALTY_PURCHASE
                        : Operation.REALTY_REFUND, player, null, previous, original.toString());
            }
            throw new IllegalArgumentException("Invalid realty journal marker");
        }
        if(fields.length!=9&&operation==Operation.GAME_WALLET&&fields[5].startsWith("+")){
            if(other!=null||details==null||!fields[5].equals("+"+amount.toPlainString()))
                throw new IllegalArgumentException("Invalid shop receipt encoding");
            BigDecimal payout=normalize(Operation.GAME_WALLET,new BigDecimal(details));
            if(!details.equals(payout.toPlainString()))throw new IllegalArgumentException("Invalid shop payout encoding");
            if(amount.signum()>0&&payout.signum()==0)return new Entry(id,time,Operation.SHOP_PURCHASE,player,null,amount);
            if(amount.signum()==0&&payout.signum()>0)return new Entry(id,time,Operation.SHOP_SALE,player,null,payout);
            // Neutral markers retain the v3 legacy sale UUID payload, changing only the version nibble to v8.
            if(amount.signum()==0&&payout.signum()==0&&id.version()==8){
                UUID original=uuidVersion(id,3);
                Entry legacy=entries.get(original);
                if(legacy!=null&&legacy.details()!=null){
                    BigDecimal proceeds=normalize(Operation.SHOP_SALE,new BigDecimal(legacy.details()));
                    return new Entry(id,time,Operation.SHOP_SALE,player,null,proceeds,original.toString());
                }
            }
            throw new IllegalArgumentException("Invalid shop journal marker");
        }
        return new Entry(id,time,operation,player,other,amount,details,fundingTeam,recipientTeam);
    }

    private static int checksum(byte[] bytes) {
        CRC32 checksum = new CRC32();
        checksum.update(bytes);
        return (int) checksum.getValue();
    }

    @Override
    public synchronized void close() throws IOException {
        try (journal) {
            lock.release();
        }
    }
}
