package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.CRC32;
import java.util.UUID;

/** Shop and legacy receipt fixture; run the main method without starting Minecraft. */
public final class ShopStatisticsTest {
    public static void main(String[] args) throws Exception {
        var path=Files.createTempDirectory("crypto-economy-shop-stats").resolve("ledger.journal");
        UUID player=UUID.randomUUID(),other=UUID.randomUUID();
        UUID sale=UUID.randomUUID(),purchase=UUID.randomUUID(),legacy=UUID.nameUUIDFromBytes("legacy-sale".getBytes(StandardCharsets.UTF_8));
        try(var ledger=new UsdtLedger(path)){
            ledger.apply(UUID.randomUUID(),UsdtLedger.Operation.GIVE,player,null,amount("100"));
            ledger.gameWallet(UUID.randomUUID(),player,amount("5"),amount("2"));
            ledger.gameWallet(UUID.randomUUID(),player,BigDecimal.ZERO,amount("1"));
            ledger.shopPurchase(purchase,player,amount("12.50"));
            ledger.shopPurchase(purchase,player,amount("12.50"));
            ledger.shopSale(sale,player,amount("3.75"));
            ledger.shopSale(sale,player,amount("3.75"));
            var emc=ledger.prepareExchange(UUID.randomUUID(),player,true,amount("4"));
            ledger.finishExchange(emc,true);
            equal("7.75",ledger.stats(player).deposits());
            equal("12.50",ledger.stats(player).withdrawals());
            boolean rejected=false;
            try{ledger.shopPurchase(UUID.randomUUID(),player,amount("1000"));}
            catch(IllegalArgumentException expected){rejected=true;}
            if(!rejected)throw new AssertionError("Could not reject an unaffordable purchase");
            ledger.gameWallet(legacy,player,BigDecimal.ZERO,amount("1.25"));
            equal("7.75",ledger.stats(player).deposits());
            ledger.shopSale(legacy,player,amount("1.25"));
            ledger.shopSale(legacy,player,amount("1.25"));
            verify(ledger,player,other);
        }
        checkWindows();
        verifyLegacyColumns(Files.readAllBytes(path),sale,purchase,legacy);
        try(var ledger=new UsdtLedger(path)){
            ledger.shopSale(legacy,player,amount("1.25"));
            verify(ledger,player,other);
        }
    }

    private static void checkWindows() throws Exception {
        var path=Files.createTempDirectory("crypto-economy-shop-windows").resolve("ledger.journal");
        var now=java.time.Instant.parse("2026-03-31T12:00:00Z");
        var who=UUID.randomUUID();
        for(int days:new int[]{31,30,7,1,0}){
            var clock=java.time.Clock.fixed(now.minus(java.time.Duration.ofDays(days)),java.time.ZoneOffset.UTC);
            try(var ledger=new UsdtLedger(path,clock)){
                ledger.shopSale(UUID.randomUUID(),who,BigDecimal.ONE);
            }
        }
        try(var ledger=new UsdtLedger(path,java.time.Clock.fixed(now,java.time.ZoneOffset.UTC))){
            var sums=ledger.shopTotals(who);
            equal("2",sums.get(0).received());equal("3",sums.get(1).received());
            equal("4",sums.get(2).received());equal("5",sums.get(3).received());
            equal("5",ledger.balance(who).available());
        }
    }

    private static void verifyLegacyColumns(byte[] journal,UUID sale,UUID purchase,UUID legacy){
        var rows=ByteBuffer.wrap(journal);
        int marked=0;
        while(rows.hasRemaining()){
            int magic=rows.getInt(), length=rows.getInt(), crc=rows.getInt();
            byte[] data=new byte[length]; rows.get(data);
            var check=new CRC32();check.update(data);
            if(magic!=0x50454331||(int)check.getValue()!=crc)throw new AssertionError("Invalid old journal framing");
            String[] fields=new String(data,StandardCharsets.US_ASCII).split("\\t",-1);
            if(!fields[5].startsWith("+"))continue;
            marked++;
            if(fields.length!=7||!fields[2].equals("GAME_WALLET"))throw new AssertionError("Cannot downgrade");
            UUID id=UUID.fromString(fields[0]);
            BigDecimal debit=new BigDecimal(fields[5]).stripTrailingZeros().setScale(8);
            if(id.equals(sale)){
                equal("0",debit);
                if(!fields[6].equals("3.75000000"))throw new AssertionError("Cannot retry legacy shop sale");
            }else if(id.equals(purchase)){
                equal("12.50",debit);equal("0",amount(fields[6]));
            }else{
                UUID original=new UUID((id.getMostSignificantBits()&~0xf000L)|0x3000L,id.getLeastSignificantBits());
                if(!original.equals(legacy)||id.version()!=8)throw new AssertionError("Wrong legacy classification marker");
                equal("0",debit);equal("0",amount(fields[6]));
            }
        }
        if(marked!=3)throw new AssertionError("Expected three distinguishable old-format entries");
    }

    private static void verify(UsdtLedger ledger,UUID player,UUID other) {
        equal("9.00",ledger.stats(player).deposits());
        for(var range:ledger.shopTotals(player)){equal("5.00",range.received());equal("12.50",range.spent());}
        for(var range:ledger.shopTotals(other)){equal("0",range.received());equal("0",range.spent());}
        equal("12.50",ledger.stats(player).withdrawals());
        equal("94.50",ledger.balance(player).available());
        equal("0",ledger.stats(player).turnover());
        equal("0",ledger.stats(player).fees());
        equal("0",ledger.stats(other).deposits());
        equal("0",ledger.stats(other).withdrawals());
        var rows=ledger.history(player,0,50);
        if(rows.stream().filter(r->r.operation()==UsdtLedger.Operation.SHOP_PURCHASE).count()!=1
                ||rows.stream().filter(r->r.operation()==UsdtLedger.Operation.SHOP_SALE).count()!=2)
            throw new AssertionError("Missing or repeated shop history");
    }

    private static BigDecimal amount(String text){return new BigDecimal(text);}
    private static void equal(String expected,BigDecimal actual){
        if(amount(expected).compareTo(actual)!=0)throw new AssertionError("Expected "+expected+" but got "+actual);
    }
}
