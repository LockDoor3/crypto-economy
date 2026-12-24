package com.sss.cryptoeconomy;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.FireworkRocketRecipe;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("crypto_economy")
@PrefixGameTestTemplate(false)
public class RestoredShopPricesGameTest {
    private static BigInteger n(long x){return BigInteger.valueOf(x);}
    private static void price(GameTestHelper h, Item item,long cents){
        var server=h.getLevel().getServer();
        var offer=LaptopCatalog.shopOffer(server,new ItemStack(item));
        h.assertTrue(offer!=null&&offer.cents().equals(n(cents)),item+" expected "+cents+" got "+offer);
        h.assertTrue(n(cents).equals(ShopMaterialPrice.cents(server,item,1)),"material quote disagrees "+item);
    }
    @GameTest(template="empty",batch="shop_restored_prices",timeoutTicks=300)
    public static void actualRestoredPrices(GameTestHelper h){
        price(h,Items.WHEAT,24);price(h,Items.CARROT,64);price(h,Items.GOLDEN_CARROT,1884);
        price(h,Items.POTATO,64);price(h,Items.BEETROOT,64);price(h,Items.NETHER_WART,24);
        price(h,Items.WHEAT_SEEDS,16);price(h,Items.BEETROOT_SEEDS,16);
        price(h,Items.GLOWSTONE_DUST,384);price(h,Items.REDSTONE,64);price(h,Items.DIAMOND,8192);
        price(h,Items.EMERALD,512);price(h,Items.QUARTZ,256);price(h,Items.NETHER_STAR,139264);
        price(h,Items.STICK,2);price(h,Items.INK_SAC,16);price(h,Items.GLOW_INK_SAC,400);
        for(var item:List.of(Items.MUSIC_DISC_11,Items.MUSIC_DISC_13,Items.MUSIC_DISC_5,Items.MUSIC_DISC_BLOCKS,Items.MUSIC_DISC_CAT,Items.MUSIC_DISC_CHIRP,Items.MUSIC_DISC_FAR,Items.MUSIC_DISC_MALL,Items.MUSIC_DISC_MELLOHI,Items.MUSIC_DISC_OTHERSIDE,Items.MUSIC_DISC_PIGSTEP,Items.MUSIC_DISC_RELIC,Items.MUSIC_DISC_STAL,Items.MUSIC_DISC_STRAD,Items.MUSIC_DISC_WAIT,Items.MUSIC_DISC_WARD))price(h,item,2048);
        price(h,Items.MUSIC_DISC_CREATOR,40960);price(h,Items.MUSIC_DISC_CREATOR_MUSIC_BOX,8192);price(h,Items.MUSIC_DISC_PRECIPICE,12224);
        h.assertTrue(LaptopCatalog.shopOffer(h.getLevel().getServer(),new ItemStack(CryptoEconomy.MARKET_ITEM.get())).cents().equals(n(11049)),"restored basic market recipe price");
        h.assertTrue(LaptopCatalog.shopOffer(h.getLevel().getServer(),new ItemStack(CryptoEconomy.ADVANCED_MARKET_ITEM.get())).cents().equals(n(57508)),"restored advanced market recipe price");
        var server=h.getLevel().getServer();
        var rockets=LaptopCatalog.snapshot(server).stream().filter(o->o.stack().is(Items.FIREWORK_ROCKET)).toList();
        h.assertTrue(rockets.size()==3,"three distinct rocket listings");
        var recipe=server.getRecipeManager().getRecipes().stream().map(r->r.value()).filter(FireworkRocketRecipe.class::isInstance)
                .map(FireworkRocketRecipe.class::cast).findFirst().orElseThrow();
        long[] expected={74,138,202};
        for(int flight=1;flight<=3;flight++){
            var ingredients=new ArrayList<ItemStack>();ingredients.add(new ItemStack(Items.PAPER));
            for(int i=0;i<flight;i++)ingredients.add(new ItemStack(Items.GUNPOWDER));
            if(flight==2)ingredients.add(ItemStack.EMPTY);
            var grid=CraftingInput.of(2,flight==1?1:2,ingredients);
            h.assertTrue(recipe.matches(grid,h.getLevel()),"native crafting matches duration "+flight);
            var crafted=recipe.assemble(grid,server.registryAccess());
            h.assertTrue(crafted.getCount()==3&&FireworkPrices.flight(crafted)==flight,"native recipe produces duration "+flight);
            var row=rockets.get(flight-1);var amount=n(expected[flight-1]);
            h.assertTrue(FireworkPrices.flight(row.stack())==flight&&row.cents().equals(amount),"catalogue duration "+flight+" got "+row);
            for(var quote:List.of(LaptopCatalog.shopOffer(server,crafted),LaptopCatalog.saleOffer(server,crafted),LaptopCatalog.marketOffer(server,crafted)))
                h.assertTrue(LaptopCatalog.samePurchasedOffer(row,quote),"matching sale/market/purchase authoritative quote "+flight);
            h.assertTrue(ShopSaleQuote.unit(row.cents(),row.stack().getCount()).equals(amount),"sale unit exact");
            h.assertTrue(ItemStack.isSameItemSameComponents(crafted,row.stack()),"purchased item exact native components");
            h.assertTrue(!ShopSaleEligibility.matches(crafted,FireworkPrices.rocket(flight%3+1)),"cannot sell at another flight price");
            var cfg=new MarketCardData(false,"minecraft:firework_rocket",8,true,true,flight);
            h.assertTrue(cfg.equals(MarketCardData.read(cfg.encode())),"market card flight round-trip");
        }
        var invalid=FireworkPrices.rocket(1);invalid.set(DataComponents.FIREWORKS,new Fireworks(0,List.of()));
        h.assertTrue(LaptopCatalog.saleOffer(server,invalid)==null&&LaptopCatalog.shopOffer(server,invalid)==null,"invalid flight not valued");
        h.succeed();
    }
}
