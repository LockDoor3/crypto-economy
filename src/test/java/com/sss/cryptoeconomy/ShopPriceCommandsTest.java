package com.sss.cryptoeconomy;

import com.google.gson.JsonParser;
import java.math.BigInteger;
import java.nio.file.Files;
import java.util.List;
import java.util.Set;

public final class ShopPriceCommandsTest {
    public static void main(String[] args) throws Exception{
        var all=List.of("z:unpriced","minecraft:air","d:configured","a:unpriced","a:unpriced","m:recipe");
        var missing=MissingUsdtReport.missingIds(all,Set.of("d:configured","m:recipe"));
        if(!missing.equals(List.of("a:unpriced","z:unpriced")))throw new AssertionError(missing);
        if(!BigInteger.valueOf(125050).equals(ShopPriceLimits.parseUsdtCents("1250.50"))
                ||!BigInteger.ONE.equals(ShopPriceLimits.parseUsdtCents("0.01"))
                ||!BigInteger.valueOf(500).equals(ShopPriceLimits.parseUsdtCents("5")))
            throw new AssertionError("USDT numeric units");
        for(String bad:List.of("1.234","0","-3","1e4","NaN","10000000000000000000000001"))
            if(ShopPriceLimits.parseUsdtCents(bad)!=null)throw new AssertionError(bad);
        var dir=Files.createTempDirectory("eco-price-commands-test-");
        var file=dir.resolve(MissingUsdtReport.RELATIVE_PATH);
        try{
            MissingUsdtReport.write(dir,missing);
            var first=JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            if(first.get("missing_count").getAsInt()!=2
                    ||!first.getAsJsonArray("items").get(0).getAsString().equals("a:unpriced"))
                throw new AssertionError(first);
            MissingUsdtReport.write(dir,List.of());
            var second=JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            if(second.get("missing_count").getAsInt()!=0||second.getAsJsonArray("items").size()!=0)
                throw new AssertionError(second);
        }finally{
            Files.deleteIfExists(file);
            Files.deleteIfExists(file.getParent());
            Files.deleteIfExists(file.getParent().getParent());
            Files.deleteIfExists(dir);
        }
        System.out.println("Price commands verified: exact cents, report ordering, exclusions and replacement.");
    }
}
