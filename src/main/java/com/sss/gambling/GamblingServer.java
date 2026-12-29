package com.sss.gambling;

import static com.sss.cryptoeconomy.DiagnosticProbe.reject;

import com.sss.cryptoeconomy.CryptoEconomy;
import com.sss.cryptoeconomy.LaptopGamblingMenu;
import com.sss.cryptoeconomy.LaptopOrigin;

import com.mojang.logging.LogUtils;
import com.sss.cryptoexchange.economy.GameWallet;
import com.sss.cryptoexchange.economy.GameWallet.ReceiptStatus;
import java.nio.charset.StandardCharsets;
import java.math.BigInteger;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.util.Util;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.slf4j.Logger;

import static com.sss.gambling.GamblingNetwork.*;

@EventBusSubscriber(modid = CryptoEconomy.ID)
public final class GamblingServer {
    private static final Logger LOG = LogUtils.getLogger();
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static UUID RUN = UUID.randomUUID();
    private static final String DATA = "crypto_economy_gambling_usdt_cent_v1";
    private static final int ACTION_INTERVAL_MS = 100, STATUS_INTERVAL_MS = 200;
    private static final BigInteger MAX_SYNC_USDT_CENTS = GamblingWagers.MAX_BALANCE;

    private static final class Session {
        UUID token = UUID.randomUUID();
        UUID displayedFundingTeam;
        boolean displayedFundingKnown;
        int menu = -1, commandMenu = -1;
        LaptopGamblingMenu laptopMenu;
        Boolean publicCommand;
        long nextGame, nextStatus, nextAction;
        boolean awaitingBetReady, rateLimited, retrySavedLottery;
        ServerPlayer actor;
        boolean journalReady, journalWarned, plinkoBlocked;
        Result retryTerminal;
        Crash running;
        MineRound mineRound;
        SlotsPurchase slotsPurchase;
        MineBoard mineBoard = MineBoard.EMPTY;

        boolean active() { return running != null || mineRound != null; }
        boolean betsOpen(long now) { return journalReady && !active() && now >= nextGame; }
    }

    private record Crash(UUID id, long start, long wager, int point, int cap, int autoTarget) {}

    private record MineRound(UUID id, long wager, int count, int mask, int rtp) {}

    public static boolean openCommand(ServerPlayer player) {
        var wallet = provider(player);
        if (!player.isAlive() || player.containerMenu != player.inventoryMenu) return false;
        Session s = SESSIONS.computeIfAbsent(player.getUUID(), id -> new Session());
        if (!ready(player, wallet, s) || (s.active() && s.menu != s.commandMenu)) return false;
        if (s.commandMenu >= -1) s.commandMenu = RANDOM.nextInt(Integer.MIN_VALUE, -1);
        s.menu = s.commandMenu;
        s.laptopMenu = null;
        s.token = UUID.randomUUID();
        s.slotsPurchase = null;
        send(player, wallet, s, Util.getMillis(), "open_gui");
        return true;
    }

    public static boolean openLaptop(ServerPlayer player, LaptopOrigin origin) {
        if (!player.isAlive() || !origin.valid(player) || !GamblingApp.laptopAppEnabled()) return false;
        Session s = SESSIONS.computeIfAbsent(player.getUUID(), id -> new Session());
        // A wager bound to a previous window must finish under its pre-existing close path.
        if (s.active()) return false;
        var wallet = provider(player);
        if (!ready(player, wallet, s)) return false;
        var menu = LaptopGamblingMenu.open(player, origin);
        if (menu == null) return false;
        s.commandMenu = -1;
        s.laptopMenu = menu;
        s.menu = menu.containerId;
        s.token = UUID.randomUUID();
        s.slotsPurchase = null;
        send(player, wallet, s, Util.getMillis(), "open_gui");
        return true;
    }

    static void handle(ServerPlayer player, Request request) {
        if (player == null || request.action() < STATUS || request.action() > PLINKO_MASS) {
            reject("gambling","request","invalid_action_or_sender");return;
        }
        Session session = SESSIONS.get(player.getUUID());
        if (!validMenu(player, session, request.menu())) {
            if(request.action()!=STATUS&&request.action()!=CLOSE_GUI)reject("gambling",diagnosticAction(request.action()),"stale_menu");
            return;
        }
        if (request.action() == CLOSE_GUI) {
            if (request.menu() < -1) session.commandMenu = -1;
            closeRound(player, provider(player), session);
            return;
        }
        var wallet = provider(player);

        long now = Util.getMillis();
        session = SESSIONS.computeIfAbsent(player.getUUID(), id -> new Session());
        if (!ready(player, wallet, session)) { send(player, wallet, session, now, "wait"); return; }
        if (request.action() == STATUS) {
            if (now < session.nextStatus) return;
            session.nextStatus = now + STATUS_INTERVAL_MS;
            advance(player, wallet, session, now);
            send(player, wallet, session, now, session.journalReady ? "ready" : "wait");
            return;
        }
        if (now < session.nextAction) {
            if (session.token.equals(request.token())) {
                if(!session.rateLimited)reject("gambling",diagnosticAction(request.action()),"rate_limit");
                session.rateLimited = true;
            }
            return;
        }
        session.rateLimited = false;
        // The token belongs to the account that was shown to this client. Never authorize a
        // new request against a different account after a founder or membership change.
        if(!fundingCurrent(player,session)){
            session.token=UUID.randomUUID();
            session.slotsPurchase=null;
            send(player,wallet,session,now,"stale");
            return;
        }
        session.nextAction = now + ACTION_INTERVAL_MS;
        String status = "stale";
        if (session.token.equals(request.token())) {
            session.token = UUID.randomUUID();
            Crash before = session.running;
            advance(player, wallet, session, now);
            if (request.action() == CASH_OUT && before != null && session.running == null) {
                status = "result";
            } else {
                status = play(player, wallet, session, request, now);
            }
        }
        if (!session.journalReady) status = "wait";
        if(diagnosticRejection(status))reject("gambling",diagnosticAction(request.action()),status);
        send(player, wallet, session, now, status);
    }

    private static String diagnosticAction(int action){
        return switch(action){
            case CRASH -> "crash"; case ROULETTE -> "roulette"; case UPGRADER -> "upgrader";
            case MINES -> "mines"; case CASES -> "cases"; case SLOTS -> "slots";
            case LOTTERY -> "lottery"; case CASH_OUT -> "crash_cash_out";
            case MINE_REVEAL -> "mine_reveal"; case MINE_CASH_OUT -> "mine_cash_out";
            case MINE_RANDOM -> "mine_random"; case LOTTERY_SCRATCH -> "lottery_scratch";
            case LOTTERY_AUTO -> "lottery_auto"; case LOTTERY_REBUY -> "lottery_rebuy";
            case SLOTS_NEXT -> "slots_next"; case SLOTS_ACK -> "slots_ack"; case SLOTS_QUOTE -> "slots_quote";
            case PLINKO_DROP -> "plinko_drop"; case PLINKO_MASS -> "plinko_mass";
            default -> "action";
        };
    }

    // Only fixed, real action rejections. Partial ticket progress and status polling are not errors.
    private static boolean diagnosticRejection(String status){
        return switch(status){
            case "stale","disabled","wait","plinko_busy","lottery_active","lottery_recovery",
                    "choice","wager","funds","auto","payout","upgrade_limit","mine_pick","lottery_pick",
                    "slots_quote_needed","slots_buy_min","slots_continue","slots_reset_needed" -> true;
            default -> false;
        };
    }

    static boolean allowsRequest(Limits limits, int action) {
        int game = switch (action) {
            case CRASH, ROULETTE, UPGRADER, MINES, CASES, SLOTS, LOTTERY -> action;
            case LOTTERY_REBUY -> LOTTERY;
            case SLOTS_QUOTE -> SLOTS;
            case PLINKO_DROP, PLINKO_MASS -> PLINKO;
            default -> 0;
        };
        return game == 0 || limits.allows(game);
    }

