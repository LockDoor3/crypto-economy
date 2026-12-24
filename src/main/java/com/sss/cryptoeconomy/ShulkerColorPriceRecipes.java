package com.sss.cryptoeconomy;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.TransmuteRecipe;

/** Plain-stack subset of the actual per-color vanilla 26.3 shulker transmute recipes. */
final class ShulkerColorPriceRecipes {
    private ShulkerColorPriceRecipes() {}

    record Coloring(Item output, Item base, Item dye) {}

    static List<Coloring> forRecipe(Recipe<?> recipe) {
        if (!(recipe instanceof TransmuteRecipe transmute) || !recipe.group().equals("shulker_box_dye")) return List.of();
        var result = new ArrayList<Coloring>();
        for (DyeColor color : DyeColor.values()) {
            Item output = Items.DYED_SHULKER_BOX.pick(color), dye = Items.DYE.pick(color);
            var grid = CraftingInput.of(2, 1, List.of(new ItemStack(Items.SHULKER_BOX), new ItemStack(dye)));
            if (!transmute.matches(grid, null)) continue; // vanilla recipe ignores level
            var crafted = transmute.assemble(grid);
            if (crafted.is(output) && crafted.getCount() == 1 && ItemStack.isSameItemSameComponents(crafted, new ItemStack(output)))
                result.add(new Coloring(output, Items.SHULKER_BOX, dye));
        }
        return List.copyOf(result);
    }
}
