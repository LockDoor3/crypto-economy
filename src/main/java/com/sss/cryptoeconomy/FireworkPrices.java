package com.sss.cryptoeconomy;

import java.math.BigInteger;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Canonical plain rockets are priced by their native 1.20.1 Fireworks.Flight byte. */
final class FireworkPrices {
    private FireworkPrices() {}
    record Key(Item item,int flight) {}
    static Key key(ItemStack stack){return new Key(stack.getItem(),stack.is(Items.FIREWORK_ROCKET)?flight(stack):0);}
    static int flight(ItemStack stack){
        if(stack.isEmpty()||!stack.is(Items.FIREWORK_ROCKET))return -1;
        CompoundTag fireworks=stack.getTagElement("Fireworks");
        // The native recipe omits Explosions for plain rockets. Do not normalize
        // explosive payloads, malformed flight values, or extra nested metadata.
        if(fireworks==null||fireworks.size()!=1||!fireworks.contains("Flight",Tag.TAG_BYTE))return -1;
        int n=fireworks.getByte("Flight");
        return n>=1&&n<=3?n:-1;
    }
    static ItemStack rocket(int duration){
        if(duration<1||duration>3)throw new IllegalArgumentException("Invalid plain rocket duration");
        var stack=new ItemStack(Items.FIREWORK_ROCKET);
        stack.getOrCreateTagElement("Fireworks").putByte("Flight",(byte)duration);
        return stack;
    }
    static BigInteger cents(BigInteger paper,BigInteger powder,int duration){
        if(paper==null||powder==null||duration<1||duration>3)return null;
        var result=paper.add(powder.multiply(BigInteger.valueOf(duration))).divide(BigInteger.valueOf(3));
        return ShopPriceLimits.valid(result)?result:null;
    }
    static BigInteger quoteCents(BigInteger base,int bundle,BigInteger paper,BigInteger powder,int duration){
        if(!ShopPriceLimits.valid(base)||bundle<1||bundle>64||duration<1||duration>3)return null;
        if(duration==1)return base;
        var normal=cents(paper,powder,1);
        var variant=cents(paper,powder,duration);
        if(normal==null||variant==null)return null;
        var result=base.add(variant.subtract(normal).multiply(BigInteger.valueOf(bundle)));
        return ShopPriceLimits.valid(result)?result:null;
    }
}
