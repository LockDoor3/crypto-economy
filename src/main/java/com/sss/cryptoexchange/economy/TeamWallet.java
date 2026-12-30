package com.sss.cryptoexchange.economy;

import com.sss.cryptoeconomy.teams.TeamData;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.MinecraftServer;

/** All authority comes from the actual actor on the game thread. Treasury balances are
 * separate from personal accounts; the ledger serializes and persists both sides of transfers. */
public final class TeamWallet {
    public enum Result { APPLIED, REJECTED, UNAVAILABLE, CONFLICT }
    public record Snapshot(BigInteger personalCents,BigInteger treasuryCents) {}
    public record SalePin(UUID actor,UUID receipt,UUID team,BigInteger cents,java.time.Instant created) {}
    private TeamWallet(){}

    private static BigInteger cents(BigDecimal amount){return amount.movePointRight(2).toBigInteger();}
    private static boolean valid(MinecraftServer server,UUID actor){
        return server!=null&&actor!=null&&server.isSameThread();
    }
    private static boolean validAmount(BigInteger cents){
        return cents!=null&&cents.signum()>0&&cents.compareTo(ExchangeRates.MAX_USDT.movePointRight(2).toBigIntegerExact())<=0;
    }
    /** Private integrated worlds operate personally even if a disabled old LAN file exists. */
    public static boolean routingAvailable(MinecraftServer server){
        return server!=null&&server.isSameThread()&&TeamData.effectiveAvailable(server);
    }
    /** Capture new operations only; replay never uses current membership. */
    public static UUID activeShopTeam(MinecraftServer server,UUID actor){
        if(!valid(server,actor)||!routingAvailable(server))throw new IllegalStateException("Team data unavailable");
        if(!TeamData.multiplayer(server))return null;
        var team=TeamData.effectiveTeam(server,actor);
        return team!=null&&team.sharedBalance()?team.id():null;
    }
    public static Snapshot snapshot(MinecraftServer server,UUID actor){return snapshotAsync(server,actor).join();}
    public static CompletableFuture<Snapshot> snapshotAsync(MinecraftServer server,UUID actor){
        if(!valid(server,actor)||!TeamData.multiplayer(server)||!TeamData.available(server))return CompletableFuture.completedFuture(null);
        var team=TeamData.effectiveTeam(server,actor);
        var world=EconomyLifecycle.get(server);
        if(team==null||world==null)return CompletableFuture.completedFuture(null);
        return world.submit(ledger->new Snapshot(cents(ledger.freeUsdt(actor)),cents(ledger.freeUsdt(actor,team.id()))))
                .exceptionally(error->null);
    }
    public static Result transfer(MinecraftServer server,UUID actor,UUID requestId,BigInteger cents,boolean withdraw){
        if(!valid(server,actor)||!TeamData.multiplayer(server)||requestId==null||!validAmount(cents))return Result.REJECTED;
        if(!TeamData.available(server))return Result.UNAVAILABLE;
        var team=TeamData.team(server,actor);
        if(team==null||(!team.sharedBalance()&&(!withdraw||!actor.equals(team.owner()))))return Result.REJECTED;
        var world=EconomyLifecycle.get(server);
        if(world==null)return Result.UNAVAILABLE;
        UUID receipt=UUID.nameUUIDFromBytes(("crypto_economy:team-transfer:"+actor+":"+requestId).getBytes(StandardCharsets.UTF_8));
        return world.submit(ledger->{
            try{ledger.teamTransfer(receipt,actor,team.id(),withdraw,new BigDecimal(cents,2));return Result.APPLIED;}
            catch(IllegalArgumentException rejected){return Result.REJECTED;}
        }).exceptionally(error->Result.UNAVAILABLE).join();
    }
    /** TeamData owns the durable membership transition. Never consult its published
     * routing here: on restart the registry remains unpublished until merge commits. */
    public static Result mergePreflight(MinecraftServer server,UUID team,java.util.List<UUID> members){
        if(!valid(server,team)||members==null)return Result.REJECTED;
        var world=EconomyLifecycle.get(server);
        if(world==null)return Result.UNAVAILABLE;
        var captured=java.util.List.copyOf(members);
        return world.submit(ledger->{
            try{return ledger.teamMergePreflight(team,captured)?Result.APPLIED:Result.REJECTED;}
            catch(IllegalArgumentException rejected){return Result.REJECTED;}
        }).exceptionally(error->Result.UNAVAILABLE).join();
    }
    public static Result merge(MinecraftServer server,UUID transition,UUID team,java.util.List<UUID> members){
        if(!valid(server,team)||transition==null||members==null)return Result.REJECTED;
        var world=EconomyLifecycle.get(server);
        if(world==null)return Result.UNAVAILABLE;
        var captured=java.util.List.copyOf(members);
        return world.submit(ledger->{
            try{return ledger.teamMerge(transition,team,captured);}
            catch(IllegalArgumentException rejected){return Result.REJECTED;}
        }).exceptionally(error->Result.UNAVAILABLE).join();
    }
    public static Result disbandPreflight(MinecraftServer server,UUID team,UUID founder){
        if(!valid(server,founder)||team==null)return Result.REJECTED;
        var world=EconomyLifecycle.get(server);if(world==null)return Result.UNAVAILABLE;
        return world.submit(ledger->ledger.teamDisbandPreflight(team,founder)?Result.APPLIED:Result.REJECTED).exceptionally(error->Result.UNAVAILABLE).join();
    }
    public static Result disband(MinecraftServer server,UUID transition,UUID team,UUID founder){
        if(!valid(server,founder)||team==null||transition==null)return Result.REJECTED;
        var world=EconomyLifecycle.get(server);if(world==null)return Result.UNAVAILABLE;
        return world.submit(ledger->ledger.teamDisband(transition,team,founder)).exceptionally(error->Result.UNAVAILABLE).join();
    }
    /** Called before a server-thread team removal. There is no destructive rollback path. */
    public static boolean canDisband(MinecraftServer server,UUID team){
        var world=EconomyLifecycle.get(server);
        return valid(server,team)&&world!=null&&world.submit(ledger->ledger.teamCanDisband(team))
                .exceptionally(error->false).join();
    }
    /** Must be called BEFORE changing seller inventory. A zero-capacity treasury refuses the sale. */
    public static Result pinShopSale(MinecraftServer server,UUID actor,UUID team,UUID receipt,BigInteger cents){
        if(!valid(server,actor)||team==null||receipt==null||!validAmount(cents))return Result.REJECTED;
        if(!routingAvailable(server))return Result.UNAVAILABLE;
        if(!team.equals(activeShopTeam(server,actor)))return Result.REJECTED;
        var world=EconomyLifecycle.get(server);
        if(world==null)return Result.UNAVAILABLE;
        return world.submit(ledger->{
            try{ledger.teamPinSale(actor,team,receipt,new BigDecimal(cents,2));return Result.APPLIED;}
            catch(IllegalArgumentException rejected){return Result.REJECTED;}
        }).exceptionally(error->Result.UNAVAILABLE).join();
    }
    /** A deterministic machine sequence must never accept an old pin as fresh custody. */
    public static Result pinMarketSale(MinecraftServer server,UUID actor,UUID team,UUID receipt,BigInteger cents){
        if(!valid(server,actor)||team==null||receipt==null||!validAmount(cents))return Result.REJECTED;
        if(!routingAvailable(server))return Result.UNAVAILABLE;
        if(!team.equals(activeShopTeam(server,actor)))return Result.REJECTED;
        var world=EconomyLifecycle.get(server);
        if(world==null)return Result.UNAVAILABLE;
        return world.submit(ledger->{
            try{return ledger.freshTeamSalePin(actor,team,receipt,new BigDecimal(cents,2))?Result.APPLIED:Result.CONFLICT;}
            catch(IllegalArgumentException rejected){return Result.REJECTED;}
        }).exceptionally(error->Result.UNAVAILABLE).join();
    }
    /** Internal recovery adapter: caller must already have positively proven inventory untouched. */
    public static boolean releaseProvenUntouchedSale(MinecraftServer server,UUID actor,UUID receipt,BigInteger cents){
        if(!valid(server,actor)||receipt==null||!validAmount(cents))return false;
        var world=EconomyLifecycle.get(server);
        return world!=null&&world.submit(ledger->ledger.releaseProvenUntouchedSale(actor,receipt,new BigDecimal(cents,2)))
                .exceptionally(error->false).join();
    }
    /** EXPLICIT exact release only after a positively proven untouched pre-removal operation. */
    public static boolean releaseShopSale(MinecraftServer server,UUID actor,UUID team,UUID receipt,BigInteger cents){
        if(!valid(server,actor)||team==null||receipt==null||!validAmount(cents))return false;
        var world=EconomyLifecycle.get(server);
        return world!=null&&world.submit(ledger->ledger.teamReleaseSalePin(actor,team,receipt,new BigDecimal(cents,2)))
                .exceptionally(error->false).join();
    }
    public static CompletableFuture<java.util.List<SalePin>> pendingSalePins(MinecraftServer server,UUID team){
        if(!valid(server,team))return CompletableFuture.completedFuture(java.util.List.of());
        var world=EconomyLifecycle.get(server);
        return world==null?CompletableFuture.failedFuture(new IllegalStateException("Economy unavailable")):
                world.submit(ledger->ledger.pendingSalePins(team));
    }
    /** Direct laptop Shop budget. */
    public static CompletableFuture<BigDecimal> shopBalanceAsync(MinecraftServer server,UUID actor){
        if(!valid(server,actor)||!routingAvailable(server))return CompletableFuture.completedFuture(null);
        UUID team=activeShopTeam(server,actor);
        var world=EconomyLifecycle.get(server);
        if(world==null)return CompletableFuture.completedFuture(null);
        return world.submit(ledger->ledger.freeUsdt(actor,team).max(BigDecimal.ZERO))
                .exceptionally(error->null);
    }
    public static BigInteger shopBalance(MinecraftServer server,UUID actor){
        BigDecimal value=shopBalanceAsync(server,actor).join();
        return value==null?BigInteger.ZERO:cents(value);
    }
}
