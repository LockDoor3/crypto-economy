package com.sss.cryptoeconomy;

import java.math.BigInteger;
import java.util.HashSet;
import net.minecraft.SharedConstants;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.TransmuteRecipe;
import net.minecraft.world.item.crafting.TransmuteResult;

public final class ShopShulkerColorPriceTest {
    public static void main(String[] args) throws ReflectiveOperationException {
        PortVanillaFixtures.ensureBootstrapped();
        check(ShulkerColorPriceRecipes.forRecipe(null).isEmpty(), "no registered coloring recipe");
        check(ShulkerColorPriceRecipes.forRecipe(recipe(DyeColor.GREEN, "other_transmute")).isEmpty(), "unrelated dynamic recipe is not a coloring price formula");
        var outputs = new HashSet<Item>();
        for (DyeColor color : DyeColor.values()) {
            var recipe=recipe(color,"shulker_box_dye");
            var rules=ShulkerColorPriceRecipes.forRecipe(recipe);
            check(rules.size()==1,"one plain formula for each native per-color recipe");
            var rule=rules.getFirst();
            check(outputs.add(rule.output()), "no duplicate output");
            check(rule.base() == Items.SHULKER_BOX, "no colored-box repricing cycle");
            check(rule.dye()==Items.DYE.pick(color), "cost includes exact dye");
            var id = BuiltInRegistries.ITEM.getKey(rule.output());
            check(id.equals(Identifier.tryParse("minecraft:" + color.getName() + "_shulker_box")), "item ID matches its dye color");
            var bare=assembled(recipe,new ItemStack(rule.base()),rule.dye());
            check(bare.is(rule.output()) && bare.getCount()==1 && ItemStack.isSameItemSameComponents(bare,new ItemStack(rule.output())),"actual plain recipe output");
            var full=new ItemStack(rule.base());
            full.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(java.util.List.of(new ItemStack(Items.DIAMOND,3))));
            var tagged=assembled(recipe,full,rule.dye());
            check(tagged.get(DataComponents.CONTAINER)!=null && !ItemStack.isSameItemSameComponents(tagged,bare),"tagged storage cannot sell as bare");
        }
        check(outputs.size()==16,"all sixteen colors");
        var base=RecipePrices.Fraction.whole(BigInteger.valueOf(4096));
        var dye=RecipePrices.outputPrice(RecipePrices.Fraction.whole(BigInteger.valueOf(8)),1,2);
        check(RecipePrices.outputPrice(base.add(dye),1,0).cents().equals(BigInteger.valueOf(4106)),"ordinary crafting has no smelting surcharge");
        System.out.println("16 native 26.3 transmute shulker formulas, exact stack matching and price checks passed.");
    }

    private static TransmuteRecipe recipe(DyeColor color,String group) {
        return new TransmuteRecipe(new Recipe.CommonInfo(true),new CraftingRecipe.CraftingBookInfo(CraftingBookCategory.MISC,group),
                Ingredient.of(Items.SHULKER_BOX),Ingredient.of(Items.DYE.pick(color)),TransmuteRecipe.DEFAULT_MATERIAL_COUNT,
                new TransmuteResult(Items.DYED_SHULKER_BOX.pick(color)),false);
    }
    private static ItemStack assembled(TransmuteRecipe recipe, ItemStack base, Item dye) {
        var grid=NonNullList.withSize(4,ItemStack.EMPTY);
        grid.set(0,base);grid.set(1,new ItemStack(dye));
        return recipe.assemble(CraftingInput.of(2,2,grid));
    }
    private static void check(boolean pass,String detail){if(!pass)throw new AssertionError(detail);}
}
