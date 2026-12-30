package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Map;
import java.util.UUID;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletionException;
import net.minecraft.server.MinecraftServer;

/** Typed virtual-USDT receipts, using the same operation IDs as older construction orders. */
public final class RealtyWallet {
    private RealtyWallet() {}

    public static final long ORDER_FEE_CENTS = 10_000L;
    static final BigDecimal ORDER_FEE = BigDecimal.valueOf(ORDER_FEE_CENTS, 2);
    public enum FeeState { ABSENT, HELD, CAPTURED, RELEASED, UNAVAILABLE }
    public enum UpgradePayment { APPLIED, ABSENT, INSUFFICIENT, UNAVAILABLE }

    /** Holds are deducted from spendable funds, but not from the wallet balance or transaction history. */
    public static boolean fundOrder(MinecraftServer server, UUID owner, UUID order, UUID baseReceipt, BigInteger baseCents) {
        return fundOrder(server,owner,order,baseReceipt,baseCents,null);
    }

    public static boolean fundOrder(MinecraftServer server, UUID owner, UUID order, UUID baseReceipt, BigInteger baseCents,UUID team) {
        WorldEconomy world = EconomyLifecycle.get(server);
        if (world == null || owner == null || order == null || baseReceipt == null || baseCents == null || baseCents.signum() <= 0)
            return false;
        try {
            world.submit(ledger -> {
                ledger.fundRealtyOrder(historyId(owner, baseReceipt), owner, order, new BigDecimal(baseCents, 2),team);
                return null;
            }).join();
            return true;
        } catch (CompletionException failure) {
            return false;
        }
    }

    /** Capture before admitting a new order; recovery never re-resolves membership. */
    public static UUID activeTeam(MinecraftServer server,UUID actor){return TeamWallet.activeShopTeam(server,actor);}
    public static boolean mayDebit(MinecraftServer server,UUID actor,UUID team){
        if(team==null)return true; // Personal order never spends a new team's money.
        try{return team.equals(activeTeam(server,actor));}catch(RuntimeException unavailable){return false;}
    }
    public static boolean pinOrder(MinecraftServer server,UUID owner,UUID order,UUID team){
        if(team==null)return true;
        WorldEconomy world=EconomyLifecycle.get(server);
        if(world==null||!mayDebit(server,owner,team))return false;
        try{return world.submit(ledger->ledger.teamPinObligation(owner,team,order)).join();}
        catch(CompletionException unavailable){return false;}
    }
    /** Cross-check a restored plan against the authoritative debit receipt before accepting its funding account. */
    public static boolean verifiedOrderFunding(MinecraftServer server,UUID owner,UUID baseReceipt,UUID team){
        WorldEconomy world=EconomyLifecycle.get(server);
        if(world==null)return false;
        UUID id=historyId(owner,baseReceipt);
        try{return world.submit(ledger->ledger.hasGameWalletChange(id,owner)
                &&java.util.Objects.equals(ledger.receiptFunding(owner,id),team)).join();}
        catch(CompletionException unavailable){return false;}
    }
    public static boolean releaseOrder(MinecraftServer server,UUID owner,UUID order,UUID team){
        if(team==null)return true;
        WorldEconomy world=EconomyLifecycle.get(server);
        if(world==null)return false;
        try{return world.submit(ledger->{
            UUID pinned=ledger.obligationFunding(owner,order);
            return pinned==null||pinned.equals(team)&&ledger.teamReleaseObligation(owner,team,order);
        }).join();}
        catch(CompletionException unavailable){return false;}
    }

    /** ABSENT is a positive storage answer; an unreadable journal must never be treated as absence. */
    public static FeeState orderFeeState(MinecraftServer server, UUID owner, UUID order) {
        WorldEconomy world = EconomyLifecycle.get(server);
        if (world == null || owner == null || order == null) return FeeState.UNAVAILABLE;
        try {
            return world.submit(ledger -> ledger.realtyOrderFeeState(owner, order)).join();
        } catch (CompletionException failure) {
            return FeeState.UNAVAILABLE;
        }
    }

    public static boolean captureOrderFee(MinecraftServer server, UUID owner, UUID order) {
        return settleOrderFee(server, owner, order, true);
    }

    public static boolean releaseOrderFee(MinecraftServer server, UUID owner, UUID order) {
        return settleOrderFee(server, owner, order, false);
    }

    private static boolean settleOrderFee(MinecraftServer server, UUID owner, UUID order, boolean capture) {
        WorldEconomy world = EconomyLifecycle.get(server);
        if (world == null || owner == null || order == null) return false;
        try {
            world.submit(ledger -> {
                ledger.settleRealtyOrderFee(owner, order, capture);
                return null;
            }).join();
            return true;
        } catch (CompletionException failure) {
            return false;
        }
    }

    public static UUID orderFeeHistoryId(UUID owner, UUID order) {
        return orderFeeReceipt(owner, order, true);
    }