    private static String play(ServerPlayer player, WalletAccount wallet, Session s, Request r, long now) {
        Limits limits = GamblingConfig.limits();
        if (!allowsRequest(limits, r.action())) {
            s.slotsPurchase = null;
            return "disabled";
        }
        CompoundTag playerData = data(player);
        if (!s.active() && com.sss.cryptoeconomy.PortNbt.hasUuid(playerData.getCompoundOrEmpty("pending"), "id")) return "wait";
        CompoundTag slots = playerData.getCompoundOrEmpty(SlotsState.STATE);
        if (r.action() == PLINKO_DROP || r.action() == PLINKO_MASS) {
            if (!s.betsOpen(now) || s.plinkoBlocked || slots.getBooleanOr("active", false) || com.sss.cryptoeconomy.PortNbt.hasUuid(playerData.getCompoundOrEmpty("pending"),"id")
                    || com.sss.cryptoeconomy.PortNbt.hasUuid(LotteryState.active(playerData.getCompoundOrEmpty(LotteryState.KEY)),"id")) return "wait";
            return playPlinko(player, wallet, playerData, limits, r);
        }
        if (!PlinkoState.active(playerData.getCompoundOrEmpty(PlinkoState.KEY)).isEmpty()) return "plinko_busy";
        if (r.action() == LOTTERY || r.action() == LOTTERY_SCRATCH || r.action() == LOTTERY_AUTO || r.action() == LOTTERY_REBUY) {
            if (slots.getBooleanOr("active", false) || s.active()) return "wait";
            return playLottery(player, wallet, s, r, now, playerData);
        }
        if (r.action() == SLOTS_QUOTE) {
            s.slotsPurchase = null;
            if (!s.betsOpen(now) || slots.getBooleanOr("active", false)) return "wait";
            if (com.sss.cryptoeconomy.PortNbt.hasUuid(LotteryState.active(playerData.getCompoundOrEmpty(LotteryState.KEY)),"id")) return "lottery_active";
            if (r.target() < 0 || r.target() > 1) return "choice";
            var quote = SlotsPurchase.quote(slots, now, r.wager(), r.choice(), r.target() == 1);
            if (quote == null) return "stale";
            if (quote.wager() < Math.max(SlotsRules.MIN_BUY, limits.min())
                    || quote.wager() > GamblingWagers.maximum(limits, SLOTS, 0, null)) return "wager";
            s.slotsPurchase = quote;
            return "slots_quote";
        }
        if (r.action() == SLOTS_ACK) {
            s.slotsPurchase = null;
            if (slots.getBooleanOr("active", false) || !com.sss.cryptoeconomy.PortNbt.hasUuid(slots,"id")) return "stale";
            var after = playerData.copy();
            after.getCompoundOrEmpty(SlotsState.STATE).putBoolean("ack", true);
            return commit(player, wallet, after, null) ? "slots_ack" : "wait";
        }
        if (r.action() == SLOTS || r.action() == SLOTS_NEXT) {
            return playSlots(player, wallet, s, r, now, playerData, slots);
        }
        if (slots.getBooleanOr("active", false)) return "slots_resume";
        if (r.action() == MINE_REVEAL || r.action() == MINE_RANDOM || r.action() == MINE_CASH_OUT) {
            return playMineTurn(player, wallet, s, r);
        }
        if (r.action() == CASH_OUT) {
            if (s.running == null) return "stale";
            int at = GamblingRules.crashAt(now - s.running.start());
            settle(player, wallet, s, GamblingRules.multiply(s.running.wager(), at, 100), at);
            return "result";
        }

        if (!s.betsOpen(now) || com.sss.cryptoeconomy.PortNbt.hasUuid(data(player).getCompoundOrEmpty("pending"),"id")) return "wait";
        long wager = r.wager();
        if (wager < limits.min() || wager > GamblingWagers.maximum(limits, r.action(), r.choice(), null)) return "wager";
        if (wallet.balance().compareTo(BigInteger.valueOf(wager)) < 0) return "funds";

        long payout;
        int detail;
        UUID round = UUID.randomUUID();
        switch (r.action()) {
            case CRASH -> {
                int cap = GamblingRules.CRASH_MAX_MULTIPLIER;
                if (!GamblingRules.validAutoTarget(r.target())) return "auto";
                if (!canFitCrashPayout(wallet.balance(), wager)) return "payout";
                int point = GamblingRules.crashPoint(RANDOM.nextDouble(), limits.rtp(), cap);
                s.running = new Crash(round, -1, wager, point, cap, (int) r.target());
                if (!debit(player, wallet, round, wager, CRASH)) {
                    if (s.journalReady) s.running = null;
                    return "funds";
                }
                anchorCrash(s);
                advance(player, wallet, s, Util.getMillis());
                return s.running == null ? "result" : "running";
            }
            case ROULETTE -> {
                if (r.choice() < 0 || r.choice() >= GamblingRules.ROULETTE_CHOICES) return "choice";
                long win = GamblingRules.roulettePayout(wager, limits.rtp(), r.choice());
                if (!validPayout(win, wager, limits) || !canCredit(wallet.balance(), win - wager)) return "payout";
                detail = RANDOM.nextInt(37);
                payout = GamblingRules.rouletteWins(detail, r.choice()) ? win : 0;
            }
            case UPGRADER -> {
                if (r.target() <= wager) return "payout";
                if (r.target() > GamblingRules.upgradePayoutLimit(wager, limits.rtp())) {
                    return "upgrade_limit";
                }
                if (!canCredit(wallet.balance(), r.target() - wager)) return "payout";
                double chance = GamblingRules.upgradeChance(wager, r.target(), limits.rtp());
                payout = RANDOM.nextDouble() < chance
                        ? r.target() : 0;
                detail = 2 + (int) Math.round(chance * 1_000_000);
            }
            case MINES -> {
                int count = r.choice();
                if (count < 1 || count >= GamblingRules.MINE_CELLS) return "choice";
                if (!canCredit(wallet.balance(), GamblingRules.minesPayout(wager, count,
                        GamblingRules.MINE_CELLS - count, limits.rtp()) - wager)) return "payout";
                s.mineRound = new MineRound(round, wager, count, GamblingRules.minesMask(RANDOM, count), limits.rtp());
                s.mineBoard = new MineBoard(count, 0, -1, 0, wager, 0, true, round);
                if (!debit(player, wallet, round, wager, MINES)) {
                    if (s.journalReady) { s.mineRound = null; s.mineBoard = MineBoard.EMPTY; }
                    return "funds";
                }
                return "running";
            }
            case CASES -> {
                if (r.choice() < 0 || r.choice() >= CasesRules.Difficulty.ALL.size()) return "choice";
                var difficulty = CasesRules.Difficulty.ALL.get(r.choice());
                int maximum = difficulty.drops.get(CasesRules.SUPREME).multiplier();
                if (!canFitPayout(wallet.balance(), wager, maximum)) return "payout";
                var drop = CasesRules.roll(r.choice(), RANDOM);
                payout = drop.payout(wager);
                if (!finish(player, wallet, round, new Result(round, CASES, wager, payout, drop.encode(),
                        Result.UNKNOWN_MINES_PAYOUT, System.currentTimeMillis()), wager)) return "funds";
                s.nextGame = Util.getMillis() + GamblingConfig.COOLDOWN.get();
                return "result";
            }
            default -> { return "choice"; }
        }

        Result result = r.action() == ROULETTE ? Result.roulette(round, wager, payout, detail, r.choice())
                : new Result(round, r.action(), wager, payout, detail);
        if (!finish(player, wallet, round, result, wager)) return "funds";
        s.nextGame = Util.getMillis() + GamblingConfig.COOLDOWN.get();
        return "result";
    }

    private static String playPlinko(ServerPlayer player, WalletAccount wallet, CompoundTag playerData, Limits limits, Request request) {
        int rows = request.choice() >> 2, difficulty = request.choice() & 3;
        boolean mass = request.action() == PLINKO_MASS;
        if (!PlinkoRules.valid(rows, difficulty)) return "choice";
        long stake = request.wager(), now = System.currentTimeMillis();
        BigInteger balance = wallet.balance();
        CompoundTag after = playerData.copy(), state = PlinkoState.data(after);
        if (stake < limits.min() || stake > PlinkoRules.maximumStake(limits.max(), balance, PlinkoState.reserved(state), rows, difficulty, mass))
            return "wager";
        if (!PlinkoState.canStart(state, now, stake, rows, difficulty, mass)) return "plinko_busy";
        long cost = PlinkoRules.cost(stake, mass);
        var round = PlinkoState.create(now, stake, rows, difficulty, mass, RANDOM);
        round.putBoolean("journalStake", true);
        PlinkoState.start(state, round);
        return commit(player, wallet, after, GamblingRoundJournal.Op.stake(com.sss.cryptoeconomy.PortNbt.uuid(round, "id"), cost))
                ? "plinko_started" : "funds";
    }

