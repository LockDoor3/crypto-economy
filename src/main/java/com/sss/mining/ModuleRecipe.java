package com.sss.mining;

import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.minecraft.core.registries.BuiltInRegistries;

final class ModuleRecipe extends CustomRecipe {
    ModuleRecipe(CraftingBookCategory category){super(category);}
    @Override public boolean matches(CraftingInput inv,Level level){return validInputs(inv);}
    private static boolean validInputs(CraftingInput inv){
        int count=0;
        var cmp=BuiltInRegistries.ITEM.get(Mining.id("cmp_170hx"));
        for(int i=0;i<inv.size();i++){
            ItemStack s=inv.getItem(i);
            if(s.isEmpty())continue;
            if(s.getItem()!=cmp || !Gpu.validWear(s))return false;
            count++;
        }
        return count==3;
    }
    @Override public ItemStack assemble(CraftingInput inv,HolderLookup.Provider access){
        if(!validInputs(inv))return ItemStack.EMPTY;
        long quotient=0,rem=0;
        for(int i=0;i<inv.size();i++){
            long wear=Gpu.wear(inv.getItem(i));quotient+=wear/3;rem+=wear%3;
        }
        long wear=quotient+rem/3+(rem%3==0?0:1);
        ItemStack result=new ItemStack(Mining.MODULE.get());
        if(wear>0)MiningStackData.update(result,t->t.putLong("Work",wear));
        return result;
    }
    @Override public ItemStack getResultItem(HolderLookup.Provider access){return new ItemStack(Mining.MODULE.get());}
    @Override public boolean canCraftInDimensions(int w,int h){return w*h>=3;}
    @Override public RecipeSerializer<?> getSerializer(){return Mining.MODULE_RECIPE.get();}
}
