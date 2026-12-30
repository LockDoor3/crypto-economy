package com.sss.cryptoexchange.economy;

import net.minecraft.server.MinecraftServer;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.CompletionException;

/** Server-side adapter. All amounts passed by the minigames are integer cents of virtual USDT. */
public final class GameWallet {
    private GameWallet() {}

    public static BigInteger balance(MinecraftServer server, UUID player) {
        try { return availableAsync(server,player).join().movePointRight(2).setScale(0, RoundingMode.DOWN).toBigIntegerExact(); }
        catch (RuntimeException unavailable) { return BigInteger.ZERO; }
    }

    /** Read a pinned account for an existing order, not the current member's balance. */
    public static BigInteger balance(MinecraftServer server,UUID player,UUID fundingTeam) {
        WorldEconomy world = EconomyLifecycle.get(server);
        if (world == null) return BigInteger.ZERO;
        try {
            return world.submit(ledger -> ledger.freeUsdt(player,fundingTeam).max(BigDecimal.ZERO)
                    .movePointRight(2).setScale(0, RoundingMode.DOWN).toBigIntegerExact()).join();
        } catch (CompletionException failure) {
            return BigInteger.ZERO;
        }
    }

    public static java.util.concurrent.CompletableFuture<BigDecimal> availableAsync(MinecraftServer server,UUID player){
        try { return availableAsync(server,player,TeamWallet.activeShopTeam(server,player)); }
        catch (RuntimeException unavailable) { return java.util.concurrent.CompletableFuture.completedFuture(null); }
    }

    public static java.util.concurrent.CompletableFuture<BigDecimal> availableAsync(MinecraftServer server,UUID player,UUID team){
        WorldEconomy world=EconomyLifecycle.get(server);
        return world==null?java.util.concurrent.CompletableFuture.completedFuture(null)
                :world.submit(ledger->ledger.freeUsdt(player,team).max(BigDecimal.ZERO));
    }

    /** Registers on the server thread; initial read and subsequent changes use the same ledger worker. */
    public static void watchHud(net.minecraft.server.level.ServerPlayer player,boolean enabled,
                                java.util.function.Consumer<BigDecimal> send){
        var server=player.level().getServer();
        var world=EconomyLifecycle.get(server);
        if(world==null)return;
        var id=player.getUUID();
        if(!enabled){
            world.hudFeed.remove(id,player.connection);
            return;
        }
        if(!com.sss.cryptoeconomy.teams.TeamData.effectiveAvailable(server))return;
        world.hudFeed.start(id,player.connection,send);
        world.submit(ledger->{world.hudFeed.sample(ledger,id);return null;});
    }

    static UUID receipt(UUID player, UUID operationId) {
        return UUID.nameUUIDFromBytes(("crypto_economy:game:" + player + ":" + operationId)
                .getBytes(StandardCharsets.UTF_8));
    }

    public enum ReceiptStatus { APPLIED, ABSENT, UNAVAILABLE }

    /** Only ABSENT means that an authoritative read completed and found no receipt. */
    public static ReceiptStatus receiptStatus(MinecraftServer server, UUID player, UUID operationId) {
        WorldEconomy world = EconomyLifecycle.get(server);
        if (world == null || player == null || operationId == null) return ReceiptStatus.UNAVAILABLE;
        try {
            return world.submit(ledger -> ledger.hasGameWalletChange(receipt(player, operationId), player)).join()
                    ? ReceiptStatus.APPLIED : ReceiptStatus.ABSENT;
        } catch (CompletionException failure) {
            return ReceiptStatus.UNAVAILABLE;
        }
    }

    /** Compatibility convenience for callers that need only a confirmed positive receipt. */
    public static boolean hasApplied(MinecraftServer server, UUID player, UUID operationId) {
        return receiptStatus(server, player, operationId) == ReceiptStatus.APPLIED;
    }

    /** Returns true for a fresh change or an identical previously persisted operation. */
    public static boolean change(MinecraftServer server, UUID player, UUID operationId,
                                 BigInteger debit, BigInteger credit) {
        try { return change(server,player,operationId,debit,credit,TeamWallet.activeShopTeam(server,player)); }
        catch (RuntimeException unavailable) { return false; }
    }

