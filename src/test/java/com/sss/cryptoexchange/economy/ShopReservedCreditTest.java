package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.file.Files;
import java.util.UUID;
import static com.sss.cryptoexchange.economy.ShopWallet.ReservedCredit.*;

/** The same wallet method used by ShopDeposit, against a temporary real USDT journal. */
public final class ShopReservedCreditTest {
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        var dir=Files.createTempDirectory("eco-reserved-wallet-");
        var path=dir.resolve("wallet.journal");
        var owner=UUID.randomUUID();var other=UUID.randomUUID();
        var ticket=ShopWallet.saleReceipt(owner,UUID.randomUUID());
        var largeTicket=ShopWallet.saleReceipt(other,UUID.randomUUID());
        var cap=ExchangeRates.MAX_USDT;var maxCents=cap.movePointRight(2).toBigIntegerExact();
        try{
            try(var ledger=new UsdtLedger(path)){
                ledger.apply(UUID.randomUUID(),UsdtLedger.Operation.SET,owner,null,cap);
                check(ShopWallet.settleReserved(ledger,owner,ticket,BigInteger.ONE)==FULL,"exactly one cent over bound waits");
                check(ledger.shopReceiptState(owner,ticket,ShopWallet.ReceiptKind.SALE,new BigDecimal("0.01"))
                        ==ShopWallet.ReceiptState.ABSENT,"waiting did not write a payment");
                check(ShopWallet.settleReserved(ledger,other,largeTicket,maxCents)==APPLIED,"full-range exact sale");
            }
            try(var ledger=new UsdtLedger(path)){
                check(ShopWallet.settleReserved(ledger,owner,ticket,BigInteger.ONE)==FULL,"still waiting after reopen");
                ledger.apply(UUID.randomUUID(),UsdtLedger.Operation.TAKE,owner,null,new BigDecimal("0.01"));
                check(ShopWallet.settleReserved(ledger,owner,ticket,BigInteger.ONE)==APPLIED,"exact headroom settles same ticket");
                check(ledger.balance(owner).available().compareTo(cap)==0,"exact cap");
            }
            try(var ledger=new UsdtLedger(path)){
                check(ShopWallet.settleReserved(ledger,owner,ticket,BigInteger.ONE)==APPLIED,"known payment wins over full state");
                check(ShopWallet.settleReserved(ledger,owner,ticket,BigInteger.TWO)==HOLD,"different terms never reported as full");
                check(ShopWallet.settleReserved(ledger,other,ticket,BigInteger.ONE)==HOLD,"wrong owner");
                check(ShopWallet.settleReserved(ledger,owner,UUID.randomUUID(),maxCents.add(BigInteger.ONE))==HOLD,
                        "impossible amount is not a capacity wait");
                check(ShopWallet.settleReserved(ledger,owner,UUID.randomUUID(),BigInteger.ZERO)==HOLD,"no zero settlement");
                check(ledger.balance(owner).available().compareTo(cap)==0&&ledger.balance(other).available().compareTo(cap)==0,
                        "reopening preserved both balances");
            }
            System.out.println("Reserved sale: native ledger proved full/absent, exact-cap settlement, restart, and conflicting terms.");
        }finally{
            Files.deleteIfExists(path);
            Files.deleteIfExists(dir);
        }
    }
}
