package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.RecipePrices.Choice;
import com.sss.cryptoeconomy.RecipePrices.Formula;
import com.sss.cryptoeconomy.RecipePrices.Fraction;
import com.sss.cryptoeconomy.RecipePrices.Price;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;

public final class ShopCraftingRemainderPriceTest {
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        var initialized=Bootstrap.class.getDeclaredField("isBootstrapped");
        initialized.setAccessible(true);
        initialized.setBoolean(null,true);
        PortVanillaFixtures.prepareOfflineLoader();
        BuiltInRegistries.bootStrap();

        var lava=RecipePrices.standardCraftingChoice(new ItemStack(Items.LAVA_BUCKET));
        var water=RecipePrices.standardCraftingChoice(new ItemStack(Items.WATER_BUCKET));
        var milk=RecipePrices.standardCraftingChoice(new ItemStack(Items.MILK_BUCKET));
        check(lava.fixedContentCents()==32&&water.fixedContentCents()==1&&milk.fixedContentCents()==1,
                "vanilla remaining-item hook returns an empty bucket");
        var vanilla=new HashMap<Item,BigInteger>();vanilla.put(Items.BUCKET,BigInteger.valueOf(768));
        check(!ReviewedBucketPrices.addDefaults(vanilla)
                &&BigInteger.valueOf(800).equals(vanilla.get(Items.LAVA_BUCKET))
                &&BigInteger.valueOf(769).equals(vanilla.get(Items.MILK_BUCKET))
                &&BigInteger.valueOf(772).equals(vanilla.get(Items.POWDER_SNOW_BUCKET)),
                "native unpriced containers get authorized content-only default premiums");
        var pack=new HashMap<Item,BigInteger>();pack.put(Items.BUCKET,BigInteger.valueOf(768));
        pack.put(Items.LAVA_BUCKET,BigInteger.valueOf(832));
        check(ReviewedBucketPrices.addDefaults(pack)&&BigInteger.valueOf(832).equals(pack.get(Items.LAVA_BUCKET)),
                "established modpack lava conversion stays authoritative");
        check(ReviewedBucketPrices.filledBucketCents(Items.MILK_BUCKET,BigInteger.valueOf(1000),1).equals(BigInteger.valueOf(1001))
                &&ReviewedBucketPrices.filledBucketCents(Items.LAVA_BUCKET,BigInteger.valueOf(1000),1).equals(BigInteger.valueOf(1032))
                &&ReviewedBucketPrices.filledBucketCents(Items.MILK_BUCKET,BigInteger.valueOf(1537),2)==null
                &&ReviewedBucketPrices.filledBucketCents(Items.LAVA_BUCKET,ShopPriceLimits.MAX_CENTS,1)==null,
                "authoritative empty bucket, exact bundles and bounds");
        var sugar=List.of(Choice.consumed(Items.SUGAR));
        var wheat=List.of(Choice.consumed(Items.WHEAT));
        var egg=List.of(Choice.consumed(Items.EGG));
        var onlyMilk=List.of(milk);
        var cake=new Formula(Items.CAKE,1,List.of(onlyMilk,onlyMilk,onlyMilk,sugar,egg,sugar,wheat,wheat,wheat),0);
        var cakeResult=resolve(Map.of(Items.SUGAR,15L,Items.WHEAT,24L,Items.EGG,32L),List.of(cake));
        check(cents(cakeResult,Items.CAKE)==137,"cake charges the milk, not returned buckets");
        check(RecipePrices.craftingChoice(new ItemStack(Items.MILK_BUCKET),ItemStack.EMPTY).dependsOnInput(),
                "milk with no returned empty bucket does not receive a content-only credit");
        check(RecipePrices.craftingChoice(new ItemStack(Items.LAVA_BUCKET),ItemStack.EMPTY).dependsOnInput(),
                "a lava bucket with no returned empty bucket is not charged just for lava");
        var coals=java.util.Arrays.stream(Ingredient.of(Items.COAL,Items.CHARCOAL).getItems())
                .map(RecipePrices::standardCraftingChoice).toList();
        var clay=List.of(Choice.consumed(Items.CLAY_BALL));
        // Shape of the Powah lava recipe, with vanilla Brick standing in for the mod's output in this isolated JVM.
        var paste=new Formula(Items.BRICK,24,List.of(coals,coals,coals,clay,clay,List.of(lava)),0);
        var pastePrice=resolve(Map.of(Items.COAL,128L,Items.CHARCOAL,12L,Items.CLAY_BALL,16L),List.of(paste));
        check(cents(pastePrice,Items.BRICK)==4,"24 outputs: (3*12 + 2*16 + 32)/24, floored");