    private static boolean settlePlinko(ServerPlayer player, WalletAccount wallet, Session session, CompoundTag state, long now) {
        if (!PlinkoState.hasDueRound(state, now)) return false;
        int completed = 0;
        boolean changed = false;
        // A series may contain many simultaneous receipts. Commit one paid ball
        // or mass-drop at a time; a failed later payment cannot lose earlier history.
        while (session.journalReady) {
            CompoundTag after = data(player).copy(), copy = PlinkoState.data(after);
            var active = PlinkoState.active(copy);
            int i = 0;
            while (i < active.size() && PlinkoState.ends(active.getCompoundOrEmpty(i)) > now) i++;
            if (i == active.size()) { session.plinkoBlocked = false; break; }
            var round = active.getCompoundOrEmpty(i);
            if (!com.sss.cryptoeconomy.PortNbt.hasUuid(round, "id")) break;
            UUID id = com.sss.cryptoeconomy.PortNbt.uuid(round, "id");
            var stake = wallet.status(id, "stake");
            if (stake == ReceiptStatus.UNAVAILABLE) { session.plinkoBlocked = true; break; }
            if (stake == ReceiptStatus.ABSENT) {
                if (round.getBooleanOr("journalStake", false)) { session.plinkoBlocked = true; break; }
                active.remove(i);
                if (!commit(player, wallet, after, null)) break;
                changed = true;
                continue;
            }
            var paid = new long[]{-1};
            PlinkoState.settleOne(copy, now, settled -> {
                paid[0] = settled.getLongOr("payout", 0L);
                recordSettledRound(after, id, new Result(id, PLINKO, settled.getLongOr("cost", 0L), paid[0],
                        settled.getIntOr("rows", 0) * 4 + settled.getIntOr("difficulty", 0), Result.UNKNOWN_MINES_PAYOUT, now));
            });
            var op = paid[0] < 0 ? null : GamblingRoundJournal.Op.terminal(id, paid[0], round.getLongOr("cost", 0L));
            if (!commit(player, wallet, after, op)) break;
            changed = true;
            if (op != null) completed++;
        }
        if (PlinkoState.finishesPaidSeries(PlinkoState.data(data(player)), completed))
            session.nextGame = Util.getMillis() + GamblingConfig.COOLDOWN.get();
        return changed;
    }

    private static LotteryWalletRecovery.Status recoverLottery(ServerPlayer player, WalletAccount wallet,
                                                                  CompoundTag after, boolean saved) {
        var lottery = LotteryState.data(after);
        var ticket = lottery.getCompoundOrEmpty("operation").getCompoundOrEmpty("ticket");
        var plan = new PlannedWallet(wallet, ticket.getLongOr("price", 0L));
        var status = LotteryWalletRecovery.recover(lottery, player.getUUID(), plan, saved, t ->
                recordSettledRound(after, com.sss.cryptoeconomy.PortNbt.uuid(t, "id"), new Result(com.sss.cryptoeconomy.PortNbt.uuid(t, "id"), LOTTERY,
                        t.getLongOr("price", 0L), t.getLongOr("payout", 0L), t.getIntOr("type", 0),
                        Result.UNKNOWN_MINES_PAYOUT, t.getLongOr("completedAt", 0L))));
        if (plan.op != null && status != LotteryWalletRecovery.Status.COMPLETE) return status;
        return commit(player, wallet, after, plan.op) ? status : LotteryWalletRecovery.Status.RETRY;
    }

    private static String playLottery(ServerPlayer player, WalletAccount wallet, Session session, Request request,
                                       long now, CompoundTag playerData) {
        UUID owner = player.getUUID();
        if (session.retrySavedLottery || recoverLottery(player, wallet, playerData.copy(), false) != LotteryWalletRecovery.Status.COMPLETE) return "lottery_recovery";
        playerData = data(player).copy();
        CompoundTag lottery = LotteryState.data(playerData);
        CompoundTag ticket = LotteryState.active(lottery);
        if (request.action() == LOTTERY || request.action() == LOTTERY_REBUY) {
            if (com.sss.cryptoeconomy.PortNbt.hasUuid(ticket,"id")) return "lottery_active";
            if (!session.betsOpen(now) || com.sss.cryptoeconomy.PortNbt.hasUuid(playerData.getCompoundOrEmpty("pending"),"id")) return "wait";
            LotteryRules.Type type;
            long price;
            if (request.action() == LOTTERY_REBUY) {
                var previous = LotteryState.repeatSource(lottery, owner, request.mineRound());
                if (previous == null) return "stale";
                type = LotteryState.type(previous);
                price = previous.getLongOr("price", 0L);
            } else {
                type = LotteryRules.Type.fromId(request.choice());
                price = request.wager();
            }
            if (type == null) return "choice";
            Limits limits = GamblingConfig.limits();
            if (price < Math.max(LotteryRules.MIN_PRICE, limits.min()) || price > GamblingWagers.maximum(limits, LOTTERY, type.ordinal(), null)
                    || !LotteryRules.canRepresentPayout(type, price)) return "wager";
            BigInteger balance = wallet.balance();
            if (balance.compareTo(BigInteger.valueOf(price)) < 0) return "funds";
            if (balance.add(BigInteger.valueOf(price * (type.maximum - 1L))).compareTo(MAX_SYNC_USDT_CENTS) > 0) return "payout";
            ticket = LotteryState.newTicket(owner, UUID.randomUUID(), type, price, RANDOM);
            ticket.putBoolean("journalStake", true);
            LotteryState.prepare(lottery, ticket, balance, false);
            if (recoverLottery(player, wallet, playerData, false) != LotteryWalletRecovery.Status.COMPLETE) return "lottery_recovery";
            return "lottery_bought";
        }
        if (!LotteryState.belongs(ticket, owner, request.mineRound())) return "stale";
        int cell = request.action() == LOTTERY_AUTO ? LotteryState.autoCell(ticket, RANDOM) : request.choice();
        LotteryScratch mask = request.action() == LOTTERY_AUTO
            ? LotteryScratch.full(LotteryState.type(ticket) == LotteryRules.Type.LUCKY) : request.scratch();
        if (!LotteryState.scratch(ticket, cell, mask)) return "lottery_pick";
        if (!LotteryState.finish(ticket, System.currentTimeMillis()))
            return commit(player, wallet, playerData, null) ? "lottery_scratch" : "lottery_recovery";
        LotteryState.prepare(lottery, ticket, wallet.balance(), true);
        if (recoverLottery(player, wallet, playerData, false) != LotteryWalletRecovery.Status.COMPLETE) return "lottery_recovery";
        session.nextGame = now + GamblingConfig.COOLDOWN.get();
        return "lottery_result";
    }

    private static String playMineTurn(ServerPlayer p, WalletAccount wallet, Session s, Request request) {
        MineRound round = s.mineRound;
        if (round == null || !s.mineBoard.active()) return "stale";
        MineBoard board = s.mineBoard;
        if (request.action() == MINE_CASH_OUT) {
            if (board.revealed() == 0) return "mine_pick";
            settleMines(p, wallet, s, board.payout(), -1);
            return "result";
        }
        int cell = request.choice();
        if (request.action() == MINE_RANDOM) {
            var pending = data(p).getCompoundOrEmpty("pending");
            UUID paidRound = com.sss.cryptoeconomy.PortNbt.hasUuid(pending,"id") ? com.sss.cryptoeconomy.PortNbt.uuid(pending,"id") : null;
            if (!MineTileChoice.matchesRound(request.mineRound(), round.id(), paidRound, board)) return "stale";
            cell = MineTileChoice.choose(board.revealed(), RANDOM);
            if (cell < 0) return "mine_pick";
        }
        if (cell < 0 || cell >= GamblingRules.MINE_CELLS) return "choice";
        int bit = 1 << cell;
        if ((board.revealed() & bit) != 0) return "mine_pick";
        if ((round.mask() & bit) != 0) {
            settleMines(p, wallet, s, 0, cell);
            return "result";
        }
        int revealed = board.revealed() | bit;
        int picks = Integer.bitCount(revealed);
        long payout = GamblingRules.minesPayout(round.wager(), round.count(), picks, round.rtp());
        s.mineBoard = new MineBoard(round.count(), revealed, -1, 0, round.wager(), payout, true, round.id());
        if (picks == GamblingRules.MINE_CELLS - round.count()) {
            settleMines(p, wallet, s, payout, -1);
            return "result";
        }
        return "running";
    }

    private static boolean validPayout(long payout, long wager, Limits limits) {
        return payout > wager
                && payout <= GamblingRules.cappedPayout(wager, limits.rouletteCap(), 100);
    }

    static boolean canFitCrashPayout(BigInteger balance, long wager) {
        return canFitPayout(balance, wager, GamblingRules.CRASH_MAX_MULTIPLIER);
    }

    private static boolean canFitPayout(BigInteger balance, long wager, int multiplier) {
        long payout = GamblingRules.multiply(wager, multiplier, GamblingRules.HUNDREDTHS);
        return canCredit(balance, payout - wager);
    }

    private static boolean canCredit(BigInteger balance, long delta) {
        return balance.add(BigInteger.valueOf(delta)).compareTo(MAX_SYNC_USDT_CENTS) <= 0;
    }

    private static void anchorCrash(Session s) {
        Crash c = s.running;
        if (c != null && c.start() < 0)
            s.running = new Crash(c.id(), Util.getMillis(), c.wager(), c.point(), c.cap(), c.autoTarget());
    }

