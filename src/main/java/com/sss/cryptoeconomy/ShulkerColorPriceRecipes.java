package com.sss.cryptoeconomy;

import java.util.Arrays;
import java.util.List;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShulkerBoxColoring;
import net.minecraft.world.level.block.ShulkerBoxBlock;

/** A static price formula for the plain-stack subset of the loaded special vanilla recipe. */
final class ShulkerColorPriceRecipes {
    private ShulkerColorPriceRecipes() {}

    record Coloring(Item output, Item base, Item dye) {}

    static List<Coloring> forRecipe(Recipe<?> recipe) {
        if (recipe == null || recipe.getClass() != ShulkerBoxColoring.class) return List.of();
        // Vanilla can also recolor dyed boxes and copy their NBT. Neither is needed to price
        // a new, empty box: use only the ordinary box and the exact dye for this output.
        return Arrays.stream(DyeColor.values())
                .map(color -> new Coloring(ShulkerBoxBlock.getBlockByColor(color).asItem(),
                        Items.SHULKER_BOX, DyeItem.byColor(color)))
                .toList();
    }
}