        var tool=new ItemStack(Items.SHEARS);
        var worn=tool.copy();
        worn.setDamageValue(1);
        var noWear=RecipePrices.craftingChoice(tool,tool.copy());
        var wears=RecipePrices.craftingChoice(tool,worn);
        var consumed=RecipePrices.standardCraftingChoice(tool);
        var changed=worn.copy();
        PortVanillaFixtures.custom(changed,tag->tag.putString("fixture_variant","not a normal tool"));
        check(noWear.used()==0&&!noWear.dependsOnInput()&&wears.used()==1&&wears.total()==tool.getMaxDamage(),
                "unchanged tool is free, a worn tool pays exactly one durability fraction");
        check(consumed.used()==1&&consumed.total()==1&&RecipePrices.craftingChoice(tool,changed).total()==1,
                "consumed and tagged/ambiguous tools don't get speculative credits");
        long toolPrice=2L*tool.getMaxDamage();
        var tools=resolve(Map.of(Items.SHEARS,toolPrice,Items.CLAY_BALL,16L,Items.COAL,5L),List.of(
                new Formula(Items.BRICK,1,List.of(clay,List.of(noWear)),0),
                new Formula(Items.GOLD_NUGGET,1,List.of(clay,List.of(wears,Choice.consumed(Items.COAL))),0),
                new Formula(Items.COPPER_BLOCK,1,List.of(clay,List.of(consumed)),0),
                new Formula(Items.STICK,1,List.of(List.of(noWear)),0)));
        check(cents(tools,Items.BRICK)==16&&cents(tools,Items.GOLD_NUGGET)==18
                &&cents(tools,Items.COPPER_BLOCK)==16+toolPrice&&!tools.containsKey(Items.STICK),
                "three tool cases and no zero-price outputs");

        var honey=new ItemStack(Items.HONEY_BOTTLE);
        var returnsGlass=RecipePrices.standardCraftingChoice(honey);
        var returnsTwo=RecipePrices.craftingChoice(honey,new ItemStack(Items.GLASS_BOTTLE,2));
        check(returnsGlass.returned()==Items.GLASS_BOTTLE&&returnsGlass.returnedCount()==1,"real glass-bottle remainder");
        var bottles=resolve(Map.of(Items.HONEY_BOTTLE,50L,Items.GLASS,36L,Items.COAL,10L),List.of(
                one(Items.GLASS_BOTTLE,3,Choice.consumed(Items.GLASS)),
                one(Items.SUGAR,1,returnsGlass),one(Items.RED_DYE,1,returnsTwo),
                new Formula(Items.BLUE_DYE,1,List.of(List.of(Choice.consumed(Items.COAL),returnsGlass)),0)));
        check(cents(bottles,Items.GLASS_BOTTLE)==12&&cents(bottles,Items.SUGAR)==38
                &&cents(bottles,Items.RED_DYE)==26&&cents(bottles,Items.BLUE_DYE)==10,
                "stable derived returns, actual return count and cheapest independent slot alternative");
        var excessive=resolve(Map.of(Items.HONEY_BOTTLE,10L,Items.GLASS_BOTTLE,12L),
                List.of(one(Items.SUGAR,1,returnsGlass)));
        check(cents(excessive,Items.SUGAR)==10,"nonpositive net from a different item does not make the slot free");