    public static boolean change(MinecraftServer server, UUID player, UUID operationId,
                                 BigInteger debit, BigInteger credit, UUID team) {
        WorldEconomy world = EconomyLifecycle.get(server);
        if (world == null || player == null || operationId == null || debit == null || credit == null
                || debit.signum() < 0 || credit.signum() < 0) return false;
        UUID id = receipt(player, operationId);
        try {
            world.submit(ledger -> {
                UUID pinned=ledger.hasGameWalletChange(id,player)?ledger.receiptFunding(player,id):team;
                ledger.gameWallet(id, player, new BigDecimal(debit, 2), new BigDecimal(credit, 2),pinned);
                return null;
            }).join();
            return true;
        } catch (CompletionException failure) {
            return false;
        }
    }

    /**
     * A persistent minigame stake and its terminal receipt spend/credit one immutable account.
     * Instant debit+credit rounds are one journal mutation. Deferred payouts may never use a
     * player's newly selected wallet. Existing exact receipts always replay without recharging.
     */
    public static boolean changeRound(MinecraftServer server,UUID actor,UUID round,UUID operation,UUID stakeOperation,
                                      String phase,long debit,long credit){
        if(actor==null||round==null||operation==null||stakeOperation==null||debit<0||credit<0
                ||!("stake".equals(phase)||"terminal".equals(phase)))return false;
        WorldEconomy world=EconomyLifecycle.get(server);
        if(world==null)return false;
        // A terminal payout and exact replay of an already paid stake must remain
        // possible even while the team registry is unavailable or recovering.
        // Capture routing on the server thread, but only reject genuinely fresh
        // debits on the worker, after its authoritative receipt lookup.
        UUID active=null;
        boolean routeAvailable=false;
        if(debit>0)try{
            active=TeamWallet.activeShopTeam(server,actor);
            routeAvailable=true;
        }catch(RuntimeException unavailable){/* only old receipt recovery may proceed */}
        final UUID current=active, id=receipt(actor,operation), stake=receipt(actor,stakeOperation);
        final boolean canDebit=routeAvailable;
        try{
            return world.submit(ledger->changeRoundLedger(ledger,actor,round,id,stake,phase,debit,credit,current,canDebit)).join();
        }catch(CompletionException unavailable){return false;}
    }

    /** Serialized wallet worker; the boolean distinguishes personal routing from unavailable routing. */
    static boolean changeRoundLedger(UsdtLedger ledger,UUID actor,UUID round,UUID id,UUID stake,
                                     String phase,long debit,long credit,UUID current,boolean canDebit)throws java.io.IOException{
        final boolean prior=ledger.hasGameWalletChange(id,actor);
        UUID team;
        if(prior)team=ledger.receiptFunding(actor,id);
        else if("terminal".equals(phase)&&debit==0){
            if(!ledger.hasGameWalletChange(stake,actor))return false;
            team=ledger.receiptFunding(actor,stake);
            if(team!=null&&!team.equals(ledger.obligationFunding(actor,round)))return false;
        }else {
            if(debit<=0||!canDebit)return false;
            UUID pinned=ledger.obligationFunding(actor,round);
            if(pinned!=null&&!pinned.equals(current))return false;
            team=current;
            if("stake".equals(phase)&&team!=null&&!ledger.teamPinObligation(actor,team,round))return false;
        }
        try{ledger.gameWallet(id,actor,BigDecimal.valueOf(debit,2),BigDecimal.valueOf(credit,2),team);}
        catch(IllegalArgumentException rejected){
            if(!prior&&"stake".equals(phase)&&team!=null&&!ledger.hasGameWalletChange(id,actor)
                    &&team.equals(ledger.obligationFunding(actor,round)))
                ledger.teamReleaseObligation(actor,team,round);
            return false;
        }
        if("terminal".equals(phase)&&team!=null&&team.equals(ledger.obligationFunding(actor,round)))
            return ledger.teamReleaseObligation(actor,team,round);
        return true;
    }

    /** Release an uncharged abandoned round only after a positive absence check. */
    public static boolean abortRound(MinecraftServer server,UUID actor,UUID round,UUID stakeOperation,UUID terminalOperation){
        WorldEconomy world=EconomyLifecycle.get(server);
        if(world==null||actor==null||round==null)return false;
        try{return world.submit(ledger->{
            if(ledger.hasGameWalletChange(receipt(actor,stakeOperation),actor)||ledger.hasGameWalletChange(receipt(actor,terminalOperation),actor))return false;
            UUID team=ledger.obligationFunding(actor,round);
            return team==null||ledger.teamReleaseObligation(actor,team,round);
        }).join();}catch(CompletionException unavailable){return false;}
    }

}
