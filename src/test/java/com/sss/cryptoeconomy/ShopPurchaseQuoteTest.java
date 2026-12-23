package com.sss.cryptoeconomy;

import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** A price change must reject the old confirmation, never silently change the debit. */
public final class ShopPurchaseQuoteTest {
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        var field=Bootstrap.class.getDeclaredField("isBootstrapped");field.setAccessible(true);field.setBoolean(null,true);
        PortVanillaFixtures.prepareOfflineLoader();
        BuiltInRegistries.bootStrap();
        var original=offer(Items.STONE,3,BigInteger.valueOf(4));
        check(LaptopCatalog.samePurchasedOffer(original,offer(Items.STONE,3,BigInteger.valueOf(4))),"exact duplicate offer");
        check(!LaptopCatalog.samePurchasedOffer(original,offer(Items.STONE,3,BigInteger.valueOf(5))),"one cent change");
        check(!LaptopCatalog.samePurchasedOffer(original,offer(Items.STONE,4,BigInteger.valueOf(4))),"bundle changed at same price");
        check(!LaptopCatalog.samePurchasedOffer(original,offer(Items.DIRT,3,BigInteger.valueOf(4))),"different item");
        var tagged=offer(Items.STONE,3,BigInteger.valueOf(4));
        PortVanillaFixtures.custom(tagged.stack(),tag->tag.putBoolean("tagged",true));
        check(!LaptopCatalog.samePurchasedOffer(original,tagged),"NBT change rejected");
        check(!LaptopCatalog.samePurchasedOffer(original,null),"removed current offer");
        var large=offer(Items.STONE,64,ShopPriceLimits.MAX_CENTS);
        check(!LaptopCatalog.samePurchasedOffer(large,offer(Items.STONE,64,ShopPriceLimits.MAX_CENTS.subtract(BigInteger.ONE))),
                "maximum quote distinguishes one cent");
        String source=Files.readString(Path.of("src/main/java/com/sss/cryptoeconomy/LaptopMenu.java"));
        before(source,"void acceptQuickPurchase(ServerPlayer","void acceptPurchase(ServerPlayer","currentPurchaseQuote(buyer,offer)","deliverPurchase(buyer,");
        before(source,"void acceptPurchase(ServerPlayer","private static boolean currentPurchaseQuote","currentPurchaseQuote(buyer,offer)","deliverPurchase(buyer,");
        before(source,"// Paid study must reject","private void finishStudy","fee.equals(studyPrice(live))","applyPaid(buyer,");
        System.out.println("Exact small/large price, changed bundle, removed offer, and both pre-debit buy/study guards passed.");
    }
    private static LaptopCatalog.Offer offer(net.minecraft.world.item.Item item,int count,BigInteger price){
        return new LaptopCatalog.Offer(new ItemStack(item,count),price);
    }
    private static void before(String source,String start,String end,String first,String second){
        int from=source.indexOf(start),to=source.indexOf(end,from+1);
        check(from>=0&&to>from,"source route present");String route=source.substring(from,to);
        check(route.indexOf(first)>=0&&route.indexOf(second)>route.indexOf(first),"before debit: "+start);
    }
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
}
