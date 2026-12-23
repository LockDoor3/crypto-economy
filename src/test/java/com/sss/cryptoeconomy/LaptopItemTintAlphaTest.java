package com.sss.cryptoeconomy;

import net.minecraft.SharedConstants;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.color.item.ItemColors;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/** Real NeoForge item color registration and Minecraft 1.21.1 ARGB semantics without starting a client. */
public final class LaptopItemTintAlphaTest {
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    private static void color(int argb,int rgb,String label){
        check(FastColor.ARGB32.alpha(argb)==255,label+" is transparent");
        check((argb&0xffffff)==(rgb&0xffffff),label+" changed established RGB");
    }
    private static Item item(MappedRegistry<Item> reg,String name){
        return Registry.register(reg,ResourceLocation.fromNamespaceAndPath(CryptoEconomy.ID,name),new Item(new Item.Properties()));
    }
    public static void main(String[] args)throws Exception{
        SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);
        PortVanillaFixtures.prepareOfflineLoader();BuiltInRegistries.bootStrap();
        var reg=(MappedRegistry<Item>)BuiltInRegistries.ITEM;reg.unfreeze();
        Item laptop=item(reg,"laptop"),monitor=item(reg,"laptop_monitor"),keyboard=item(reg,"laptop_keyboard");
        ItemColors colors=new ItemColors();LaptopFinishColors.itemColors(new RegisterColorHandlersEvent.Item(colors,new BlockColors()));
        int[] indexes={0,1,2,3,4,5,16,17,18,19,20,21,22,23,24,25,26,-1};
        for(Item part:new Item[]{monitor,keyboard})for(int index:indexes)
            color(colors.getColor(new ItemStack(part),index),LaptopFinishColors.tint(LaptopFinish.UNDYED,index),"component "+index);
        for(int dye:new int[]{-1,0x1d1d21,0x3ab3da,0xf9fffe})for(boolean gold:new boolean[]{false,true}){
            var stack=new ItemStack(laptop);var tag=new CompoundTag();tag.putInt("LidDye",dye);tag.putBoolean("GoldFinish",gold);
            stack.set(DataComponents.BLOCK_ENTITY_DATA,CustomData.of(tag));
            for(int index:indexes)color(colors.getColor(stack,index),LaptopFinishColors.tint(gold?-1:dye,gold,index),"laptop "+index);
            for(int index=1000;index<1360;index++)check(FastColor.ARGB32.alpha(colors.getColor(stack,index))==255,"RGB key tint alpha");
        }
        System.out.println("Real NeoForge item tint handlers: opaque factory, gold, painted, component and RGB keys; unchanged palette.");
    }
}
