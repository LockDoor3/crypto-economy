package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.file.Files;
import java.util.UUID;

/** Independently restarts real durable team ledger entries, not a mock membership alias. */
public final class TeamWalletLedgerTest {
    private static BigDecimal v(String value){return new BigDecimal(value);}
    private static void eq(String expected,BigDecimal actual){if(v(expected).compareTo(actual)!=0)throw new AssertionError(expected+" != "+actual);}
    private static void ok(boolean value){if(!value)throw new AssertionError("Expected true");}
    @FunctionalInterface interface Action{void run()throws Exception;}
    private static void denied(Action action)throws Exception{try{action.run();throw new AssertionError("Unexpected permission");}catch(IllegalArgumentException expected){}}
    private static void nearCapEmc()throws Exception{
        var a=UUID.randomUUID();var b=UUID.randomUUID();var random=UUID.randomUUID();
        UUID team=new UUID((random.getMostSignificantBits()&~0xf000L)|0x8000L,random.getLeastSignificantBits());
        var path=Files.createTempDirectory("team-emc-cap-").resolve("ledger");
        var cap=ExchangeRates.MAX_USDT;
        UUID buy=UUID.randomUUID();
        try(var ledger=new UsdtLedger(path)){
            ledger.apply(UUID.randomUUID(),UsdtLedger.Operation.GIVE,a,null,cap.subtract(v("10")));
            ledger.teamTransfer(UUID.randomUUID(),a,team,false,cap.subtract(v("10")));
            var preparation=ledger.prepareExchange(buy,a,true,v("10"),null,team);
            ledger.gameWallet(UUID.randomUUID(),b,v("0"),v("50"),team);
            eq(cap.subtract(v("10")).toPlainString(),ledger.fundedBalance(a,team).available());
            eq("50",ledger.fundedBalance(a,team).pending());
            ledger.finishExchange(preparation,true);
            ledger.finishExchange(preparation,true);
            eq(cap.toPlainString(),ledger.fundedBalance(a,team).available());
            eq("50",ledger.fundedBalance(a,team).pending());
        }
        try(var ledger=new UsdtLedger(path)){
            eq(cap.toPlainString(),ledger.fundedBalance(a,team).available());
            eq("50",ledger.fundedBalance(a,team).pending());
            ok(buy.equals(ledger.committedMarker(a)));
            // Reduce outstanding payout plus balance to create a fresh ten-USDT capacity.
            ledger.teamTransfer(UUID.randomUUID(),b,team,true,v("60"));
            var aborted=ledger.prepareExchange(UUID.randomUUID(),a,true,v("10"),null,team);
            ledger.gameWallet(UUID.randomUUID(),b,v("0"),v("30"),team);
            eq(cap.subtract(v("10")).toPlainString(),ledger.fundedBalance(a,team).available());
            eq("30",ledger.fundedBalance(a,team).pending());
            ledger.finishExchange(aborted,false);
            eq(cap.toPlainString(),ledger.fundedBalance(a,team).available());
            eq("20",ledger.fundedBalance(a,team).pending());
            var sale=ledger.prepareExchange(UUID.randomUUID(),a,false,v("10"),null,team);
            eq(cap.subtract(v("10")).toPlainString(),ledger.freeUsdt(b,team));
            ledger.finishExchange(sale,false);
            eq(cap.toPlainString(),ledger.freeUsdt(b,team));
        }
        try(var ledger=new UsdtLedger(path)){
            eq(cap.toPlainString(),ledger.fundedBalance(a,team).available());
            eq("20",ledger.fundedBalance(a,team).pending());
            eq("60",ledger.balance(b).available());
            eq("0",ledger.balance(a).available());
        }
    }

