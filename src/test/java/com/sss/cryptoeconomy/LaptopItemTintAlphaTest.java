package com.sss.cryptoeconomy;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.world.level.block.entity.BlockEntityTypes;

/** Actual 26.3 item tint codec and opaque factory, gold, painted and animated RGB semantics. */
public final class LaptopItemTintAlphaTest {
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    private static void color(int argb,int rgb,String label){check(ARGB.alpha(argb)==255,label+" is transparent");check((argb&0xffffff)==(rgb&0xffffff),label+" changed established RGB");}
    private static LaptopFinishColors.FinishTint tint(int index,boolean component){var json=new JsonObject();json.addProperty("index",index);json.addProperty("component",component);return LaptopFinishColors.FinishTint.CODEC.codec().parse(JsonOps.INSTANCE,json).getOrThrow();}
    public static void main(String[] args)throws Exception{
        SharedConstants.tryDetectVersion();
        PortVanillaFixtures.prepareOfflineLoader();Bootstrap.bootStrap();
        for(int index=0;index<=26;index++)color(tint(index,true).calculate(new ItemStack(Items.STONE),null,null),LaptopFinishColors.tint(LaptopFinish.UNDYED,index),"component "+index);
        for(int dye:new int[]{-1,0x1d1d21,0x3ab3da,0xf9fffe})for(boolean gold:new boolean[]{false,true}){
            var stack=new ItemStack(Items.STONE);var tag=new CompoundTag();tag.putInt("LidDye",dye);tag.putBoolean("GoldFinish",gold);
            stack.set(DataComponents.BLOCK_ENTITY_DATA,TypedEntityData.of(BlockEntityTypes.CHEST,tag));
            for(int index=0;index<=26;index++)color(tint(index,false).calculate(stack,null,null),LaptopFinishColors.tint(gold?-1:dye,gold,index),"laptop "+index);
            for(int index=1000;index<1360;index++)check(ARGB.alpha(LaptopFinishColors.laptopItemTint(stack,index))==255,"RGB key tint alpha");
        }
        System.out.println("26.3 item tint codecs: opaque factory, gold, painted, component and RGB keys; unchanged palette.");
    }
}