        var uncertainBottle=RecipePrices.craftingChoice(new ItemStack(Items.POTION),new ItemStack(Items.BOWL));
        var variable=List.of(one(Items.SUGAR,1,returnsGlass),one(Items.GLASS_BOTTLE,1,uncertainBottle));
        var variableSeeds=Map.of(Items.HONEY_BOTTLE,110L,Items.POTION,100L,Items.BOWL,90L);
        for(boolean reverse:new boolean[]{false,true}){
            var order=new ArrayList<>(variable);
            if(reverse)java.util.Collections.reverse(order);
            var evaluated=resolve(variableSeeds,order);
            check(cents(evaluated,Items.GLASS_BOTTLE)==10&&cents(evaluated,Items.SUGAR)==110,
                    "never lock in a discount using a return value that could later drop");
        }
        var recursive=resolve(Map.of(Items.HONEY_BOTTLE,50L,Items.CLAY_BALL,16L),List.of(
                one(Items.SUGAR,1,returnsGlass),one(Items.GLASS_BOTTLE,1,Choice.consumed(Items.SUGAR)),
                one(Items.CLAY_BALL,9,Choice.consumed(Items.SUGAR))));
        check(cents(recursive,Items.SUGAR)==50&&cents(recursive,Items.CLAY_BALL)==16,
                "returned prices can't depend on their own result and fixed seed values cannot change");
        checkBoundedRelaxation(returnsGlass);
        checkModpackSubCentRecipe();
        checkEcoFluidUnitFixture();
        System.out.println("Crafting remainders: real bucket and bottle returns, per-alternative tools, stable net prices and cycle protection passed.");
    }

    /** Reproduce the inspected Eco recipes using the production solver; not a claim about a live server override. */
    private static void checkEcoFluidUnitFixture() throws Exception {
        var path="/data/crypto_economy/shop_seed_prices.json";
        var stream=java.util.Objects.requireNonNull(ShopCraftingRemainderPriceTest.class.getResourceAsStream(path));
        com.google.gson.JsonObject seeds;
        try(var r=new java.io.InputStreamReader(stream,java.nio.charset.StandardCharsets.UTF_8)){
            seeds=com.google.gson.JsonParser.parseReader(r).getAsJsonObject();
        }
        var iron=List.of(Choice.consumed(Items.IRON_INGOT));
        var bucket=new Formula(Items.BUCKET,1,List.of(iron,iron,iron),0);
        // ProjectE's conversion has one empty bucket, redstone and an unchanged Volcanite Amulet.
        // An unchanged returned item of any identity is handled by the same Forge remainder branch.
        var returnedTool=new ItemStack(Items.SHEARS);
        var filled=new Formula(Items.LAVA_BUCKET,1,List.of(List.of(Choice.consumed(Items.BUCKET)),
                List.of(Choice.consumed(Items.REDSTONE)),List.of(RecipePrices.craftingChoice(returnedTool,returnedTool.copy()))),0);
        var p=RecipePrices.cataloguePrices(resolve(Map.of(Items.IRON_INGOT,seeds.get("minecraft:iron_ingot").getAsLong(),
                Items.REDSTONE,seeds.get("minecraft:redstone").getAsLong()),List.of(filled,bucket)));
        check(BigInteger.valueOf(768).equals(p.get(Items.BUCKET)) && BigInteger.valueOf(832).equals(p.get(Items.LAVA_BUCKET))
                && BigInteger.valueOf(64).equals(p.get(Items.LAVA_BUCKET).subtract(p.get(Items.BUCKET))),
                "Eco bucket and lava fixture using real seeds and production solver");
    }

    private static void checkModpackSubCentRecipe(){
        // A custom datapack output is not singled out by item ID. One input costs 5 cents
        // and yields 8 outputs. Two such outputs in a later recipe cost 1.25 cents.
        var prices=resolve(Map.of(Items.CLAY_BALL,5L),List.of(
                one(Items.STRING,8,Choice.consumed(Items.CLAY_BALL)),
                new Formula(Items.PAPER,1,List.of(List.of(Choice.consumed(Items.STRING)),
                        List.of(Choice.consumed(Items.STRING))),0),
                one(Items.STICK,5,Choice.consumed(Items.CLAY_BALL))));
        var published=RecipePrices.cataloguePrices(prices);
        check(!published.containsKey(Items.STRING),"a custom sub-cent output cannot become a shop offer");
        check(BigInteger.ONE.equals(published.get(Items.PAPER)),
                "later recipes still use the exact fractional material value");
        check(BigInteger.ONE.equals(published.get(Items.STICK)),"one-cent custom outputs remain offers");
    }

    private static void checkBoundedRelaxation(Choice returned){
        var trail=new ArrayList<Item>();
        for(var item:BuiltInRegistries.ITEM){
            if(item==Items.AIR||item==Items.SUGAR||item==Items.GLASS_BOTTLE||item==Items.HONEY_BOTTLE)continue;
            trail.add(item);
            if(trail.size()==67)break;
        }
        var formulas=new ArrayList<Formula>();
        for(int i=trail.size()-1;i>0;i--)formulas.add(one(trail.get(i),1,Choice.consumed(trail.get(i-1))));
        formulas.add(one(Items.SUGAR,1,returned));
        var limited=resolve(Map.of(trail.get(0),16L,Items.HONEY_BOTTLE,50L,Items.GLASS_BOTTLE,12L),formulas);
        check(!limited.containsKey(trail.get(trail.size()-1))&&cents(limited,Items.SUGAR)==50,
                "a solver that hit its pass limit must not apply credits against unfinished base prices");
    }

    private static Formula one(Item result,int count,Choice slot){return new Formula(result,count,List.of(List.of(slot)),0);}
    private static Map<Item,Price> resolve(Map<Item,Long> seeds,List<Formula> formulas){
        var prices=new HashMap<Item,Price>();
        seeds.forEach((item,cents)->prices.put(item,new Price(Fraction.whole(BigInteger.valueOf(cents)),Set.of())));
        RecipePrices.resolveFormulas(formulas,prices);
        return prices;
    }
    private static long cents(Map<Item,Price> prices,Item item){return prices.get(item).value().cents().longValueExact();}
    private static void check(boolean pass,String detail){if(!pass)throw new AssertionError(detail);}
}