    private static void untouchedSaleRelease()throws Exception{
        UUID actor=UUID.randomUUID(),random=UUID.randomUUID(),receipt=UUID.randomUUID(),other=UUID.randomUUID();
        UUID team=new UUID((random.getMostSignificantBits()&~0xf000L)|0x8000L,random.getLeastSignificantBits());
        var path=Files.createTempDirectory("team-sale-release-").resolve("ledger");
        try(var ledger=new UsdtLedger(path)){
            ok(ledger.freshTeamSalePin(actor,team,receipt,v("10")));
            ok(!ledger.freshTeamSalePin(actor,team,receipt,v("10")));
            ok(!ledger.teamCanDisband(team));
            ok(ledger.pendingSalePins(team).size()==1);
            // An incorrectly routed or direct personal receipt cannot consume the team pin.
            denied(()->ledger.shopSale(receipt,actor,v("10")));
            ok(ShopWallet.settleReserved(ledger,actor,receipt,BigInteger.valueOf(1000),null)==ShopWallet.ReservedCredit.HOLD);
            eq("0",ledger.balance(actor).available());
            ok(!ledger.teamReleaseSalePin(other,team,receipt,v("10")));
            ok(!ledger.teamReleaseSalePin(actor,team,receipt,v("11")));
            eq("0",ledger.teamUsdt(team));
            ok(!ledger.teamCanDisband(team));
        }
        try(var ledger=new UsdtLedger(path)){
            ok(ledger.releaseProvenUntouchedSale(actor,receipt,v("10")));
            ok(ledger.releaseProvenUntouchedSale(actor,receipt,v("10")));
            ok(ledger.teamCanDisband(team));
            ok(team.equals(ledger.teamSaleAccount(receipt)));
            denied(()->ledger.shopSale(receipt,actor,v("10")));
            ok(ShopWallet.settleReserved(ledger,actor,receipt,BigInteger.valueOf(1000),null)==ShopWallet.ReservedCredit.HOLD);
            ok(ShopWallet.settleReserved(ledger,actor,receipt,BigInteger.valueOf(1000),team)==ShopWallet.ReservedCredit.HOLD);
            eq("0",ledger.balance(actor).available());
            denied(()->ledger.teamPinSale(actor,team,receipt,v("10")));
            denied(()->ledger.teamShopSale(actor,team,receipt,v("10")));
            eq("0",ledger.teamUsdt(team));
        }
        try(var ledger=new UsdtLedger(path)){
            ok(!ledger.freshTeamSalePin(actor,team,receipt,v("10")));
            ok(ledger.releaseProvenUntouchedSale(actor,receipt,v("10"))); // crash after release before checkpoint abort
            ok(ledger.teamCanDisband(team));
            ok(ledger.pendingSalePins(team).isEmpty());
            ok(team.equals(ledger.teamSaleAccount(receipt)));
            denied(()->ledger.shopSale(receipt,actor,v("10")));
            ok(ShopWallet.settleReserved(ledger,actor,receipt,BigInteger.valueOf(1000),null)==ShopWallet.ReservedCredit.HOLD);
            eq("0",ledger.balance(actor).available());
            ok(ledger.shopReceiptState(actor,receipt,ShopWallet.ReceiptKind.SALE,v("10"))==ShopWallet.ReceiptState.ABSENT);
        }
    }

