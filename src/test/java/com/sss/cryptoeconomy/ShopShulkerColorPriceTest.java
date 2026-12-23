package com.sss.cryptoeconomy;

import java.math.BigInteger;
import java.util.HashSet;
import net.minecraft.SharedConstants;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.ArmorDyeRecipe;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.ShulkerBoxColoring;

public final class ShopShulkerColorPriceTest {
    public static void main(String[] args) throws ReflectiveOperationException {
        SharedConstants.tryDetectVersion();
        // This plain-JVM test needs vanilla registries, not Forge networking or a running game.
        // Set the guard that Bootstrap.bootStrap() sets before creating those registries;
        // the complete bootstrap also starts Forge's event bus, which requires ModLauncher.
        var bootstrapGuard = Bootstrap.class.getDeclaredField("isBootstrapped");
        bootstrapGuard.setAccessible(true);
        bootstrapGuard.setBoolean(null, true);
        PortVanillaFixtures.prepareOfflineLoader();
        BuiltInRegistries.bootStrap();
        var recipe = new ShulkerBoxColoring(CraftingBookCategory.MISC);
        check(ShulkerColorPriceRecipes.forRecipe(null).isEmpty(), "no registered coloring recipe");
        check(ShulkerColorPriceRecipes.forRecipe(new ArmorDyeRecipe(CraftingBookCategory.MISC)).isEmpty(),
                "leather color NBT is not a separate shop item");
        var rules = ShulkerColorPriceRecipes.forRecipe(recipe);
        var outputs = new HashSet<Item>();
        check(rules.size() == 16, "all sixteen colors");
        for (var rule : rules) {
            check(outputs.add(rule.output()), "no duplicate output");
            check(rule.base() == Items.SHULKER_BOX, "no colored-box repricing cycle");
            check(rule.dye() instanceof DyeItem, "cost includes real dye");
            var color = ((DyeItem) rule.dye()).getDyeColor();
            var id = BuiltInRegistries.ITEM.getKey(rule.output());
            check(id.equals(ResourceLocation.tryParse("minecraft:" + color.getName() + "_shulker_box")),
                    "item ID matches its dye color");
            var bare = assembled(recipe, new ItemStack(rule.base()), rule.dye());
            check(bare.is(rule.output()) && bare.getCount() == 1 && ItemStack.isSameItemSameComponents(bare,new ItemStack(rule.output())), "actual plain recipe output");
            var full = new ItemStack(rule.base());
            full.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(java.util.List.of(new ItemStack(Items.DIAMOND, 3))));
            var tagged = assembled(recipe, full, rule.dye());
            check(tagged.get(DataComponents.CONTAINER)!=null && !ItemStack.isSameItemSameComponents(tagged, bare),
                    "the existing exact-stack shop matcher cannot sell a tagged box as bare");
        }
        check(rules.stream().filter(rule -> rule.dye() == DyeItem.byColor(DyeColor.GREEN)).count() == 1,
                "green output uses green dye uniquely");
        var base = RecipePrices.Fraction.whole(BigInteger.valueOf(4096));
        var dye = RecipePrices.outputPrice(RecipePrices.Fraction.whole(BigInteger.valueOf(8)), 1, 2);
        check(RecipePrices.outputPrice(base.add(dye), 1, 0).cents().equals(BigInteger.valueOf(4106)),
                "green dye includes its own smelting surcharge; recoloring is ordinary crafting");
        System.out.println("16 loaded-recipe shulker color formulas, exact stack matching and price checks passed.");
    }

    private static ItemStack assembled(ShulkerBoxColoring recipe, ItemStack base, Item dye) {
        var grid = NonNullList.withSize(4, ItemStack.EMPTY);
        grid.set(0, base);
        grid.set(1, new ItemStack(dye));
        return recipe.assemble(CraftingInput.of(2, 2, grid), PortVanillaFixtures.lookup());
    }

    private static void check(boolean pass, String detail) {
        if (!pass) throw new AssertionError(detail);
    }
}