    private static boolean advance(ServerPlayer p, WalletAccount wallet, Session s, long now) {
        Crash running = s.running;
        if (running == null || running.start() < 0) return false;
        int at = GamblingRules.crashAt(now - running.start());
        if (GamblingRules.crashAutoReached(at, running.point(), running.autoTarget())) {
            int target = running.autoTarget();
            settle(p, wallet, s, GamblingRules.multiply(running.wager(), target, 100), target);
        } else if (at > running.point() && running.point() < running.cap()) {
            settle(p, wallet, s, 0, running.point());
        } else if (at >= running.cap()) {
            settle(p, wallet, s, GamblingRules.multiply(running.wager(), running.cap(), 100), running.cap());
        } else {
            return false;
        }
        return true;
    }

    private static void settle(ServerPlayer p, WalletAccount wallet, Session s, long payout, int detail) {
        Crash round = s.running;
        s.running = null;
        int point = detail >= 0 ? round.point() : Result.UNKNOWN_CRASH_POINT;
        settlePending(p, wallet, s, round.id(), new Result(round.id(), CRASH, round.wager(), payout, detail,
                Result.UNKNOWN_MINES_PAYOUT, System.currentTimeMillis(), point));
    }

    private static void settleMines(ServerPlayer p, WalletAccount wallet, Session s, long payout, int exploded) {
        MineRound round = s.mineRound;
        s.mineRound = null;
        MineBoard board = s.mineBoard;
        int revealed = board.revealed();
        long reachedPayout = revealed == 0 ? round.wager() : board.payout();
        boolean committed = settlePending(p, wallet, s, round.id(), new Result(round.id(), MINES, round.wager(), payout,
                Integer.bitCount(revealed), reachedPayout));
        s.mineBoard = board.settled(payout, exploded, round.mask(), committed);
    }

    private static String playSlots(ServerPlayer p, WalletAccount wallet, Session session, Request request,
                                    long now, CompoundTag data, CompoundTag previous) {
        if (!session.betsOpen(now) || com.sss.cryptoeconomy.PortNbt.hasUuid(data.getCompoundOrEmpty("pending"),"id")) return "wait";
        boolean starting = request.action() == SLOTS;
        if (starting && com.sss.cryptoeconomy.PortNbt.hasUuid(LotteryState.active(data.getCompoundOrEmpty(LotteryState.KEY)),"id")) return "lottery_active";
        boolean active = previous.getBooleanOr("active", false);
        if (!SlotsState.canAdvance(previous, starting)) return active ? "slots_resume" : "stale";
        SlotsRules.Round round;
        UUID id;
        if (starting) {
            long wager = request.wager();
            int choice = request.choice(), buy = choice & 3;
            if ((choice & ~7) != 0 || buy > SlotsRules.BUYS.size()) return "choice";
            SlotsPurchase quote = session.slotsPurchase;
            if (buy != 0 && ((choice & 4) == 0 || quote == null || !quote.confirms(previous, now, wager, buy)))
                return "slots_quote_needed";
            if (SlotsPurchase.hasSummary(previous) && (buy == 0 || !quote.repeat())) return "slots_continue";
            Limits limits = GamblingConfig.limits();
            if (wager < Math.max(SlotsRules.MIN_WAGER, limits.min())
                    || wager > GamblingWagers.maximum(limits, SLOTS, 0, null)) return "wager";
            if (buy != 0 && wager < SlotsRules.MIN_BUY) return "slots_buy_min";
            session.slotsPurchase = null;
            long cost = SlotsRules.cost(wager, buy);
            BigInteger balance = wallet.balance();
            if (balance.compareTo(BigInteger.valueOf(cost)) < 0) return "funds";
            if (balance.add(BigInteger.valueOf(wager * SlotsRules.MAX_WIN - cost)).compareTo(MAX_SYNC_USDT_CENTS) > 0)
                return "payout";
            int[] progress = SlotsRules.progress(SlotsState.board(previous));
            boolean reset = buy > 0 || previous.getLongOr("wager", 0L) != wager;
            if (reset && (choice & 4) == 0 && (SlotsRules.count(progress, SlotsRules.SCATTER) > 0
                    || SlotsRules.count(progress, SlotsRules.SUPER_SCATTER) > 0)) return "slots_reset_needed";
            round = new SlotsRules.Round(wager, cost, reset ? SlotsRules.initialBoard() : progress, buy);
            id = UUID.randomUUID();
        } else {
            id = com.sss.cryptoeconomy.PortNbt.uuid(previous,"id");
            round = SlotsState.load(previous);
            if (wallet.balance().add(BigInteger.valueOf(round.wager * SlotsRules.MAX_WIN)).compareTo(MAX_SYNC_USDT_CENTS) > 0)
                return "payout";
        }
        // A purchase creates the paid session before any reels or prize draws.
        boolean purchased = starting && round.buy > 0;
        // Stable across a replay of the surviving checkpoint after a server restart.
        byte[] key = starting ? new byte[32] : com.sss.cryptoeconomy.PortNbt.byteArray(previous,"rngKey");
        if (starting) RANDOM.nextBytes(key);
        if (key.length != 32) return "stale";
        var outcome = slotsOutcome(key, round.spins);
        var spin = purchased ? new SlotsRules.Spin(List.of(), SlotsRules.BASE, round.mode, 0)
                : SlotsRules.spin(round, outcome, true);
        var snapshot = SlotsState.save(id, round, spin);
        boolean secondPlayed = spin.previousMode() == SlotsRules.SECOND
                || !starting && (previous.getBooleanOr("secondPlayed", false) || previous.getIntOr("previousMode", 0) == SlotsRules.SECOND);
        snapshot.putBoolean("secondPlayed", secondPlayed);
        if (round.active()) { snapshot.putByteArray("rngKey", key);
            snapshot.putBoolean("journalStake", starting || previous.getBooleanOr("journalStake", false)); }
        CompoundTag after = data.copy();
        if (!SlotsState.record(after, snapshot)) return "stale";
        if (!starting) {
            ReceiptStatus stake = wallet.status(id, "stake");
            if (stake == ReceiptStatus.UNAVAILABLE) return "wait";
            if (stake == ReceiptStatus.ABSENT) {
                if (previous.getBooleanOr("journalStake", false)) return "wait";
                after = data.copy();
                after.remove(SlotsState.STATE);
                return commit(p, wallet, after, null) ? "stale" : "wait";
            }
        }
        if (!round.active()) {
            long completedAt = System.currentTimeMillis();
            SlotsState.tally(after, round);
            SlotsRankings.record(after, id, round, completedAt, secondPlayed);
            recordSettledRound(after, id, new Result(id, SLOTS, round.spent, round.payout,
                    (int) round.multiplierHundredths(), Result.UNKNOWN_MINES_PAYOUT, completedAt));
        }
        GamblingRoundJournal.Op op = starting
                ? (round.active() ? GamblingRoundJournal.Op.stake(id, round.spent) : GamblingRoundJournal.Op.instant(id, round.spent, round.payout))
                : round.active() ? null : GamblingRoundJournal.Op.terminal(id, round.payout, round.spent);
        if (!commit(p, wallet, after, op)) return starting ? "funds" : "payout";
        session.nextGame = now + GamblingConfig.COOLDOWN.get();
        return purchased ? "slots_bought" : "slots_rolled";
    }

    private static boolean debit(ServerPlayer player, WalletAccount wallet, UUID id, long wager, int game) {
        CompoundTag after = data(player).copy(), pending = new CompoundTag();
        com.sss.cryptoeconomy.PortNbt.putUuid(pending, "id", id);
        com.sss.cryptoeconomy.PortNbt.putUuid(pending, "run", RUN);
        pending.putLong("wager", wager);
        pending.putInt("game", game);
        after.put("pending", pending);
        if (!commit(player, wallet, after, GamblingRoundJournal.Op.stake(id, wager))) {
            reject("gambling", "debit", "wallet_refused"); return false;
        }
        LOG.info("Gambling USDT cents debit player={} round={} wager={}", player.getUUID(), id, wager);
        return true;
    }

    private static boolean settlePending(ServerPlayer p, WalletAccount wallet, Session s, UUID id, Result result) {
        CompoundTag after = data(p).copy(), pending = after.getCompoundOrEmpty("pending");
        if (!com.sss.cryptoeconomy.PortNbt.hasUuid(pending, "id") || !id.equals(com.sss.cryptoeconomy.PortNbt.uuid(pending, "id"))
                || pending.getLongOr("wager", 0L) != result.wager()) {
            reject("gambling", "settlement", "pending_receipt_mismatch"); return false;
        }
        after.remove("pending");
        recordSettledRound(after, id, result);
        s.retryTerminal = result;
        boolean committed = commit(p, wallet, after, GamblingRoundJournal.Op.terminal(id, result.payout(), result.wager()));
        if (!committed) { reject("gambling", "settlement", "recovery_incomplete"); return false; }
        s.retryTerminal = null;
        s.nextGame = Util.getMillis() + GamblingConfig.COOLDOWN.get();
        return true;
    }

