package com.sss.cryptoeconomy;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

/** Shapeless laptop dyeing and gilding, preserving the original item's data. */
final class LaptopDyeRecipe extends CustomRecipe {
    private record Inputs(ItemStack laptop,List<DyeItem> dyes,boolean gold) {}
    LaptopDyeRecipe(ResourceLocation id,CraftingBookCategory category){super(id,category);}
    private Inputs inputs(CraftingContainer inv){
        ItemStack laptop=ItemStack.EMPTY;
        var dyes=new ArrayList<DyeItem>();
        boolean gold=false;
        for(int i=0;i<inv.getContainerSize();i++){
            ItemStack stack=inv.getItem(i);
            if(stack.isEmpty())continue;
            if(stack.is(CryptoEconomy.LAPTOP.get())){
                if(!laptop.isEmpty())return null;
                laptop=stack;
            }else if(stack.is(Items.GOLD_NUGGET)){
                if(gold)return null;
                gold=true;
            }else if(stack.getItem() instanceof DyeItem dye){
                dyes.add(dye);
            }else return null;
        }
        if(laptop.isEmpty())return null;
        if(gold)return dyes.isEmpty()&&!LaptopFinish.goldFromItem(laptop)?new Inputs(laptop,dyes,true):null;
        return dyes.isEmpty()?null:new Inputs(laptop,dyes,false);
    }
    @Override public boolean matches(CraftingContainer inv,Level level){return inputs(inv)!=null;}
    @Override public ItemStack assemble(CraftingContainer inv,RegistryAccess access){
        var input=inputs(inv);
        if(input==null)return ItemStack.EMPTY;
        return input.gold()?LaptopFinish.goldCopy(input.laptop()):LaptopFinish.dyedCopy(input.laptop(),input.dyes());
    }
    @Override public boolean canCraftInDimensions(int w,int h){return w*h>=2;}
    @Override public RecipeSerializer<?> getSerializer(){return CryptoEconomy.LAPTOP_DYE.get();}
}