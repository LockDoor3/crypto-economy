package com.sss.cryptoeconomy;

import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;

/** Runs only on a temporary fixture, not user config or a live server. */
public final class ShopPriceOverridesTest {
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        var initialized = Bootstrap.class.getDeclaredField("isBootstrapped");
        initialized.setAccessible(true);
        initialized.setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        Path tmp=Files.createTempDirectory("eco-price-overrides-");
        try {
            Path file=tmp.resolve("crypto_economy/shop_prices.toml");
            check(ShopPriceOverrides.reload(null,file),"first-load template");
            check(Files.readString(file).contains("# \"minecraft:carrot\""),"commented examples");
            check(ShopPriceOverrides.snapshot(null).isEmpty(),"no defaults overridden");
            String raw="[prices]\n\"minecraft:carrot\" = \"1.23\"\n\"minecraft:diamond\" = \"2\"\n";
            Files.writeString(file,raw);
            check(ShopPriceOverrides.reload(null,file),"valid custom prices");
            var expected=Map.of(Items.CARROT,BigInteger.valueOf(123),Items.DIAMOND,BigInteger.valueOf(200));
            check(expected.equals(ShopPriceOverrides.snapshot(null)),"exact cents");
            check(raw.equals(Files.readString(file)),"user content stays intact");
            for(String invalid:List.of("\"minecraft:carrot\" = \"1.001\"", "\"minecraft:iron_ore\" = \"1\"", "\"minecraft:does_not_exist\" = \"1\"", "\"minecraft:air\" = \"1\"", "\"minecraft:carrot\" = 1", "\"minecraft:carrot\" = \"0\"", "\"minecraft:carrot\" = \"1\"\n\"minecraft:carrot\" = \"2\"")) {
                String bad="[prices]\n"+invalid+"\n";
                Files.writeString(file,bad);
                check(!ShopPriceOverrides.reload(null,file),"invalid whole-file input: "+invalid);
                check(expected.equals(ShopPriceOverrides.snapshot(null)),"last valid snapshot retained");
                check(bad.equals(Files.readString(file)),"invalid file never overwritten");
            }
            Files.writeString(file,"[prices]\n");
            check(ShopPriceOverrides.reload(null,file)&&ShopPriceOverrides.snapshot(null).isEmpty(),"removing overrides restores defaults");
            System.out.println("PASS: custom prices generated empty, exact cents, exclusions, all-or-none reload, unchanged user files");
        } finally {
            try(var paths=Files.walk(tmp)){
                for(Path own:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(own);
            }
        }
    }
    private static void check(boolean value,String what){if(!value)throw new AssertionError(what);}
}