    static UUID orderFeeReceipt(UUID owner, UUID order, boolean capture) {
        return UUID.nameUUIDFromBytes(("crypto_economy:realty_order_fee:" + owner + ":" + order + ":" +
                (capture ? "capture" : "release")).getBytes(StandardCharsets.UTF_8));
    }

    /** Display metadata only: the journal still owns the transaction and its amount. */
    public record HistoryBuilding(UUID owner, boolean purchase, long cents, String name, String reason,
                                  String previousSpeed, String nextSpeed) {
        public HistoryBuilding(UUID owner, boolean purchase, long cents, String name) {
            this(owner, purchase, cents, name, null, null, null);
        }
    }

    /** Exact same owner-scoped key used by debit/refund; no journal read or write here. */
    public static UUID historyId(UUID owner, UUID operationId) {
        return GameWallet.receipt(owner, operationId);
    }

    static String historyBuildingName(UUID viewer, UsdtLedger.Entry entry, Map<UUID, HistoryBuilding> labels) {
        var info = historyBuilding(viewer, entry, labels);
        return info == null ? null : info.name();
    }

    static HistoryBuilding historyBuilding(UUID viewer, UsdtLedger.Entry entry, Map<UUID, HistoryBuilding> labels) {
        if (labels.isEmpty() || !viewer.equals(entry.player())) return null;
        final boolean purchase;
        if (entry.operation() == UsdtLedger.Operation.REALTY_PURCHASE) purchase = true;
        else if (entry.operation() == UsdtLedger.Operation.REALTY_REFUND) purchase = false;
        else return null;
        // The ledger validates historical classifications against the original receipt before exposing them.
        UUID id = entry.id();
        if (entry.details() != null) {
            try { id = UUID.fromString(entry.details()); }
            catch (IllegalArgumentException notAReceipt) { return null; }
        }
        HistoryBuilding label = labels.get(id);
        if (label == null || !viewer.equals(label.owner()) || purchase != label.purchase() || label.cents() <= 0
                || entry.amount().compareTo(BigDecimal.valueOf(label.cents(), 2)) != 0) return null;
        return label;
    }

    public static UpgradePayment applyUpgradeDebit(MinecraftServer server,UUID owner,UUID receipt,long cents) {
        return speedPayment(server,owner,receipt,cents,true);
    }

    /** Recovery inspects the exact paid receipt. An absent intent is never charged in the background. */
    public static UpgradePayment inspectUpgradeDebit(MinecraftServer server,UUID owner,UUID receipt,long cents) {
        return speedPayment(server,owner,receipt,cents,false);
    }

    private static UpgradePayment speedPayment(MinecraftServer server,UUID owner,UUID receipt,long cents,boolean apply) {
        return adjustSpeed(server,owner,receipt,cents,apply);
    }

    /** Exact signed receipt; recovery checks, but never silently performs, a missing adjustment. */
    public static UpgradePayment adjustSpeed(MinecraftServer server,UUID owner,UUID receipt,long cents,boolean apply) {
        return adjustSpeed(server,owner,receipt,cents,apply,null);
    }

    public static UpgradePayment adjustSpeed(MinecraftServer server,UUID owner,UUID receipt,long cents,boolean apply,UUID team) {
        if(server==null||owner==null||receipt==null||cents==0||cents==Long.MIN_VALUE)return UpgradePayment.UNAVAILABLE;
        WorldEconomy world = EconomyLifecycle.get(server);
        if (world == null) return UpgradePayment.UNAVAILABLE;
        try {
            return world.submit(ledger -> ledger.realtySpeedPayment(historyId(owner,receipt),owner,
                    BigDecimal.valueOf(Math.abs(cents),2),cents>0,apply,team)).join();
        } catch (CompletionException failure) {
            return UpgradePayment.UNAVAILABLE;
        }
    }

    public static boolean debit(MinecraftServer server, UUID player, UUID receipt, BigInteger cents) {
        return debit(server,player,receipt,cents,null);
    }

    public static boolean debit(MinecraftServer server, UUID player, UUID receipt, BigInteger cents,UUID team) {
        return change(server, player, receipt, cents, true,team);
    }

    public static boolean refund(MinecraftServer server, UUID player, UUID receipt, BigInteger cents) {
        return refund(server,player,receipt,cents,null);
    }

    public static boolean refund(MinecraftServer server, UUID player, UUID receipt, BigInteger cents,UUID team) {
        return change(server, player, receipt, cents, false,team);
    }

    private static boolean change(MinecraftServer server, UUID player, UUID receipt, BigInteger cents, boolean purchase,UUID team) {
        WorldEconomy world = EconomyLifecycle.get(server);
        if (world == null || player == null || receipt == null || cents == null || cents.signum() <= 0) return false;
        UUID id = historyId(player, receipt);
        try {
            world.submit(ledger -> {
                ledger.realtyWallet(id, player, purchase, new BigDecimal(cents, 2),team);
                return null;
            }).join();
            return true;
        } catch (CompletionException failure) {
            return false;
        }
    }
}
