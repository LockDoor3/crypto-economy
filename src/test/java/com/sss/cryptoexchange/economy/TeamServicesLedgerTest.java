package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.file.Files;
import java.util.UUID;

/** Cross-module balance, durable holds, and account-pinned recovery in a disposable ledger. */
public final class TeamServicesLedgerTest {
    private static int checked;
    private static void must(boolean condition,String reason){checked++;if(!condition)throw new AssertionError(reason);}
    private static BigDecimal value(String n){return new BigDecimal(n);}
    private static void amount(BigDecimal n,String expected){must(n.compareTo(value(expected))==0,"Expected "+expected+", received "+n);}
    public static void main(String[] args)throws Exception{
        var dir=Files.createTempDirectory("team-services-ledger-");
        var journal=dir.resolve("wallet.journal");
        UUID actor=UUID.randomUUID(),peer=UUID.randomUUID(),seed=UUID.randomUUID(),team=new UUID((seed.getMostSignificantBits()&~0xf000L)|0x8000L,seed.getLeastSignificantBits()),order=UUID.randomUUID(),round=UUID.randomUUID();
        UUID base=UUID.nameUUIDFromBytes("team:construction".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        UUID stake=UUID.randomUUID(),terminal=UUID.randomUUID(),sale=UUID.randomUUID(),saleReceipt=ShopWallet.saleReceipt(actor,sale);
        MeMarketWallet.Hold hold;
        try{
            try(var ledger=new UsdtLedger(journal)){
                ledger.apply(UUID.randomUUID(),UsdtLedger.Operation.GIVE,actor,null,value("500"));
                ledger.teamTransfer(UUID.randomUUID(),actor,team,false,value("400"));
                amount(ledger.freeUsdt(actor),"100");
                amount(ledger.freeUsdt(peer,team),"400");
                must(ledger.teamPinObligation(actor,team,order),"Construction obligation pinned");
                ledger.fundRealtyOrder(base,actor,order,value("50"),team);
                must(team.equals(ledger.receiptFunding(actor,base)),"Construction receipt pins team");
                amount(ledger.freeUsdt(peer,team),"250");
                hold=ledger.meReserve(peer,MeMarketWallet.Price.of(BigInteger.valueOf(100),1),10,"team storage",team);
                must(hold!=null&&hold.count()==10,"ME reservation");
                amount(ledger.freeUsdt(actor,team),"240");
                must(ledger.teamPinObligation(actor,team,round),"Deferred round pinned");
                ledger.gameWallet(stake,actor,value("25"),BigDecimal.ZERO,team);
                amount(ledger.freeUsdt(peer,team),"215");
                must(team.equals(ledger.receiptFunding(actor,stake)),"Stake funding pinned");
                must(!ledger.teamCanDisband(team),"Pending liabilities prevent team disband");
                ledger.teamPinSale(actor,team,saleReceipt,value("5"));
                must(team.equals(ledger.teamSaleAccount(saleReceipt)),"Market credit pin");
                must(MarketSettlementWallet.settle(ledger,actor,new MarketSettlementWallet.Sale(sale,BigInteger.valueOf(500),false,team))
                        ==MarketSettlementWallet.Credit.SETTLED,"Exact original fresh market sale settles");
            }
            try(var ledger=new UsdtLedger(journal)){
                must(team.equals(ledger.obligationFunding(actor,round)),"Round obligation survives restart");
                must(team.equals(ledger.obligationFunding(actor,order)),"Construction obligation survives restart");
                must(team.equals(ledger.receiptFunding(actor,stake)),"Stake receipt survives restart");
                amount(ledger.freeUsdt(actor),"100");
                amount(ledger.freeUsdt(peer,team),"220");
                ledger.gameWallet(terminal,actor,BigDecimal.ZERO,value("30"),team);
                ledger.gameWallet(terminal,actor,BigDecimal.ZERO,value("30"),team);
                must(ledger.teamReleaseObligation(actor,team,round),"Round settled");
                amount(ledger.freeUsdt(actor,team),"250");
                must(ledger.meRecover(hold.id(),true),"Restored ME hold captures pinned team");
                amount(ledger.freeUsdt(actor,team),"250");
                ledger.settleRealtyOrderFee(actor,order,false);
                amount(ledger.freeUsdt(actor,team),"350");
                UUID refund=UUID.nameUUIDFromBytes("team:construction-refund".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                ledger.realtyWallet(refund,actor,false,value("15"),team);
                must(ledger.teamReleaseObligation(actor,team,order),"Construction settled");
                amount(ledger.freeUsdt(peer,team),"365");
                must(MarketSettlementWallet.settle(ledger,actor,new MarketSettlementWallet.Sale(sale,BigInteger.valueOf(500),true,team))
                        ==MarketSettlementWallet.Credit.RETIRED,"Receipt replay retires without double credit");
                amount(ledger.freeUsdt(peer,team),"365");
                amount(ledger.freeUsdt(peer),"0");
                ledger.teamTransfer(UUID.randomUUID(),actor,team,true,value("365"));
                amount(ledger.freeUsdt(actor),"465");
                must(ledger.teamCanDisband(team),"No remaining team funds/liabilities");
            }
            try(var ledger=new UsdtLedger(journal)){
                amount(ledger.freeUsdt(actor),"465");must(ledger.teamCanDisband(team),"Terminal state durable");
                UUID unresolved=UUID.randomUUID();
                ledger.teamPinSale(actor,team,ShopWallet.saleReceipt(actor,unresolved),value("5"));
                must(MarketSettlementWallet.settle(ledger,actor,new MarketSettlementWallet.Sale(unresolved,BigInteger.valueOf(500),true,team))
                        ==MarketSettlementWallet.Credit.HOLD,"Unproven restored sale held");
                must(!ledger.teamCanDisband(team),"Unclear pending sale prevents disband even with zero balance");
            }
        }finally{Files.deleteIfExists(journal);Files.deleteIfExists(dir);}
        System.out.println("Team services ledger: "+checked+" cross-module checks.");
    }
}
