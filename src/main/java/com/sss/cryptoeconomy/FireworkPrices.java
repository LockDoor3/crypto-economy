package com.sss.cryptoeconomy;

import java.math.BigInteger;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Fireworks;

/** Canonical plain rockets are priced by their actual flight-duration component. */
final class FireworkPrices {
    private FireworkPrices() {}
    record Key(Item item,int flight) {}
    static Key key(ItemStack stack){return new Key(stack.getItem(),stack.is(Items.FIREWORK_ROCKET)?flight(stack):0);}
    static int flight(ItemStack stack){
        var fireworks=stack.get(DataComponents.FIREWORKS);
        if(fireworks==null||!fireworks.explosions().isEmpty())return -1;
        int n=fireworks.flightDuration();
        return n>=1&&n<=3?n:-1;
    }
    static ItemStack rocket(int duration){
        var stack=new ItemStack(Items.FIREWORK_ROCKET);
        stack.set(DataComponents.FIREWORKS,new Fireworks(duration,List.of()));
        return stack;
    }
    static BigInteger cents(BigInteger paper,BigInteger powder,int duration){
        if(paper==null||powder==null||duration<1||duration>3)return null;
        var result=paper.add(powder.multiply(BigInteger.valueOf(duration))).divide(BigInteger.valueOf(3));
        return ShopPriceLimits.valid(result)?result:null;
    }
}
