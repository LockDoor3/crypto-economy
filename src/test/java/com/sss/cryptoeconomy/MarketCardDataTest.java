package com.sss.cryptoeconomy;

public final class MarketCardDataTest {
    private static void check(boolean value,String label){if(!value)throw new AssertionError(label);}
    public static void main(String[] args){
        var expanded=new MarketCardData(true,"minecraft:cobblestone",576,false,true);
        var nbt=expanded.encode();
        check(expanded.equals(MarketCardData.read(nbt)),"advanced round trip");
        check(nbt.getAllKeys().equals(java.util.Set.of("Version","Advanced","Sample","Stock","Sell","Buy")),
                "only approved settings leave the entity");
        check(expanded.stockFor(64,true)==576&&expanded.stockFor(64,false)==64,"cross-variant cap");
        check(expanded.stockFor(16,true)==144&&expanded.stockFor(1,false)==1,"respect item stack capacity");
        var basic=new MarketCardData(false,"",1,true,false);
        check(basic.equals(MarketCardData.read(basic.encode())),"empty basic template");
        var bad=basic.encode(); bad.putBoolean("Buy",true);
        check(MarketCardData.read(bad)==null,"no automatic buying without a sample");
        bad=expanded.encode(); bad.putByte("Sell",(byte)2);
        check(MarketCardData.read(bad)==null,"reject invalid toggle");
        bad=expanded.encode(); bad.putString("Sample","wrong item id");
        check(MarketCardData.read(bad)==null,"reject malformed sample ID");
        System.out.println("Verified market card data round trips, schema, toggles and variant-specific capacities.");
    }
}