    private static boolean finish(ServerPlayer p, WalletAccount wallet, UUID id, Result result, long debit) {
        CompoundTag after = data(p).copy();
        recordSettledRound(after, id, result);
        if (!commit(p, wallet, after, GamblingRoundJournal.Op.instant(id, debit, result.payout()))) {
            reject("gambling", "settlement", "wallet_refused"); return false;
        }
        return true;
    }

    /** Prepare history on a private candidate; publish it only after the wallet commits. */
    static boolean recordSettledRound(CompoundTag data, UUID id, Result result) {
        if (id == null || !id.equals(result.id()) || result.game() < CRASH || result.game() > PLINKO
                || result.wager() <= 0 || result.payout() < 0) return false;
        for (Tag previous : com.sss.cryptoeconomy.PortNbt.list(data,"history", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) previous;
            if (com.sss.cryptoeconomy.PortNbt.hasUuid(entry,"id") && id.equals(com.sss.cryptoeconomy.PortNbt.uuid(entry,"id"))) return false;
        }
        CompoundTag entry = new CompoundTag();
        com.sss.cryptoeconomy.PortNbt.putUuid(entry,"id", id);
        entry.putInt("game", result.game());
        entry.putLong("wager", result.wager());
        entry.putLong("payout", result.payout());
        entry.putInt("detail", result.detail());
        result.storeRouletteChoice(entry);
        if (result.minesReachedPayout() >= 0) entry.putLong("minesReachedPayout", result.minesReachedPayout());
        entry.putLong("completedAt", result.completedAt() > 0 ? result.completedAt() : System.currentTimeMillis());
        if (result.game() == CRASH && result.finalCrash() >= 0) entry.putInt("finalCrash", result.finalCrash());
        ListTag history = com.sss.cryptoeconomy.PortNbt.list(data,"history", Tag.TAG_COMPOUND);
        initTotals(data, history);
        var byGame = initGameTotals(data, history);
        initAchievementBests(data, byGame, history);
        updateAchievementBests(byGame,result.game(),result.wager(),result.payout());
        if (result.game() == CASES) {
            CasesStatistics.add(CasesStatistics.load(byGame, history), result.detail(), result.wager(), result.payout());
        }
        addGameTotal(byGame, result.game(), result.wager(), result.payout());
        data.putString("turnover", amount(data, "turnover").add(BigInteger.valueOf(result.wager())).toString());
        data.putString("paid", amount(data, "paid").add(BigInteger.valueOf(result.payout())).toString());
        history.add(0, entry);
        int sameGame = 0;
        for (int i = 0; i < history.size(); i++) {
            if (history.getCompoundOrEmpty(i).getIntOr("game", 0) == result.game() && ++sameGame > HISTORY_PER_GAME) {
                history.remove(i);
                break;
            }
        }
        data.put("history", history);
        data.putLong("played", data.getLongOr("played", 0L) + 1);
        if (result.payout() > result.wager()) data.putLong("wins", data.getLongOr("wins", 0L) + 1);
        data.putString("net", amount(data, "net").add(BigInteger.valueOf(result.payout() - result.wager())).toString());
        return true;
    }

    private static boolean fundingCurrent(ServerPlayer p,Session s){
        try{return s.displayedFundingKnown&&java.util.Objects.equals(s.displayedFundingTeam,
                com.sss.cryptoexchange.economy.TeamWallet.activeShopTeam(p.level().getServer(),p.getUUID()));}
        catch(RuntimeException unavailable){return false;}
    }
    private static void send(ServerPlayer p, WalletAccount wallet, Session s, long now, String status) {
        try{
            UUID team=com.sss.cryptoexchange.economy.TeamWallet.activeShopTeam(p.level().getServer(),p.getUUID());
            if(!s.displayedFundingKnown||!java.util.Objects.equals(s.displayedFundingTeam,team)){
                s.token=UUID.randomUUID();
                s.slotsPurchase=null;
            }
            s.displayedFundingTeam=team;s.displayedFundingKnown=true;
        }catch(RuntimeException unavailable){s.displayedFundingKnown=false;s.token=UUID.randomUUID();s.slotsPurchase=null;}
        CompoundTag data = data(p);
        List<Result> results = new ArrayList<>();
        ListTag history = com.sss.cryptoeconomy.PortNbt.list(data,"history", Tag.TAG_COMPOUND);
        initTotals(data, history);
        var byGame = initGameTotals(data, history);
        for (Tag tag : history) {
            CompoundTag entry = (CompoundTag) tag;
            if (!com.sss.cryptoeconomy.PortNbt.hasUuid(entry,"id")) com.sss.cryptoeconomy.PortNbt.putUuid(entry,"id", UUID.randomUUID());
            long reachedPayout = com.sss.cryptoeconomy.PortNbt.contains(entry,"minesReachedPayout", Tag.TAG_LONG)
                    ? entry.getLongOr("minesReachedPayout", 0L) : Result.UNKNOWN_MINES_PAYOUT;
            results.add(new Result(com.sss.cryptoeconomy.PortNbt.uuid(entry,"id"), entry.getIntOr("game", 0), entry.getLongOr("wager", 0L),
                    entry.getLongOr("payout", 0L), entry.getIntOr("detail", 0), reachedPayout, entry.getLongOr("completedAt", 0L),
                    com.sss.cryptoeconomy.PortNbt.contains(entry,"finalCrash", Tag.TAG_INT) ? entry.getIntOr("finalCrash", 0) : Result.UNKNOWN_CRASH_POINT,
                    Result.loadRouletteChoice(entry)));
        }
        Crash round = s.journalReady ? s.running : null;
        boolean betReady = s.displayedFundingKnown&&s.betsOpen(now) && now >= s.nextAction && !com.sss.cryptoeconomy.PortNbt.hasUuid(data.getCompoundOrEmpty("pending"),"id");
        s.awaitingBetReady = !s.active() && !betReady;
        var plinko = data.getCompoundOrEmpty(PlinkoState.KEY).copy();
        plinko.putLong("serverTime", System.currentTimeMillis());
        reply(p, new State(s.menu, s.token, wallet.balance().toString(), GamblingConfig.limits(),
                round == null ? -1 : (int) Math.max(0, Util.getMillis() - round.start()),
                round == null ? 0 : round.cap(), round == null ? 0 : round.wager(),
                status, data.getLongOr("played", 0L), data.getLongOr("wins", 0L), amount(data, "net").toString(),
                amount(data, "turnover").toString(), amount(data, "paid").toString(), data.getBooleanOr("partialTotals", false), results, s.journalReady ? s.mineBoard : MineBoard.EMPTY,
                totalsSnapshot(data, byGame), CasesStatistics.snapshot(CasesStatistics.load(byGame, history)), betReady, publicSlots(data),
                LotteryState.snapshot(LotteryState.data(data)), plinko));
    }

    private static CompoundTag publicSlots(CompoundTag data) {
        var state = SlotsState.snapshot(data);
        state.remove("rngKey");
        return state;
    }

