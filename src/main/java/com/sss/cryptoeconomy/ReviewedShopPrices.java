package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.RecipePrices.Fraction;
import com.sss.cryptoeconomy.RecipePrices.Price;
import java.math.BigInteger;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.WeatheringCopperCollection;

/** Reviewed default price rules for native 26.3, including wood. All 15 vanilla weathering families
 * include their ordinary and waxed stages; unrelated previously unpriced items stay untouched. */
final class ReviewedShopPrices {
    private static final BigInteger SNOW_CONTENT=BigInteger.valueOf(4);
    private ReviewedShopPrices(){}

    // The native 26.3 #logs tag contains these ten overworld and two Nether families.
    // Keep an explicit vanilla list so datapack/mod tags cannot silently reprice unrelated items.
    private static final Set<String> OVERWORLD_WOOD=Set.of("oak","spruce","birch","jungle","acacia","dark_oak",
            "mangrove","cherry","pale_oak","poplar");
    private static final Set<String> NETHER_WOOD=Set.of("crimson","warped");
    private static final BigInteger LOG_UNIT=BigInteger.valueOf(16),PLANK_UNIT=BigInteger.valueOf(4);

    static BigInteger woodUnit(String path){
        if(path==null)return null;
        for(String family:OVERWORLD_WOOD){
            if(path.equals(family+"_log")||path.equals("stripped_"+family+"_log")
                    ||path.equals(family+"_wood")||path.equals("stripped_"+family+"_wood"))return LOG_UNIT;
            if(path.equals(family+"_planks"))return PLANK_UNIT;
        }
        for(String family:NETHER_WOOD){
            if(path.equals(family+"_stem")||path.equals("stripped_"+family+"_stem")
                    ||path.equals(family+"_hyphae")||path.equals("stripped_"+family+"_hyphae"))return LOG_UNIT;
            if(path.equals(family+"_planks"))return PLANK_UNIT;
        }
        return null;
    }

    static boolean woodRoot(Item item){
        var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
        return id!=null&&id.getNamespace().equals("minecraft")&&LOG_UNIT.equals(woodUnit(id.getPath()));
    }

    /** Apply current reviewed roots on top of the immutable 1.21.1 comparison data
     * BEFORE resolving recipes, so every ingredient alternative sees the new price.
     * Four logs can craft three woods, but free axe stripping cannot raise the price. */
    static void applyWoodDefaults(Map<Item,Price> prices){
        for(Item item:net.minecraft.core.registries.BuiltInRegistries.ITEM){
            var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
            if(id==null||!id.getNamespace().equals("minecraft")||ShopPriceEligibility.unpricedItem(item))continue;
            BigInteger unit=woodUnit(id.getPath());
            if(unit!=null)prices.put(item,new Price(Fraction.whole(unit),Set.of()));
        }
    }

    static List<WeatheringCopperCollection<Item>> copperFamilies(){
        // Match the native WeatheringCopper progression and waxed recipes; no name guessing.
        return List.of(Items.COPPER_BLOCK,Items.CUT_COPPER,Items.CHISELED_COPPER,Items.CUT_COPPER_SLAB,
                Items.CUT_COPPER_STAIRS,Items.COPPER_DOOR,Items.COPPER_TRAPDOOR,Items.COPPER_BARS,
                Items.COPPER_GRATE,Items.COPPER_BULB,Items.COPPER_LANTERN,Items.COPPER_CHEST,
                Items.COPPER_GOLEM_STATUE,Items.LIGHTNING_ROD,Items.COPPER_CHAIN);
    }

    private static List<Item> members(WeatheringCopperCollection.ByState<Item> states){
        return List.of(states.unaffected(),states.exposed(),states.weathered(),states.oxidized());
    }

    static Set<Item> copperItems(){
        var result=new HashSet<Item>();
        for(var f:copperFamilies())result.addAll(f.asList());
        return Set.copyOf(result);
    }

    /** A cheaper staged recipe must cap every other stage: an axe can remove oxidation
     * for free. Preserve the waxed price separately unless it would cost less than the
     * equivalent unwaxed item (wax can also be scraped off). */
    static boolean normalizeCopper(Map<Item,Price> prices,Set<Item> nonPublic){
        boolean changed=false;
        for(var family:copperFamilies()){
            var plain=members(family.weathering());
            var waxed=members(family.waxed());
            BigInteger plainCap=cap(plain,prices,nonPublic);
            BigInteger waxedCap=cap(waxed,prices,nonPublic);
            if(plainCap!=null&&waxedCap!=null)plainCap=plainCap.min(waxedCap);
            // The full copper block is reversible into nine ingots, including waxed
            // copper. Never lower that compression price below the fixed anchor.
            if(family==Items.COPPER_BLOCK){
                var ingot=prices.get(Items.COPPER_INGOT);
                if(ingot!=null){
                    BigInteger reverse=ingot.value().cents().multiply(BigInteger.valueOf(9));
                    if(plainCap!=null&&plainCap.compareTo(reverse)<0)plainCap=BigInteger.ZERO;
                    if(waxedCap!=null&&waxedCap.compareTo(reverse)<0)waxedCap=BigInteger.ZERO;
                }
            }
            changed|=publish(plain,plainCap,prices,nonPublic);
            changed|=publish(waxed,waxedCap,prices,nonPublic);
        }
        return changed;
    }

    private static BigInteger cap(List<Item> members,Map<Item,Price> prices,Set<Item> nonPublic){
        // An unpriced base is not permission to invent a new price from another family.
        var base=prices.get(members.getFirst());
        if(base==null)return null;
        BigInteger limit=base.value().cents();
        for(Item item:members){
            if(nonPublic.contains(item))return BigInteger.ZERO;
            var price=prices.get(item);
            if(price!=null)limit=limit.min(price.value().cents());
        }
        return limit;
    }

    private static boolean publish(List<Item> members,BigInteger limit,Map<Item,Price> prices,Set<Item> nonPublic){
        if(limit==null)return false;
        if(!ShopPriceLimits.valid(limit))return nonPublic.addAll(members);
        var value=Fraction.whole(limit);
        boolean changed=false;
        for(Item item:members){
            var original=prices.get(item);
            if(original==null||!original.value().equals(value)){
                // This is a reviewed price cap, not one particular recipe's ancestry.
                prices.put(item,new Price(value,Set.of()));
                changed=true;
            }
        }
        return changed;
    }

    /** Exact whole cents only. A non-divisible custom bundle cannot safely imply a unit price. */
    static BigInteger powderSnowCents(BigInteger bucketCents,int count){
        if(!ShopPriceLimits.valid(bucketCents)||count<1)return null;
        var unit=bucketCents.divideAndRemainder(BigInteger.valueOf(count));
        if(unit[1].signum()!=0||unit[0].signum()<=0)return null;
        var total=unit[0].add(SNOW_CONTENT);
        return ShopPriceLimits.valid(total)?total:null;
    }
}
