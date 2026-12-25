package com.sss.cryptoeconomy;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Default filled-container valuation shared with native recipe remainder accounting. */
final class ReviewedBucketPrices {
    static final long SNOW_CONTENT_CENTS=4,LAVA_CONTENT_CENTS=32,MILK_CONTENT_CENTS=1;
    private ReviewedBucketPrices(){}

    static List<Item> filledBuckets(){
        return List.of(Items.POWDER_SNOW_BUCKET,Items.LAVA_BUCKET,Items.MILK_BUCKET);
    }
    static boolean hasDerivedPrice(Item item){
        return item==Items.POWDER_SNOW_BUCKET||item==Items.LAVA_BUCKET||item==Items.MILK_BUCKET;
    }
    static BigInteger filledBucketCents(Item item,BigInteger bucketCents,int count){
        if(item==Items.POWDER_SNOW_BUCKET)return contents(bucketCents,count,SNOW_CONTENT_CENTS);
        if(item==Items.LAVA_BUCKET)return contents(bucketCents,count,LAVA_CONTENT_CENTS);
        if(item==Items.MILK_BUCKET)return contents(bucketCents,count,MILK_CONTENT_CENTS);
        return null;
    }
    /** Preserve any pre-existing lava price from an installed modpack's recipe graph.
     * With no such price, use the historical priced lava content and return that provenance. */
    static boolean addDefaults(Map<Item,BigInteger> catalogue){
        boolean hasNativeLava=catalogue.containsKey(Items.LAVA_BUCKET);
        var bucket=catalogue.get(Items.BUCKET);
        for(Item filled:filledBuckets()){
            if(filled==Items.LAVA_BUCKET&&hasNativeLava)continue;
            var cents=filledBucketCents(filled,bucket,1);
            if(cents==null)catalogue.remove(filled);
            else catalogue.put(filled,cents);
        }
        return hasNativeLava;
    }
    /** Whole cents only: a fractional custom bundle cannot imply a unit price. */
    static BigInteger contents(BigInteger bucketCents,int count,long content){
        if(!ShopPriceLimits.valid(bucketCents)||count<1||content<0)return null;
        var unit=bucketCents.divideAndRemainder(BigInteger.valueOf(count));
        if(unit[1].signum()!=0||unit[0].signum()<=0)return null;
        var total=unit[0].add(BigInteger.valueOf(content));
        return ShopPriceLimits.valid(total)?total:null;
    }
}
