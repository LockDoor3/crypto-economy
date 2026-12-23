package com.sss.cryptoeconomy;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.minecraft.core.registries.BuiltInRegistries;

/** Test real server price file lifecycle and the same catalogue used by wallet transactions. */
@GameTestHolder("crypto_economy")
@PrefixGameTestTemplate(false)
public final class CustomShopPricesGameTest {
    private static BigInteger n(int value){return BigInteger.valueOf(value);}
    private static void quote(GameTestHelper h,Item item,int cents){
        var server=h.getLevel().getServer();var sample=new ItemStack(item);
        var offer=LaptopCatalog.shopOffer(server,sample);
        h.assertTrue(offer!=null&&offer.cents().equals(n(cents)),"custom shop quote "+item+" expected "+cents+" got "+offer);
        h.assertTrue(LaptopCatalog.samePurchasedOffer(offer,LaptopCatalog.saleOffer(server,sample)),"authoritative sale matches "+item);
        h.assertTrue(LaptopCatalog.samePurchasedOffer(offer,LaptopCatalog.marketOffer(server,sample)),"authoritative market matches "+item);
        h.assertTrue(n(cents).equals(ShopMaterialPrice.cents(server,item,1)),"authoritative material quote "+item);
        h.assertTrue(n(cents).equals(ShopMaterialPrice.batch(server).apply(item,1)),"cached batch quote "+item);
        h.assertTrue(LaptopCatalog.snapshot(server).stream().anyMatch(row->LaptopCatalog.samePurchasedOffer(offer,row)),"client offer matches "+item);
    }
    @GameTest(template="empty",batch="shop_custom_prices",timeoutTicks=300)
    @SuppressWarnings("unchecked")
    public static void customPriceFile(GameTestHelper h)throws Exception{
        var server=h.getLevel().getServer();
        Path directory=Files.createTempDirectory("eco-price-test-"); Path file=directory.resolve("shop_prices.toml");
        ModConfigSpec.ConfigValue<List<? extends String>> rows=UnifiedConfig.serverSpec().getValues().get("offers");
        var previousRows=List.copyOf(rows.get());
        try{
            h.assertTrue(Files.isRegularFile(ShopPriceOverrides.path()),"startup generated real config file");
            h.assertTrue(ShopPriceOverrides.reload(server,file),"first load creates example file");
            var initial=Files.readString(file);
            h.assertTrue(initial.contains("# \"minecraft:glow_ink_sac\" = \"4.00\"")&&ShopPriceOverrides.snapshot(server).isEmpty(),"examples disabled, no hidden prices");
            quote(h,Items.WHEAT,24);quote(h,Items.GOLDEN_CARROT,1884);
            String authored="[prices]\n\"minecraft:wheat\" = \"5.25\"\n\"minecraft:carrot\" = \"1.23\"\n";
            Files.writeString(file,authored);
            h.assertTrue(ShopPriceOverrides.reload(server,file)&&Files.readString(file).equals(authored),"valid edits loaded, never rewritten");
            quote(h,Items.WHEAT,525);quote(h,Items.CARROT,123);quote(h,Items.GOLDEN_CARROT,1884);
            var boundaries=ShopPriceOverrides.parse(("[prices]\n\"minecraft:cobblestone\" = \"0.01\"\n\"minecraft:dirt\" = \""+new java.math.BigDecimal(ShopPriceLimits.MAX_CENTS,2).toPlainString()+"\"\n").getBytes(StandardCharsets.UTF_8));
            h.assertTrue(n(1).equals(boundaries.get(Items.COBBLESTONE))&&ShopPriceLimits.MAX_CENTS.equals(boundaries.get(Items.DIRT)),"exact minimum and maximum USDT cents");
            LaptopCatalog.setWorldUnitPrice(BuiltInRegistries.ITEM.getKey(Items.WHEAT),n(777));
            quote(h,Items.WHEAT,777);quote(h,Items.CARROT,123);
            rows.set(previousRows);rows.save();ShopMaterialPrice.pricesChanged();
            quote(h,Items.WHEAT,525);
            String[] invalid={
                "[prices]\n\"minecraft:wheat\" = \"5.25\"\n\"minecraft:unknown_item_xyz\" = \"1.00\"\n",
                "[prices]\n\"minecraft:air\" = \"1.00\"\n",
                "[prices]\n\"minecraft:diamond_ore\" = \"1.00\"\n",
                "[prices]\n\"minecraft:wheat\" = \"-2.00\"\n",
                "[prices]\n\"minecraft:wheat\" = \"0.00\"\n",
                "[prices]\n\"minecraft:wheat\" = \"0.001\"\n",
                "[prices]\n\"minecraft:wheat\" = 5.25\n",
                "[prices]\n\"wheat\" = \"5.25\"\n",
                "[prices]\n\"minecraft:wheat\" = \"5.25\"\n\"minecraft:wheat\" = \"5.26\"\n",
                "[prices]\n\"minecraft:wheat\" = \"100000000000000000000000000000000000000\"\n",
                "[prices]\n#"+"x".repeat(1_048_576)
            };
            for(String rejected:invalid){
                Files.writeString(file,rejected);
                h.assertTrue(!ShopPriceOverrides.reload(server,file),"invalid edit rejected atomically");
                h.assertTrue(Files.readString(file).equals(rejected),"invalid user file preserved unchanged");
                quote(h,Items.WHEAT,525);quote(h,Items.CARROT,123);
            }
            Files.writeString(file,"[prices]\n");
            h.assertTrue(ShopPriceOverrides.reload(server,file)&&ShopPriceOverrides.snapshot(server).isEmpty(),"empty table restores defaults");
            quote(h,Items.WHEAT,24);quote(h,Items.CARROT,64);
            h.succeed();
        }finally{
            rows.set(previousRows);rows.save();ShopMaterialPrice.pricesChanged();
            ShopPriceOverrides.reload(server,ShopPriceOverrides.path());
            Files.deleteIfExists(file);Files.deleteIfExists(directory);
        }
    }
}