    private static void automaticDisband()throws Exception{
        UUID owner=UUID.randomUUID(),random=UUID.randomUUID(),transition=UUID.randomUUID(),obligation=UUID.randomUUID();
        UUID team=new UUID((random.getMostSignificantBits()&~0xf000L)|0x8000L,random.getLeastSignificantBits());
        var path=Files.createTempDirectory("team-disband-").resolve("ledger");
        try(var ledger=new UsdtLedger(path)){
            ledger.apply(UUID.randomUUID(),UsdtLedger.Operation.GIVE,owner,null,v("5.12345678"));
            ok(ledger.teamMerge(UUID.randomUUID(),team,java.util.List.of(owner))==TeamWallet.Result.APPLIED);
            ledger.apply(UUID.randomUUID(),UsdtLedger.Operation.GIVE,owner,null,v("2.00000001"));
            ok(ledger.teamPinObligation(owner,team,obligation));
            ok(!ledger.teamDisbandPreflight(team,owner));
            ok(ledger.teamDisband(transition,team,owner)==TeamWallet.Result.REJECTED);
            eq("5.12345678",ledger.teamUsdt(team));eq("2.00000001",ledger.balance(owner).available());
            ok(ledger.teamReleaseObligation(owner,team,obligation));
            ok(ledger.teamDisbandPreflight(team,owner));
            ok(ledger.teamDisband(transition,team,owner)==TeamWallet.Result.APPLIED);
            eq("7.12345679",ledger.balance(owner).available());eq("0",ledger.teamUsdt(team));
            ok(ledger.teamDisband(transition,team,owner)==TeamWallet.Result.APPLIED);
            ok(ledger.teamDisband(transition,team,UUID.randomUUID())==TeamWallet.Result.CONFLICT);
            denied(()->ledger.teamTransfer(UUID.randomUUID(),owner,team,false,v("1")));
        }
        try(var ledger=new UsdtLedger(path)){
            eq("7.12345679",ledger.balance(owner).available());eq("0",ledger.teamUsdt(team));
            ok(ledger.teamDisband(transition,team,owner)==TeamWallet.Result.APPLIED);
            ok(ledger.teamDisband(UUID.randomUUID(),team,owner)==TeamWallet.Result.CONFLICT);
            denied(()->ledger.gameWallet(UUID.randomUUID(),owner,v("0"),v("1"),team));
            denied(()->ledger.prepareExchange(UUID.randomUUID(),owner,true,v("1"),null,team));
            denied(()->ledger.teamPinSale(owner,team,UUID.randomUUID(),v("1")));
            denied(()->ledger.teamPinObligation(owner,team,UUID.randomUUID()));
            ok(ledger.meReserve(owner,MeMarketWallet.Price.of(BigInteger.valueOf(100),1),1,"closed",team)==null);
            ledger.apply(UUID.randomUUID(),UsdtLedger.Operation.GIVE,owner,null,v("1"));
            ok(ledger.teamDisband(transition,team,owner)==TeamWallet.Result.APPLIED);
            eq("8.12345679",ledger.balance(owner).available());
            UUID r=UUID.randomUUID(),other=new UUID((r.getMostSignificantBits()&~0xf000L)|0x8000L,r.getLeastSignificantBits());
            ledger.teamTransfer(UUID.randomUUID(),owner,other,false,v("1"));
            ledger.apply(UUID.randomUUID(),UsdtLedger.Operation.SET,owner,null,ExchangeRates.MAX_USDT);
            ok(!ledger.teamDisbandPreflight(other,owner));ok(ledger.teamDisband(UUID.randomUUID(),other,owner)==TeamWallet.Result.REJECTED);
            eq("1",ledger.teamUsdt(other));
        }
    }
    private static void gamblingRecoveryWithoutRouting()throws Exception{
        UUID actor=UUID.randomUUID(),random=UUID.randomUUID(),round=UUID.randomUUID(),stake=UUID.randomUUID(),terminal=UUID.randomUUID();
        UUID team=new UUID((random.getMostSignificantBits()&~0xf000L)|0x8000L,random.getLeastSignificantBits());
        var path=Files.createTempDirectory("team-gambling-routing-").resolve("ledger");
        try{
            try(var ledger=new UsdtLedger(path)){
                ledger.apply(UUID.randomUUID(),UsdtLedger.Operation.GIVE,actor,null,v("100"));
                ledger.teamTransfer(UUID.randomUUID(),actor,team,false,v("50"));
                ok(GameWallet.changeRoundLedger(ledger,actor,round,stake,stake,"stake",1000,0,team,true));
                eq("40",ledger.teamUsdt(team));eq("50",ledger.balance(actor).available());
            }
            try(var ledger=new UsdtLedger(path)){
                // The old receipt must verify even if no valid new transaction can route.
                ok(GameWallet.changeRoundLedger(ledger,actor,round,stake,stake,"stake",1000,0,null,false));
                ok(!GameWallet.changeRoundLedger(ledger,actor,round,stake,stake,"stake",999,0,null,false));
                var fresh=UUID.randomUUID();
                ok(!GameWallet.changeRoundLedger(ledger,actor,UUID.randomUUID(),fresh,fresh,"stake",1000,0,null,false));
                ok(!ledger.hasGameWalletChange(fresh,actor));
                eq("40",ledger.teamUsdt(team));eq("50",ledger.balance(actor).available());
                ok(GameWallet.changeRoundLedger(ledger,actor,round,terminal,stake,"terminal",0,2500,null,false));
                ok(GameWallet.changeRoundLedger(ledger,actor,round,terminal,stake,"terminal",0,2500,null,false));
                eq("65",ledger.teamUsdt(team));eq("50",ledger.balance(actor).available());
                ok(ledger.obligationFunding(actor,round)==null);
            }
            try(var ledger=new UsdtLedger(path)){
                ok(GameWallet.changeRoundLedger(ledger,actor,round,stake,stake,"stake",1000,0,null,false));
                ok(GameWallet.changeRoundLedger(ledger,actor,round,terminal,stake,"terminal",0,2500,null,false));
                eq("65",ledger.teamUsdt(team));eq("50",ledger.balance(actor).available());
            }
        }finally{Files.deleteIfExists(path);Files.deleteIfExists(path.getParent());}
    }

