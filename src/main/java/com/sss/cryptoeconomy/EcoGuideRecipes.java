package com.sss.cryptoeconomy;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RecipesUpdatedEvent;
import net.minecraftforge.common.crafting.IShapedRecipe;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

/** Read-only, live recipe cards. Recipe data and tags come from the connected world, not a copied recipe list. */
@Mod.EventBusSubscriber(modid="crypto_economy", bus=Mod.EventBusSubscriber.Bus.FORGE, value=Dist.CLIENT)
public final class EcoGuideRecipes {
    private EcoGuideRecipes() {}

    private static final int SLOT = 18, PAD = 5, GRID_TOP = 15, ARROW_WIDTH = 24;
    private static final int SHEET = 0xffc6c6c6, HI = 0xffffffff, SHADOW = 0xff555555;
    private static final int SLOT_BG = 0xff8b8b8b, HOVER = 0xffb5b5b5, RIM = 0xff161616;
    private static final Logger LOG = LogUtils.getLogger();
    private static RecipeManager indexedManager;
    private static Map<ResourceLocation, List<Recipe<?>>> byOutput = Map.of();
    private static long variantStep;

    @SubscribeEvent public static void onRecipesUpdated(RecipesUpdatedEvent event) {
        clear();
        Screen screen = Minecraft.getInstance().screen;
        if (screen instanceof EcoGuideScreen guide) {
            guide.recipesChanged();
        } else if (screen != null && ModList.get().isLoaded("guideme")) {
            NativeGuideRefresh.refresh(screen);
        }
    }