    private static java.util.random.RandomGenerator slotsOutcome(byte[] key, int spin) {
        final javax.crypto.Mac mac;
        try {
            mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(key, "HmacSHA256"));
        } catch (java.security.GeneralSecurityException impossible) {
            throw new IllegalStateException(impossible);
        }
        return new java.util.random.RandomGenerator() {
            private long counter;
            @Override public long nextLong() {
                byte[] input = java.nio.ByteBuffer.allocate(12).putInt(spin).putLong(counter++).array();
                return java.nio.ByteBuffer.wrap(mac.doFinal(input)).getLong();
            }
        };
    }

    public record AchievementStats(BigInteger bestNetWin,long minGameRounds,BigInteger minGameBestNetWin,
                                   BigInteger bestWinMultiplierHundredths,BigInteger turnover) {}
    public static AchievementStats achievementStats(ServerPlayer player){
        var s = SESSIONS.computeIfAbsent(player.getUUID(), id -> new Session());
        if (!ready(player, provider(player), s))
            return new AchievementStats(BigInteger.ZERO, 0, BigInteger.ZERO, BigInteger.ZERO, BigInteger.ZERO);
        return achievementStatsFromData(data(player));
    }

    static AchievementStats achievementStatsFromData(CompoundTag data) {
        var history = com.sss.cryptoeconomy.PortNbt.list(data, "history", Tag.TAG_COMPOUND);
        initTotals(data, history);
        var games = initGameTotals(data, history);
        initAchievementBests(data, games, history);
        long minRounds = Long.MAX_VALUE, minWin = Long.MAX_VALUE, maxWin = 0;
        BigInteger multiplier = BigInteger.ZERO, confirmedWagers = BigInteger.ZERO;
        var lottery = data.getCompoundOrEmpty(LotteryState.KEY).getCompoundOrEmpty("stats");
        for (int game = CRASH; game <= PLINKO; game++) {
            var g = games.getCompoundOrEmpty(Integer.toString(game));
            long rounds = Math.max(0, g.getLongOr("rounds", 0L));
            BigInteger wager = amount(g, "turnover").max(BigInteger.ZERO);
            // Old global/per-game counters can be partial. Separate views of the same
            // rounds overlap: compare lower bounds, never add them to each other.
            if (game == LOTTERY) {
                BigInteger completed = BigInteger.ZERO, spent = BigInteger.ZERO;
                for (var type : LotteryRules.Type.values()) {
                    var t = lottery.getCompoundOrEmpty(Integer.toString(type.ordinal()));
                    completed = completed.add(amount(t, "complete").max(BigInteger.ZERO));
                    spent = spent.add(amount(t, "spent").max(BigInteger.ZERO)); // not "bought"
                }
                rounds = Math.max(rounds, completed.min(BigInteger.valueOf(Long.MAX_VALUE)).longValue());
                wager = wager.max(spent);
            } else if (game == SLOTS) {
                rounds = Math.max(rounds, data.getCompoundOrEmpty(SlotsState.STATS).getLongOr("rounds", 0L));
            } else if (game == PLINKO) {
                var stats = data.getCompoundOrEmpty(PlinkoState.KEY).getCompoundOrEmpty("stats");
                long single = Math.max(0, stats.getLongOr("single", 0L)), mass = Math.max(0, stats.getLongOr("mass", 0L));
                rounds = Math.max(rounds, Math.min(single, Long.MAX_VALUE - mass) + mass);
            } else if (game == CASES) {
                var details = g.getCompoundOrEmpty("casesDetails");
                rounds = Math.max(rounds, details.getLongOr("rounds", 0L));
                BigInteger spent = BigInteger.ZERO;
                for (var difficulty : CasesRules.Difficulty.ALL)
                    spent = spent.add(amount(details.getCompoundOrEmpty(difficulty.name()), "wagered").max(BigInteger.ZERO));
                wager = wager.max(spent);
            }
            minRounds = Math.min(minRounds, rounds);
            long best = Math.max(0, g.getLongOr("achievementBestNet", 0L));
            minWin = Math.min(minWin, best);
            maxWin = Math.max(maxWin, best);
            multiplier = multiplier.max(amount(g, "achievementBestMultiplier"));
            confirmedWagers = confirmedWagers.add(wager);
        }
        return new AchievementStats(BigInteger.valueOf(maxWin), minRounds, BigInteger.valueOf(minWin), multiplier,
                amount(data, "turnover").max(confirmedWagers));
    }

    private static void initAchievementBests(CompoundTag data, CompoundTag totals, ListTag history) {
        if (totals.getBooleanOr("achievementBestVersion2", false)) return;
        for (Tag tag : history) {
            var r = (CompoundTag)tag;
            updateAchievementBests(totals, r.getIntOr("game", 0), r.getLongOr("wager", 0L), r.getLongOr("payout", 0L));
        }
        // Ranking rows still contain the original costs of wins long after the general history rolled off.
        var rankings = data.getCompoundOrEmpty(SlotsRankings.KEY);
        for (boolean byPayout : new boolean[]{true, false})
            for (var r : SlotsRankings.read(rankings, byPayout))
                updateAchievementBests(totals, SLOTS, r.spent(), r.payout());
        var plinko = data.getCompoundOrEmpty(PlinkoState.KEY);
        for (Tag tag : PlinkoState.history(plinko)) {
            var r = (CompoundTag)tag;
            if (com.sss.cryptoeconomy.PortNbt.hasUuid(r, "id"))
                updateAchievementBests(totals, PLINKO, r.getLongOr("cost", 0L), r.getLongOr("payout", 0L));
        }
        var batch = plinko.getCompoundOrEmpty("stats");
        updateAchievementBests(totals, PLINKO, batch.getLongOr("bestCost", 0L), batch.getLongOr("bestPaid", 0L));
        var lottery = data.getCompoundOrEmpty(LotteryState.KEY);
        for (Tag tag : com.sss.cryptoeconomy.PortNbt.list(lottery, "history", Tag.TAG_COMPOUND)) {
            var r = (CompoundTag)tag;
            if (com.sss.cryptoeconomy.PortNbt.hasUuid(r, "id") && r.getBooleanOr("complete", false))
                updateAchievementBests(totals, LOTTERY, r.getLongOr("price", 0L), r.getLongOr("payout", 0L));
        }
        // Without the wager, a nominal fractional multiplier need not equal credited cents.
        // Its whole-number portion is guaranteed by floor(wager * multiplier) for every positive integer wager.
        var ticketStats = lottery.getCompoundOrEmpty("stats");
        for (var type : LotteryRules.Type.values()) {
            var t = ticketStats.getCompoundOrEmpty(Integer.toString(type.ordinal()));
            if (amount(t, "complete").signum() > 0) {
                int units = t.getIntOr("bestUnits", 0);
                if (units <= type.maximum * LotteryRules.UNITS)
                    mergeWholeMultiplier(totals, LOTTERY, units / LotteryRules.UNITS);
            }
        }
        var cases = totals.getCompoundOrEmpty(Integer.toString(CASES)).getCompoundOrEmpty("casesDetails");
        if (cases.getLongOr("rounds", 0L) > 0)
            mergeWholeMultiplier(totals, CASES, cases.getIntOr("best", 0) / 100);
        totals.putBoolean("achievementBestVersion1", true);
        totals.putBoolean("achievementBestVersion2", true);
    }

    private static void mergeWholeMultiplier(CompoundTag totals, int game, int whole) {
        if (whole <= 1) return;
        String key = Integer.toString(game);
        var stats = totals.getCompoundOrEmpty(key);
        stats.putString("achievementBestMultiplier", amount(stats, "achievementBestMultiplier")
                .max(BigInteger.valueOf(whole * 100L)).toString());
        totals.put(key, stats);
    }
    private static void updateAchievementBests(CompoundTag totals,int game,long wager,long payout){
        if(game<CRASH||game>PLINKO||wager<=0||payout<=wager)return;
        var key=Integer.toString(game);var stats=totals.getCompoundOrEmpty(key);
        stats.putLong("achievementBestNet",Math.max(stats.getLongOr("achievementBestNet",0L),payout-wager));
        // Gross return uses actual debited cost, not a feature-buy base wager or an individual Plinko ball.
        var multiplier=BigInteger.valueOf(payout).multiply(BigInteger.valueOf(100)).divide(BigInteger.valueOf(wager));
        stats.putString("achievementBestMultiplier",amount(stats,"achievementBestMultiplier").max(multiplier).toString());
        totals.put(key,stats);
    }

    private static CompoundTag initGameTotals(CompoundTag data, ListTag history) {
        if (com.sss.cryptoeconomy.PortNbt.contains(data,"gameTotals", Tag.TAG_COMPOUND)) return data.getCompoundOrEmpty("gameTotals");
        var totals = new CompoundTag();
        totals.putBoolean("partial", data.getLongOr("played", 0L) > history.size());
        for (Tag tag : history) {
            CompoundTag entry = (CompoundTag) tag;
            addGameTotal(totals, entry.getIntOr("game", 0), entry.getLongOr("wager", 0L), entry.getLongOr("payout", 0L));
        }
        data.put("gameTotals", totals);
        return totals;
    }

    private static void addGameTotal(CompoundTag totals, int game, long wager, long payout) {
        if (game < CRASH || game > PLINKO) return;
        String key = Integer.toString(game);
        CompoundTag stats = totals.getCompoundOrEmpty(key);
        stats.putLong("rounds", stats.getLongOr("rounds", 0L) + 1);
        if (payout > wager) stats.putLong("wins", stats.getLongOr("wins", 0L) + 1);
        if (payout < wager) stats.putLong("losses", stats.getLongOr("losses", 0L) + 1);
        stats.putString("turnover", amount(stats, "turnover").add(BigInteger.valueOf(wager)).toString());
        stats.putString("paid", amount(stats, "paid").add(BigInteger.valueOf(payout)).toString());
        totals.put(key, stats);
    }

    private static List<Totals> totalsSnapshot(CompoundTag data, CompoundTag totals) {
        List<Totals> entries = new ArrayList<>(PLINKO + 1);
        long losses = 0;
        boolean partial = totals.getBooleanOr("partial", false);
        for (int game = CRASH; game <= PLINKO; game++) {
            CompoundTag stats = totals.getCompoundOrEmpty(Integer.toString(game));
            BigInteger turnover = amount(stats, "turnover"), paid = amount(stats, "paid");
            losses += stats.getLongOr("losses", 0L);
            entries.add(new Totals(turnover.toString(), paid.toString(), paid.subtract(turnover).toString(),
                    stats.getLongOr("rounds", 0L), stats.getLongOr("wins", 0L), stats.getLongOr("losses", 0L),
                    partial || stats.getBooleanOr("partialTotals", false)));
        }
        entries.add(0, new Totals(amount(data, "turnover").toString(), amount(data, "paid").toString(),
                amount(data, "net").toString(),
                data.getLongOr("played", 0L), data.getLongOr("wins", 0L), losses, partial || data.getBooleanOr("partialTotals", false)));
        return entries;
    }

    private static void initTotals(CompoundTag data, ListTag history) {
        if (data.contains("turnover")) return;
        BigInteger wagers = BigInteger.ZERO, paid = BigInteger.ZERO;
        for (Tag tag : history) {
            CompoundTag entry = (CompoundTag) tag;
            wagers = wagers.add(BigInteger.valueOf(entry.getLongOr("wager", 0L)));
            paid = paid.add(BigInteger.valueOf(entry.getLongOr("payout", 0L)));
        }
        data.putString("turnover", wagers.toString());
        data.putString("paid", paid.toString());
        data.putBoolean("partialTotals", data.getLongOr("played", 0L) > history.size());
    }

    private static BigInteger amount(CompoundTag data, String key) {
        if (!data.contains(key)) return BigInteger.ZERO;
        String stored = data.getStringOr(key, "");
        try {
            return new BigInteger(stored);
        } catch (NumberFormatException invalid) {
            data.putString(key + "Invalid", stored);
            data.putString(key, "0");
            data.putBoolean("partialTotals", true);
            LOG.warn("Recovered malformed Gambling counter {}", key);
            return BigInteger.ZERO;
        }
    }

    private static CompoundTag data(ServerPlayer player) {
        CompoundTag persisted = getOrCreateCompound(player.getPersistentData(), Player.PERSISTED_NBT_TAG);
        return getOrCreateCompound(persisted, DATA);
    }

    private static CompoundTag getOrCreateCompound(CompoundTag parent, String key) {
        if (parent.get(key) instanceof CompoundTag existing) return existing;
        var created = new CompoundTag();
        parent.put(key, created);
        return created;
    }

    private static GamblingRoundJournal journal(ServerPlayer p) {
        return new GamblingRoundJournal(com.sss.cryptoeconomy.WorldDataPaths.directory(
                p.level().getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)), p.getUUID());
    }

    private static void installData(ServerPlayer p, CompoundTag state) {
        getOrCreateCompound(p.getPersistentData(), Player.PERSISTED_NBT_TAG).put(DATA, state.copy());
    }

    /** Restore before any new wager, even if player NBT is an older autosave. */
    private static boolean ready(ServerPlayer p, WalletAccount wallet, Session s) {
        if (s.journalReady && s.actor == p) return true;
        try {
            var j = journal(p);
            var entry = j.read(data(p).contains(GamblingRoundJournal.MARKER));
            if (entry == null) {
                var initial = data(p).copy();
                initial.putBoolean(GamblingRoundJournal.MARKER, true);
                j.write(GamblingRoundJournal.Entry.committed(initial));
                entry = GamblingRoundJournal.Entry.committed(initial);
            }
            GamblingRoundJournal.validateMirror(data(p), entry);
            var restored = j.resolve(entry, wallet, false);
            installData(p, restored.state());
            s.actor = p;
            s.journalReady = restored.outcome() != GamblingRoundJournal.Outcome.RETRY;
            if (s.journalReady) {
                // A failed/uncertain new debit may still have the in-memory
                // session while we reconcile. Keep it only for the exact paid ID.
                var pending = data(p).getCompoundOrEmpty("pending");
                UUID id = com.sss.cryptoeconomy.PortNbt.hasUuid(pending, "id") ? com.sss.cryptoeconomy.PortNbt.uuid(pending, "id") : null;
                if (s.running != null && !s.running.id().equals(id)) s.running = null;
                anchorCrash(s);
                if (s.mineRound != null && !s.mineRound.id().equals(id)) {
                    s.mineRound = null;
                    s.mineBoard = MineBoard.EMPTY;
                }
                if (entry.op() != null && restored.outcome() == GamblingRoundJournal.Outcome.COMMITTED) {
                    var previousPlinko = PlinkoState.playing(entry.before());
                    var currentPlinko = PlinkoState.playing(restored.state());
                    boolean finalTerminal = "terminal".equals(entry.op().phase()) && (previousPlinko == null || currentPlinko == null);
                    boolean slotsStart = "stake".equals(entry.op().phase()) && restored.state().getCompoundOrEmpty(SlotsState.STATE).getBooleanOr("active", false);
                    if (finalTerminal || slotsStart) s.nextGame = Util.getMillis() + GamblingConfig.COOLDOWN.get();
                }
                if (s.retryTerminal != null) {
                    var terminal = s.retryTerminal;
                    if (terminal.id().equals(id)) {
                        if (!settlePending(p, wallet, s, id, terminal)) return false;
                    } else s.retryTerminal = null;
                }
                if (s.journalWarned) LOG.info("Gambling journal recovered player={}", p.getUUID());
                s.journalWarned = false;
                notifyAchievements(p);
            }
            return s.journalReady;
        } catch (java.io.IOException | RuntimeException error) {
            journalFailure(p, s, error);
            return false;
        }
    }

    private static void journalFailure(ServerPlayer p, Session s, Exception error) {
        s.journalReady = false;
        if (!s.journalWarned) {
            LOG.error("Gambling paused: cannot verify round checkpoint for {}", p.getUUID(), error);
            s.journalWarned = true;
        }
    }

    /** Commit the complete after-state, including stats, before publishing any result. */
    private static boolean commit(ServerPlayer p, WalletAccount wallet, CompoundTag after, GamblingRoundJournal.Op op) {
        Session s = SESSIONS.get(p.getUUID());
        if (s == null || !s.journalReady) return false;
        var before = data(p);
        after.putBoolean(GamblingRoundJournal.MARKER, true);
        if (op == null && before.equals(after)) return true;
        try {
            var applied = journal(p).apply(before.copy(), after, op, wallet);
            installData(p, applied.state());
            if (applied.outcome() == GamblingRoundJournal.Outcome.RETRY) {
                s.journalReady = false;
                return false;
            }
            if (applied.outcome() == GamblingRoundJournal.Outcome.ABORTED) return false;
            if (after.getLongOr("played", 0L) != before.getLongOr("played", 0L)) {
                if (op != null) LOG.info("Gambling settlement committed player={} round={} debit={} credit={}",
                        p.getUUID(), op.id(), op.debit(), op.credit());
                notifyAchievements(p);
            }
            return true;
        } catch (java.io.IOException | RuntimeException error) {
            journalFailure(p, s, error);
            return false;
        }
    }

    private static void notifyAchievements(ServerPlayer p) {
        try { com.sss.cryptoeconomy.AchievementProgress.gamblingSettled(p); }
        catch (RuntimeException error) { LOG.debug("Achievement update failed", error); }
    }

    /** A pure preview adapter: never changes money. It captures the single operation
     * needed by the existing Lottery/Pending state machine while generating the
     * exact post-state on a copy, including all statistics. */
    private static final class PlannedWallet implements LotteryWalletRecovery.Ledger, GamblingPending.Receipts {
        final WalletAccount actual;
        final long priorStake;
        GamblingRoundJournal.Op op;
        PlannedWallet(WalletAccount actual, long priorStake) { this.actual = actual; this.priorStake = priorStake; }
        public ReceiptStatus status(UUID id, String phase) { return actual.status(id, phase); }
        public boolean change(UUID id, String phase, long debit, long credit) {
            if (op != null) throw new IllegalStateException("Multiple changes in one Gambling operation");
            op = new GamblingRoundJournal.Op(id, phase, debit, credit, "terminal".equals(phase) && debit == 0 ? priorStake : 0);
            return op.valid();
        }
        public boolean credit(UUID id, long credit) { return change(id, "terminal", 0, credit); }
    }

    private static boolean unresolvedPending(CompoundTag pending) {
        return com.sss.cryptoeconomy.PortNbt.hasUuid(pending, "id") && !pending.contains("resolved")
                && pending.getLongOr("wager", 0L) > 0;
    }

    // Only rounds placed by this server lifetime can be normally forfeited.
    // Older unsealed paid rounds are refunded only after a real process crash.
    private static CompoundTag closePending(CompoundTag state) { return closePending(state, RUN); }

    static CompoundTag closePending(CompoundTag state, UUID run) {
        var pending = state.getCompoundOrEmpty("pending");
        int game = pending.getIntOr("game", 0);
        if (unresolvedPending(pending) && com.sss.cryptoeconomy.PortNbt.hasUuid(pending, "run")
                && run.equals(com.sss.cryptoeconomy.PortNbt.uuid(pending, "run")) && (game == CRASH || game == MINES)) {
            UUID id = com.sss.cryptoeconomy.PortNbt.uuid(pending, "id");
            long wager = pending.getLongOr("wager", 0L);
            GamblingPending.remember(pending, new Result(id, game, wager, 0, game == MINES ? 0 : -1,
                    game == MINES ? wager : Result.UNKNOWN_MINES_PAYOUT));
        }
        return state;
    }

    private static boolean recoverPending(ServerPlayer p, WalletAccount wallet, Session s) {
        var after = data(p).copy();
        var pending = after.getCompoundOrEmpty("pending");
        if (!com.sss.cryptoeconomy.PortNbt.hasUuid(pending, "id")) return true;
        UUID id = com.sss.cryptoeconomy.PortNbt.uuid(pending, "id");
        var stake = wallet.status(id, "stake");
        if (stake == ReceiptStatus.UNAVAILABLE) return false;
        if (stake == ReceiptStatus.ABSENT && com.sss.cryptoeconomy.PortNbt.hasUuid(pending, "run")) return false;
        if (stake == ReceiptStatus.APPLIED && unresolvedPending(pending)
                && com.sss.cryptoeconomy.PortNbt.hasUuid(pending, "run")) {
            // A terminal receipt with no corresponding outcome is an inconsistent
            // rollback/corruption, not grounds for assuming a refund or a loss.
            if (wallet.status(id, "terminal") != ReceiptStatus.ABSENT) return false;
            closePending(after);
        }
        var plan = new PlannedWallet(wallet, pending.getLongOr("wager", 0L));
        if (!GamblingPending.recover(after, plan, result -> recordSettledRound(after, result.id(), result))) return false;
        return commit(p, wallet, after, plan.op);
    }

    private static void closeRound(ServerPlayer p, WalletAccount wallet, Session s) {
        // Fix actual displayed terminal values first, while the wallet is live.
        if (ready(p, wallet, s)) {
            if (s.running != null) settle(p, wallet, s, 0, -1);
            if (s.mineRound != null) settleMines(p, wallet, s, 0, -1);
        }
        // If a debit/terminal is still in-flight, persist a normal-close
        // decision even before its receipt is available (no crash refund).
        try {
            journal(p).markClosed(data(p).contains(GamblingRoundJournal.MARKER), state -> {
                var pending = state.getCompoundOrEmpty("pending");
                if (s.retryTerminal != null && unresolvedPending(pending)
                        && s.retryTerminal.id().equals(com.sss.cryptoeconomy.PortNbt.uuid(pending, "id")))
                    GamblingPending.remember(pending, s.retryTerminal);
                return closePending(state);
            });
        } catch (java.io.IOException | RuntimeException error) {
            journalFailure(p, s, error);
        }
        s.running = null;
        s.mineRound = null;
        s.journalReady = false;
    }

    private record WalletAccount(ServerPlayer player) implements GamblingPending.Receipts, GamblingRoundJournal.Wallet {
        private UUID operation(UUID round, String phase) {
            return UUID.nameUUIDFromBytes(("crypto-economy:gambling:v1:" + player.getUUID() + ":" + round + ":" + phase)
                .getBytes(StandardCharsets.UTF_8));
        }
        BigInteger balance() { return GameWallet.balance(player.level().getServer(), player.getUUID()); }
        public boolean change(UUID round, String phase, long debit, long credit) {
            if (debit < 0 || credit < 0) return false;
            return GameWallet.changeRound(player.level().getServer(),player.getUUID(),round,operation(round,phase),
                    operation(round,"stake"),phase,debit,credit);
        }
        public boolean abort(UUID round){return GameWallet.abortRound(player.level().getServer(),player.getUUID(),round,operation(round,"stake"),operation(round,"terminal"));}
        public ReceiptStatus status(UUID round, String phase) { return GameWallet.receiptStatus(player.level().getServer(), player.getUUID(), operation(round, phase)); }
        public boolean credit(UUID round, long cents) { return change(round, "terminal", 0, cents); }
    }

    private static WalletAccount provider(ServerPlayer player) { return new WalletAccount(player); }

    private static boolean validMenu(ServerPlayer player, Session session, int id) {
        if (!player.isAlive() || session == null || session.menu != id) return false;
        if (id < -1) return id == session.commandMenu && player.containerMenu == player.inventoryMenu;
        return session.laptopMenu != null && player.containerMenu == session.laptopMenu
                && session.laptopMenu.containerId == id && session.laptopMenu.stillValid(player);
    }

    private static void updateAccess(ServerPlayer player, Session session) {
        boolean current = GamblingConfig.PUBLIC_GUI.get();
        Boolean previous = session.publicCommand;
        session.publicCommand = current;
        if (previous != null && previous != current) player.level().getServer().getCommands().sendCommands(player);
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Session s = SESSIONS.get(p.getUUID());
        if (s == null) return;
        if (p.tickCount % 10 == 0) updateAccess(p, s);
        if (s.active() && !validMenu(p, s, s.menu)) {
            closeRound(p, provider(p), s);
            s.awaitingBetReady = s.rateLimited = false;
            return;
        }
        if (!s.journalReady || s.actor != p) {
            if (p.tickCount % 20 != 0 || !ready(p, provider(p), s)) return;
        }
        if (p.tickCount % 20 == 0) {
            if (s.retrySavedLottery) recoverSavedLottery(p, provider(p), s, data(p));
            if (!s.active() && com.sss.cryptoeconomy.PortNbt.hasUuid(data(p).getCompoundOrEmpty("pending"), "id"))
                recoverPending(p, provider(p), s);
            if (!s.journalReady) return;
        }
        CompoundTag playerData = data(p);
        if (s.commandMenu < -1 && p.containerMenu != p.inventoryMenu) s.commandMenu = -1;
        if (s.laptopMenu != null && p.containerMenu != s.laptopMenu) s.laptopMenu = null;
        CompoundTag plinko = PlinkoState.playing(playerData);
        if (plinko != null) {
            var account = provider(p);
            if (account != null && settlePlinko(p, account, s, plinko, System.currentTimeMillis())) {
                if (validMenu(p, s, s.menu)) send(p, account, s, Util.getMillis(), s.journalReady ? "plinko_result" : "wait");
            }
        }
        if (!s.journalReady || !s.active() && !s.awaitingBetReady && !s.rateLimited) return;
        var wallet = provider(p);
        long now = Util.getMillis();
        if (!validMenu(p, s, s.menu)) {
            if (s.active()) closeRound(p, wallet, s);
            s.awaitingBetReady = s.rateLimited = false;
        } else if (advance(p, wallet, s, now)) {
            s.rateLimited = false;
            send(p, wallet, s, now, s.journalReady ? "result" : "wait");
        } else if (s.rateLimited && now >= s.nextAction) {
            s.rateLimited = false;
            send(p, wallet, s, now, "wait");
        } else if (s.awaitingBetReady && s.betsOpen(now) && now >= s.nextAction
                && !com.sss.cryptoeconomy.PortNbt.hasUuid(data(p).getCompoundOrEmpty("pending"),"id")) {
            send(p, wallet, s, now, "ready");
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Session s = SESSIONS.get(p.getUUID());
        if (s == null) return;
        closeRound(p, provider(p), s);
        SESSIONS.remove(p.getUUID());
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Session s = SESSIONS.computeIfAbsent(p.getUUID(), id -> new Session());
        updateAccess(p, s);
        var wallet = provider(p);
        if (!ready(p, wallet, s)) { s.retrySavedLottery = true; return; }
        recoverSavedLottery(p, wallet, s, data(p));
        if (s.journalReady) recoverPending(p, wallet, s);
    }

    private static void recoverSavedLottery(ServerPlayer p, WalletAccount wallet, Session s, CompoundTag playerData) {
        boolean retry = s.retrySavedLottery;
        s.retrySavedLottery = false;
        if (!playerData.contains(LotteryState.KEY)) return;
        var status = recoverLottery(p, wallet, playerData.copy(), true);
        s.retrySavedLottery = status != LotteryWalletRecovery.Status.COMPLETE;
        if (!retry && status != LotteryWalletRecovery.Status.COMPLETE)
            LOG.warn("Lottery recovery deferred for player {}", p.getUUID());
    }

    /** Called BEFORE the economy worker is closed, including ordinary /stop. */
    public static void beforeEconomyStop(net.minecraft.server.MinecraftServer server) {
        for (var p : server.getPlayerList().getPlayers()) {
            var s = SESSIONS.get(p.getUUID());
            if (s != null) closeRound(p, provider(p), s);
        }
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) { SESSIONS.clear(); RUN = UUID.randomUUID(); }
}