    public static void main(String[] args)throws Exception{
        var a=UUID.randomUUID();var b=UUID.randomUUID();
        var random=UUID.randomUUID();UUID team=new UUID((random.getMostSignificantBits()&~0xf000L)|0x8000L,random.getLeastSignificantBits());
        UUID deposit=UUID.randomUUID(),purchase=ShopWallet.purchaseReceipt(b,UUID.randomUUID(),1),sale=ShopWallet.saleReceipt(b,UUID.randomUUID());
        UUID obligation=UUID.randomUUID(),stake=UUID.randomUUID(),payout=UUID.randomUUID();
        UUID job=UUID.randomUUID(),base=RealtyWallet.historyId(a,UUID.randomUUID());
        var path=Files.createTempDirectory("team-wallet-ledger-").resolve("ledger");
        MeMarketWallet.Hold hold;
        try(var ledger=new UsdtLedger(path)){
            ledger.apply(UUID.randomUUID(),UsdtLedger.Operation.GIVE,a,null,v("1000"));
            ledger.teamTransfer(deposit,a,team,false,v("500"));
            ledger.teamTransfer(deposit,a,team,false,v("500")); // exact replay idempotent
            denied(()->ledger.teamTransfer(deposit,a,team,false,v("501")));
            eq("500",ledger.balance(a).available());eq("0",ledger.balance(b).available());
            eq("500",ledger.teamUsdt(team));eq("0",ledger.balance(team).available()); // namespace distinct
            ok(!ledger.teamCanDisband(team));
            ok(ledger.shopDebitOnce(b,purchase,ShopWallet.ReceiptKind.PURCHASE,v("30"),team)==ShopWallet.MarketDebit.NEW);
            ok(ledger.shopDebitOnce(b,purchase,ShopWallet.ReceiptKind.PURCHASE,v("30"),null)==ShopWallet.MarketDebit.ALREADY);
            ok(ledger.shopReceiptState(b,purchase,ShopWallet.ReceiptKind.PURCHASE,v("30"))==ShopWallet.ReceiptState.APPLIED);
            eq("470",ledger.teamUsdt(team));eq("0",ledger.balance(b).available());
            ledger.teamPinSale(b,team,sale,v("10"));
            ok(ShopWallet.settleReserved(ledger,b,sale,BigInteger.valueOf(1000),null)==ShopWallet.ReservedCredit.HOLD);
            ok(ShopWallet.settleReserved(ledger,b,sale,BigInteger.valueOf(1001),team)==ShopWallet.ReservedCredit.HOLD);
            eq("470",ledger.teamUsdt(team));
            hold=ledger.meReserve(a,MeMarketWallet.Price.of(BigInteger.valueOf(1000),1),5,"test",team);
            ok(hold!=null);eq("420",ledger.freeUsdt(b,team));
            denied(()->ledger.teamTransfer(UUID.randomUUID(),b,team,true,v("421")));
            ok(ledger.teamPinObligation(b,team,obligation));
            ledger.gameWallet(stake,b,v("20"),v("0"),team);
            eq("400",ledger.freeUsdt(a,team));
            ledger.fundRealtyOrder(base,a,job,v("10"),team);
            eq("290",ledger.freeUsdt(b,team)); // 100 fee held, 10 base paid
            eq("0",ledger.balance(b).available());
        }
        try(var ledger=new UsdtLedger(path)){
            eq("290",ledger.freeUsdt(b,team));eq("500",ledger.balance(a).available());
            ok(team.equals(ledger.receiptFunding(b,stake)));ok(team.equals(ledger.obligationFunding(b,obligation)));
            ok(ShopWallet.settleReserved(ledger,b,sale,BigInteger.valueOf(1000),team)==ShopWallet.ReservedCredit.APPLIED);
            ok(ShopWallet.settleReserved(ledger,b,sale,BigInteger.valueOf(1000),team)==ShopWallet.ReservedCredit.APPLIED);
            eq("300",ledger.freeUsdt(a,team));
            ok(ledger.meFinish(hold,true));ok(ledger.meFinish(hold,true));eq("300",ledger.freeUsdt(a,team));
            ledger.settleRealtyOrderFee(a,job,false);ledger.settleRealtyOrderFee(a,job,false);eq("400",ledger.freeUsdt(b,team));
            ledger.gameWallet(payout,b,v("0"),v("25"),team);
            ledger.gameWallet(payout,b,v("0"),v("25"),team);
            eq("425",ledger.freeUsdt(a,team));
            ok(ledger.teamReleaseObligation(b,team,obligation));ok(ledger.teamReleaseObligation(b,team,obligation));
            denied(()->ledger.teamPinObligation(b,team,obligation));
            ledger.teamTransfer(UUID.randomUUID(),a,team,true,v("425"));
            eq("925",ledger.balance(a).available());eq("0",ledger.balance(b).available());ok(ledger.teamCanDisband(team));
        }
        try(var ledger=new UsdtLedger(path)){
            eq("925",ledger.balance(a).available());eq("0",ledger.teamUsdt(team));ok(ledger.teamCanDisband(team));
            ok(ledger.shopReceiptState(b,sale,ShopWallet.ReceiptKind.SALE,v("10"))==ShopWallet.ReceiptState.APPLIED);
        }
        automaticDisband();
        nearCapEmc();
        untouchedSaleRelease();
        gamblingRecoveryWithoutRouting();
        System.out.println("TeamWalletLedgerTest: treasury, exact retry, shared holds, persistent obligations and replay passed");
    }
}