    // GuideME converts Screen.getTooltipFromItem's text directly; no GatherComponents event runs there.
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onNativeGuideItemTooltip(ItemTooltipEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.isSameThread() || mc.screen == null || mc.player == null || event.getEntity() != mc.player
                || event.getItemStack().isEmpty() || !ModList.get().isLoaded("guideme")
                || !NativeGuideRefresh.isEcoHost(mc.screen)) return;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
        if (id == null) return;
        List<Component> lines = event.getToolTip();
        String key = id.toString();
        if (lines.stream().noneMatch(line -> key.equalsIgnoreCase(line.getString().strip())))
            lines.add(Component.literal(key).withStyle(ChatFormatting.DARK_GRAY));
        String source = ModList.get().getModContainerById(id.getNamespace())
                .map(container -> container.getModInfo().getDisplayName())
                .filter(name -> !name.isBlank())
                .orElse(id.getNamespace().equals("minecraft") ? "Minecraft" : id.getNamespace());
        if (!source.isBlank() && lines.stream().noneMatch(line -> source.equalsIgnoreCase(line.getString().strip())))
            lines.add(Component.literal(source).withStyle(ChatFormatting.BLUE, ChatFormatting.ITALIC));
    }

    /** Optional GuideME 20.1.x public interfaces only. No GuideME symbols in the JVM class signature. */
    private static final class NativeGuideRefresh {
        private record Api(Class<?> hostType, Class<?> guideType, Method getGuide, Method getId, Method reloadPage) {}
        private static final ResourceLocation ECO = new ResourceLocation("crypto_economy", "guide");
        private static final Api API = discover();

        private static Api discover() {
            try {
                ClassLoader loader = EcoGuideRecipes.class.getClassLoader();
                Class<?> host = Class.forName("guideme.ui.GuideUiHost", false, loader);
                Class<?> guide = Class.forName("guideme.Guide", false, loader);
                return new Api(host, guide, host.getMethod("getGuide"), guide.getMethod("getId"),
                        host.getMethod("reloadPage"));
            } catch (ReflectiveOperationException | LinkageError | SecurityException unavailable) {
                LOG.debug("GuideME does not expose a compatible guide refresh API", unavailable);
                return null;
            }
        }

        private static boolean isEcoHost(Screen screen) {
            if (API == null || !API.hostType().isInstance(screen)) return false;
            try {
                Object currentGuide = API.getGuide().invoke(screen);
                return API.guideType().isInstance(currentGuide) && ECO.equals(API.getId().invoke(currentGuide));
            } catch (ReflectiveOperationException | LinkageError | RuntimeException unavailable) {
                return false;
            }
        }

        private static void refresh(Screen screen) {
            if (!isEcoHost(screen)) return;
            try {
                API.reloadPage().invoke(screen);
            } catch (ReflectiveOperationException | LinkageError | RuntimeException unavailable) {
                // Incompatible versions can still recompile the article through normal navigation.
                LOG.debug("Unable to refresh the open Crypto Economy GuideME page", unavailable);
            }
        }
    }

    @SubscribeEvent public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) { clear(); }

    // One choice per frame even on the exact animation boundary, in a paused single-player screen too.
    @SubscribeEvent public static void onRenderStart(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START && Minecraft.getInstance().screen instanceof EcoGuideScreen)
            variantStep = Util.getMillis() / 1000L;
    }

    private static void clear() {
        indexedManager = null;
        byOutput = Map.of();
    }

    /** Sorted, immutable list. Rebuilt on first use after login or recipe reload, never once per frame. */
    public static List<Recipe<?>> find(Minecraft mc, ResourceLocation outputItemId) {
        if (mc.level == null || outputItemId == null) return List.of();
        RecipeManager manager = mc.level.getRecipeManager();
        if (manager != indexedManager) {
            RegistryAccess access = mc.level.registryAccess();
            Map<ResourceLocation, List<Recipe<?>>> next = new HashMap<>();
            for (Recipe<?> recipe : manager.getRecipes()) {
                try {
                    if (kind(recipe) == null) continue;
                    ItemStack output = recipe.getResultItem(access);
                    if (output.isEmpty()) continue;
                    ResourceLocation id = BuiltInRegistries.ITEM.getKey(output.getItem());
                    next.computeIfAbsent(id, key -> new ArrayList<>()).add(recipe);
                } catch (RuntimeException badRecipe) {
                    // A third-party display implementation must not prevent unrelated documentation opening.
                    LOG.debug("Skipping unreadable recipe in guide: {}", recipe.getId(), badRecipe);
                }
            }
            next.replaceAll((id, recipes) -> {
                // Prefer this mod's own recipe when a pack adds alternatives, then order by stable ID.
                recipes.sort(Comparator.comparingInt((Recipe<?> r) ->
                        r.getId().getNamespace().equals(id.getNamespace()) ? 0 : 1)
                        .thenComparing(r -> r.getId().toString()));
                return List.copyOf(recipes);
            });
            byOutput = next;
            indexedManager = manager;
        }
        return byOutput.getOrDefault(outputItemId, List.of());
    }

    private enum Kind {
        SHAPED("shaped", Items.CRAFTING_TABLE), SHAPELESS("shapeless", Items.CRAFTING_TABLE),
        SMELTING("smelting", Items.FURNACE), BLASTING("blasting", Items.BLAST_FURNACE),
        SMOKING("smoking", Items.SMOKER), CAMPFIRE("campfire", Items.CAMPFIRE);
        final Component label;
        final ItemStack icon;
        Kind(String key, Item item) {
            this.label = Component.translatable("guide.crypto_economy.recipe." + key);
            this.icon = new ItemStack(item);
        }
    }

    /** Never present unknown/custom dynamic transformations as a misleading vanilla crafting grid. */
    private static Kind kind(Recipe<?> r) {
        if (r == null || r.isSpecial()) return null;
        if (r.getType() == RecipeType.CRAFTING) {
            if (r instanceof IShapedRecipe<?> s) {
                int w = s.getRecipeWidth(), h = s.getRecipeHeight();
                return w >= 1 && w <= 3 && h >= 1 && h <= 3 && r.getIngredients().size() == w*h ? Kind.SHAPED : null;
            }
            if (r instanceof ShapelessRecipe && !r.getIngredients().isEmpty() && r.getIngredients().size() <= 9)
                return Kind.SHAPELESS;
        } else if (r instanceof AbstractCookingRecipe && r.getIngredients().size() == 1) {
            if (r.getType() == RecipeType.SMELTING) return Kind.SMELTING;
            if (r.getType() == RecipeType.BLASTING) return Kind.BLASTING;
            if (r.getType() == RecipeType.SMOKING) return Kind.SMOKING;
            if (r.getType() == RecipeType.CAMPFIRE_COOKING) return Kind.CAMPFIRE;
        }
        return null;
    }

    private static int columns(Recipe<?> r) {
        if (r instanceof IShapedRecipe<?> s) return s.getRecipeWidth();
        return Math.min(3, Math.max(1, r.getIngredients().size()));
    }

    private static int rows(Recipe<?> r, int columns) {
        if (r instanceof IShapedRecipe<?> s) return s.getRecipeHeight();
        return (r.getIngredients().size() + columns - 1) / columns;
    }

    public static int height(Recipe<?> recipe) {
        return kind(recipe) == null ? 0 : GRID_TOP + rows(recipe, columns(recipe)) * SLOT + PAD;
    }

    public static int width(Font font, Recipe<?> recipe) {
        Kind k = kind(recipe);
        if (k == null) return 0;
        int content = columns(recipe) * SLOT + ARROW_WIDTH + SLOT;
        return PAD * 2 + Math.max(content, Math.min(144, 10 + font.width(k.label)));
    }

    public static int draw(GuiGraphics g, Font font, int x, int y, int mouseX, int mouseY,
                           Recipe<?> recipe, RegistryAccess access) {
        Kind k = kind(recipe);
        if (k == null) return 0;
        int w = width(font, recipe), h = height(recipe);
        panel(g, x, y, w, h);
        g.pose().pushPose();
        g.pose().translate(x + PAD, y + 4, 0);
        g.pose().scale(.5f, .5f, 1f);
        g.renderItem(k.icon, 0, 0);
        g.pose().popPose();
        String header = k.label.getString();
        int maxHeaderWidth = w - PAD * 2 - 10;
        if (font.width(header) > maxHeaderWidth)
            header = font.plainSubstrByWidth(header, Math.max(0, maxHeaderWidth - font.width("…"))) + "…";
        g.drawString(font, header, x + PAD + 10, y + 4, 0xff404040, false);

        int cols = columns(recipe), nrows = rows(recipe, cols);
        int startX = x + PAD, startY = y + GRID_TOP;
        List<Ingredient> ingredients = recipe.getIngredients();
        for (int i = 0; i < ingredients.size(); i++) {
            slot(g, font, startX + i % cols * SLOT, startY + i / cols * SLOT,
                    choice(ingredients.get(i)), mouseX, mouseY);
        }
        int outputY = startY + (nrows - 1) * SLOT / 2;
        arrow(g, startX + cols * SLOT, outputY);
        slot(g, font, startX + cols * SLOT + ARROW_WIDTH, outputY, recipe.getResultItem(access), mouseX, mouseY);
        return h;
    }

    /** Call within the visible pane's hit test; render the returned tooltip AFTER disabling the pane scissor. */
    public static ItemStack hovered(int x, int y, int mouseX, int mouseY, Recipe<?> recipe, RegistryAccess access) {
        if (kind(recipe) == null) return ItemStack.EMPTY;
        int cols = columns(recipe), nrows = rows(recipe, cols);
        int rx = mouseX - (x + PAD), ry = mouseY - (y + GRID_TOP);
        if (rx < 0 || ry < 0 || ry >= nrows * SLOT) return ItemStack.EMPTY;
        int outputY = (nrows - 1) * SLOT / 2;
        int outputX = cols * SLOT + ARROW_WIDTH;
        if (rx >= outputX && rx < outputX + SLOT && ry >= outputY && ry < outputY + SLOT)
            return recipe.getResultItem(access);
        if (rx >= cols * SLOT) return ItemStack.EMPTY;
        int i = ry / SLOT * cols + rx / SLOT;
        return i < recipe.getIngredients().size() ? choice(recipe.getIngredients().get(i)) : ItemStack.EMPTY;
    }

    private static ItemStack choice(Ingredient ingredient) {
        if (ingredient == Ingredient.EMPTY) return ItemStack.EMPTY;
        ItemStack[] choices = ingredient.getItems();
        return choices.length == 0 ? ItemStack.EMPTY : choices[(int) Math.floorMod(variantStep, (long) choices.length)];
    }

    private static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x + 1, y, x + w - 1, y + h, RIM);
        g.fill(x, y + 1, x + w, y + h - 1, RIM);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, SHEET);
        g.fill(x + 2, y + 1, x + w - 2, y + 2, HI);
        g.fill(x + 1, y + 2, x + 2, y + h - 2, HI);
        g.fill(x + w - 2, y + 2, x + w - 1, y + h - 2, SHADOW);
        g.fill(x + 2, y + h - 2, x + w - 2, y + h - 1, SHADOW);
    }

    private static void arrow(GuiGraphics g, int x, int y) {
        int c = 0xff8a8a8a;
        g.fill(x + 3, y + 8, x + 15, y + 10, c);
        for (int i = 0; i < 6; i++)
            g.fill(x + 15 + i, y + 3 + i, x + 16 + i, y + 15 - i, c);
    }

    private static void slot(GuiGraphics g, Font font, int x, int y, ItemStack stack, int mx, int my) {
        g.fill(x, y, x + SLOT, y + SLOT, SHADOW);
        g.fill(x + 1, y + 1, x + SLOT, y + SLOT, HI);
        boolean over = !stack.isEmpty() && mx >= x && mx < x + SLOT && my >= y && my < y + SLOT;
        g.fill(x + 1, y + 1, x + SLOT - 1, y + SLOT - 1, over ? HOVER : SLOT_BG);
        if (!stack.isEmpty()) {
            g.renderItem(stack, x + 1, y + 1);
            g.renderItemDecorations(font, stack, x + 1, y + 1);
        }
    }
}
