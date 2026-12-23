package com.sss.mining;

import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;

final class ModuleRecipe extends CustomRecipe {
    ModuleRecipe(ResourceLocation id,CraftingBookCategory category){super(id,category);}
    @Override public boolean matches(CraftingContainer inv,Level level){return validInputs(inv);}
    private static boolean validInputs(CraftingContainer inv){
        int count=0;
        var cmp=ForgeRegistries.ITEMS.getValue(Mining.id("cmp_170hx"));
        for(int i=0;i<inv.getContainerSize();i++){
            ItemStack s=inv.getItem(i);
            if(s.isEmpty())continue;
            if(s.getItem()!=cmp || !Gpu.validWear(s))return false;
            count++;
        }
        return count==3;
    }
    @Override public ItemStack assemble(CraftingContainer inv,RegistryAccess access){
        if(!validInputs(inv))return ItemStack.EMPTY;
        long quotient=0,rem=0;
        for(int i=0;i<inv.getContainerSize();i++){
            long wear=Gpu.wear(inv.getItem(i));quotient+=wear/3;rem+=wear%3;
        }
        long wear=quotient+rem/3+(rem%3==0?0:1);
        ItemStack result=new ItemStack(Mining.MODULE.get());
        if(wear>0)result.getOrCreateTag().putLong("Work",wear);
        return result;
    }
    @Override public ItemStack getResultItem(RegistryAccess access){return new ItemStack(Mining.MODULE.get());}
    @Override public boolean canCraftInDimensions(int w,int h){return w*h>=3;}
    @Override public RecipeSerializer<?> getSerializer(){return Mining.MODULE_RECIPE.get();}
}
