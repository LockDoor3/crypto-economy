package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.UUID;
import static com.sss.cryptoexchange.economy.RealtyWallet.UpgradePayment.*;

public final class RealtyAccelerationWalletTest {
    public static void main(String[] args) throws Exception {
        var folder=Files.createTempDirectory("realty-speed-wallet-");
        var journal=folder.resolve("wallet.journal");
        var owner=UUID.randomUUID();
        var order=UUID.randomUUID();
        var base=UUID.nameUUIDFromBytes("base".getBytes(StandardCharsets.UTF_8));
        var upgrade=UUID.nameUUIDFromBytes("speed".getBytes(StandardCharsets.UTF_8));
        var declined=UUID.nameUUIDFromBytes("declined".getBytes(StandardCharsets.UTF_8));
        var fee=new BigDecimal("25.50");
        try {
            try(var ledger=new UsdtLedger(journal)){
                ledger.apply(UUID.randomUUID(),UsdtLedger.Operation.GIVE,owner,null,new BigDecimal("175.49"));
                ledger.fundRealtyOrder(base,owner,order,new BigDecimal("50.00"));
                var before=Files.size(journal);
                check(ledger.realtySpeedPayment(upgrade,owner,fee,false)==ABSENT,"unconfirmed quote is read-only");
                check(ledger.realtySpeedPayment(upgrade,owner,fee,true)==INSUFFICIENT,"an order fee hold reduces free balance");
                check(ledger.realtySpeedPayment(upgrade,owner,fee,false)==ABSENT&&Files.size(journal)==before,"denial does not write");
                ledger.apply(UUID.randomUUID(),UsdtLedger.Operation.GIVE,owner,null,new BigDecimal("0.01"));
                check(ledger.realtySpeedPayment(upgrade,owner,fee,true)==APPLIED,"exact balance suffices");
                var paidSize=Files.size(journal);
                check(ledger.freeUsdt(owner).signum()==0,"paid exactly once");
                check(ledger.realtySpeedPayment(upgrade,owner,fee,true)==APPLIED&&Files.size(journal)==paidSize,
                        "same receipt is idempotent even when balance falls");
                check(ledger.realtySpeedPayment(declined,owner,fee,true)==INSUFFICIENT,"next quote declined");
                try{
                    ledger.realtySpeedPayment(upgrade,owner,new BigDecimal("25.51"),false);
                    throw new AssertionError("Mismatched amount accepted");
                }catch(IllegalArgumentException expected){}
            }
            try(var ledger=new UsdtLedger(journal)){
                var before=Files.size(journal);
                check(ledger.realtySpeedPayment(upgrade,owner,fee,false)==APPLIED,"exact receipt survives restart");
                check(ledger.realtySpeedPayment(declined,owner,fee,false)==ABSENT&&Files.size(journal)==before,
                        "unfunded intent never becomes a charge during recovery");
                check(ledger.displayHistory(owner,"REALTY",0).size()==2,"base and supplement are separate typed rows");
                var refund=UUID.nameUUIDFromBytes("speed-down".getBytes(StandardCharsets.UTF_8));
                var sum=new BigDecimal("8.00");
                check(ledger.realtySpeedPayment(refund,owner,sum,false,false)==ABSENT,"unconfirmed slowdown does not credit");
                check(ledger.realtySpeedPayment(refund,owner,sum,false,true)==APPLIED,"confirmed slowdown credits exact amount");
                var appliedSize=Files.size(journal);
                check(ledger.realtySpeedPayment(refund,owner,sum,false,true)==APPLIED&&Files.size(journal)==appliedSize
                        &&ledger.freeUsdt(owner).compareTo(sum)==0,"repeated signed adjustment does not duplicate credit");
                check(ledger.displayHistory(owner,"REALTY",0).size()==3,"refund has a separate typed row");
            }
            try(var ledger=new UsdtLedger(journal)){
                var refund=UUID.nameUUIDFromBytes("speed-down".getBytes(StandardCharsets.UTF_8));
                check(ledger.realtySpeedPayment(refund,owner,new BigDecimal("8.00"),false,false)==APPLIED,"refund survives restart");
            }
        }finally{
            try(var files=Files.list(folder)){for(var p:files.toList())Files.deleteIfExists(p);}
            Files.deleteIfExists(folder);
        }
        System.out.println("Acceleration receipt, spendable balance, idempotency, exact payload and restart passed.");
    }
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
