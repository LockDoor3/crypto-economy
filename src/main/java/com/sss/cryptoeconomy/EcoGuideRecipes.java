package com.sss.cryptoeconomy;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.display.FurnaceRecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RecipesReceivedEvent;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import org.slf4j.Logger;

/** Read-only, live recipe cards. Recipe data and tags come from the connected world, not a copied recipe list. */
@EventBusSubscriber(modid="crypto_economy", value=Dist.CLIENT)
public final class EcoGuideRecipes {
    private EcoGuideRecipes() {}

    private static final int SLOT = 18, PAD = 5, GRID_TOP = 15, ARROW_WIDTH = 24;
    private static final int SHEET = 0xffc6c6c6, HI = 0xffffffff, SHADOW = 0xff555555;
    private static final int SLOT_BG = 0xff8b8b8b, HOVER = 0xffb5b5b5, RIM = 0xff161616;
    private static final Logger LOG = LogUtils.getLogger();
    private static RecipeMap syncedRecipes = RecipeMap.EMPTY;
    private static RecipeMap indexedRecipes;
    private static Map<Identifier, List<Recipe<?>>> byOutput = Map.of();
    private static Map<Recipe<?>, View> byRecipe = Map.of();
    private static long variantStep;

    @SubscribeEvent public static void onRecipesUpdated(RecipesReceivedEvent event) {
        clear();
        syncedRecipes = event.getRecipeMap();
        Screen screen = Minecraft.getInstance().gui.screen();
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
        if (!mc.isSameThread() || mc.gui.screen() == null || mc.player == null || event.getEntity() != mc.player
                || event.getItemStack().isEmpty() || !ModList.get().isLoaded("guideme")
                || !NativeGuideRefresh.isEcoHost(mc.gui.screen())) return;
        Identifier id = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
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
        private static final Identifier ECO = Identifier.fromNamespaceAndPath("crypto_economy", "guide");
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
    @SubscribeEvent public static void onRenderStart(RenderFrameEvent.Pre event) {
        if (Minecraft.getInstance().gui.screen() instanceof EcoGuideScreen)
            variantStep = Util.getMillis() / 1000L;
    }

    private static void clear() {
        syncedRecipes = RecipeMap.EMPTY;
        indexedRecipes = null;
        byOutput = Map.of();
        byRecipe = Map.of();
    }

    /** Only recipe data explicitly synchronized by the connected server, never local or stale recipes. */
    public static List<Recipe<?>> find(Minecraft mc, Identifier outputItemId) {
        if (mc.level == null || outputItemId == null) return List.of();
        if (syncedRecipes != indexedRecipes) {
            ContextMap access = SlotDisplayContext.fromLevel(mc.level);
            Map<Identifier, List<RecipeHolder<?>>> next = new HashMap<>();
            Map<Recipe<?>, View> views = new java.util.IdentityHashMap<>();
            for (RecipeHolder<?> entry : syncedRecipes.values()) {
                Recipe<?> recipe = entry.value();
                try {
                    View view = readView(recipe, access);
                    if (view == null) continue;
                    Identifier id = BuiltInRegistries.ITEM.getKey(view.output().getItem());
                    if (id == null) continue;
                    views.put(recipe, view);
                    next.computeIfAbsent(id, key -> new ArrayList<>()).add(entry);
                } catch (RuntimeException badRecipe) {
                    LOG.debug("Skipping unreadable recipe in guide: {}", entry.id(), badRecipe);
                }
            }
            Map<Identifier, List<Recipe<?>>> sorted = new HashMap<>();
            next.forEach((id, recipes) -> {
                recipes.sort(Comparator.comparingInt((RecipeHolder<?> r) ->
                        r.id().identifier().getNamespace().equals(id.getNamespace()) ? 0 : 1)
                        .thenComparing(r -> r.id().identifier().toString()));
                List<Recipe<?>> values = new ArrayList<>();
                for (RecipeHolder<?> holder : recipes) values.add(holder.value());
                sorted.put(id,List.copyOf(values));
            });
            byOutput = Map.copyOf(sorted);
            byRecipe = java.util.Collections.unmodifiableMap(views);
            indexedRecipes = syncedRecipes;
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

    private record View(Kind kind, int columns, int rows, List<List<ItemStack>> ingredients, ItemStack output) {}

    /** Never present unknown/custom dynamic transformations as a misleading vanilla crafting grid. */
    private static View readView(Recipe<?> recipe, ContextMap access) {
        if (recipe == null || recipe.isSpecial()) return null;
        var displays = recipe.display();
        if (displays.size() != 1) return null;
        var display = displays.getFirst();
        Kind kind;
        int columns, rows;
        List<SlotDisplay> slots;
        if (recipe.getType() == RecipeType.CRAFTING && recipe instanceof ShapedRecipe
                && display instanceof ShapedCraftingRecipeDisplay shaped) {
            columns = shaped.width(); rows = shaped.height(); slots = shaped.ingredients();
            if (columns < 1 || columns > 3 || rows < 1 || rows > 3 || slots.size() != columns * rows) return null;
            kind = Kind.SHAPED;
        } else if (recipe.getType() == RecipeType.CRAFTING && recipe instanceof ShapelessRecipe
                && display instanceof ShapelessCraftingRecipeDisplay shapeless) {
            slots = shapeless.ingredients();
            if (slots.isEmpty() || slots.size() > 9) return null;
            columns = Math.min(3, slots.size()); rows = (slots.size() + columns - 1) / columns;
            kind = Kind.SHAPELESS;
        } else if (recipe instanceof AbstractCookingRecipe && display instanceof FurnaceRecipeDisplay furnace) {
            if (recipe.getType() == RecipeType.SMELTING) kind = Kind.SMELTING;
            else if (recipe.getType() == RecipeType.BLASTING) kind = Kind.BLASTING;
            else if (recipe.getType() == RecipeType.SMOKING) kind = Kind.SMOKING;
            else if (recipe.getType() == RecipeType.CAMPFIRE_COOKING) kind = Kind.CAMPFIRE;
            else return null;
            columns = rows = 1; slots = List.of(furnace.ingredient());
        } else return null;
        // Static recipe outputs only. The client already received this recipe from the server.
        ItemStack output = switch (display.result()) {
            case SlotDisplay.ItemStackSlotDisplay stack -> stack.stack().create();
            case SlotDisplay.ItemSlotDisplay item -> new ItemStack(item.item().value());
            default -> ItemStack.EMPTY;
        };
        if (output.isEmpty()) return null;
        var ingredients = new ArrayList<List<ItemStack>>();
        for (SlotDisplay slot : slots) {
            if (slot == SlotDisplay.Empty.INSTANCE) { ingredients.add(List.of()); continue; }
            // Resolve native displays once per sync, including tag/variant stacks from other mods.
            var choices = slot.resolveForStacks(access).stream().filter(stack -> !stack.isEmpty()).map(ItemStack::copy).toList();
            if (choices.isEmpty()) return null; // unresolved required ingredient: no fabricated card
            ingredients.add(choices);
        }
        return new View(kind, columns, rows, List.copyOf(ingredients), output);
    }

    public static int height(Recipe<?> recipe) {
        View view = byRecipe.get(recipe);
        return view == null ? 0 : GRID_TOP + view.rows() * SLOT + PAD;
    }

    public static int width(Font font, Recipe<?> recipe) {
        View view = byRecipe.get(recipe);
        if (view == null) return 0;
        int content = view.columns() * SLOT + ARROW_WIDTH + SLOT;
        return PAD * 2 + Math.max(content, Math.min(144, 10 + font.width(view.kind().label)));
    }

    public static int draw(GuiGraphicsExtractor g, Font font, int x, int y, int mouseX, int mouseY,
                           Recipe<?> recipe, RegistryAccess access) {
        View view = byRecipe.get(recipe);
        if (view == null) return 0;
        Kind k = view.kind();
        int w = width(font, recipe), h = height(recipe);
        panel(g, x, y, w, h);
        g.pose().pushMatrix();
        g.pose().translate((float)(x + PAD),(float)(y + 4));
        g.pose().scale((float)(.5f),(float)(.5f));
        g.item(k.icon, 0, 0);
        g.pose().popMatrix();
        String header = k.label.getString();
        int maxHeaderWidth = w - PAD * 2 - 10;
        if (font.width(header) > maxHeaderWidth)
            header = font.plainSubstrByWidth(header, Math.max(0, maxHeaderWidth - font.width("…"))) + "…";
        g.text(font, header, x + PAD + 10, y + 4, 0xff404040, false);

        int cols = view.columns(), nrows = view.rows();
        int startX = x + PAD, startY = y + GRID_TOP;
        var ingredients = view.ingredients();
        for (int i = 0; i < ingredients.size(); i++) {
            slot(g, font, startX + i % cols * SLOT, startY + i / cols * SLOT,
                    choice(ingredients.get(i)), mouseX, mouseY);
        }
        int outputY = startY + (nrows - 1) * SLOT / 2;
        arrow(g, startX + cols * SLOT, outputY);
        slot(g, font, startX + cols * SLOT + ARROW_WIDTH, outputY, view.output(), mouseX, mouseY);
        return h;
    }

    /** Call within the visible pane's hit test; render the returned tooltip AFTER disabling the pane scissor. */
    public static ItemStack hovered(int x, int y, int mouseX, int mouseY, Recipe<?> recipe, RegistryAccess access) {
        View view = byRecipe.get(recipe);
        if (view == null) return ItemStack.EMPTY;
        int cols = view.columns(), nrows = view.rows();
        int rx = mouseX - (x + PAD), ry = mouseY - (y + GRID_TOP);
        if (rx < 0 || ry < 0 || ry >= nrows * SLOT) return ItemStack.EMPTY;
        int outputY = (nrows - 1) * SLOT / 2;
        int outputX = cols * SLOT + ARROW_WIDTH;
        if (rx >= outputX && rx < outputX + SLOT && ry >= outputY && ry < outputY + SLOT)
            return view.output();
        if (rx >= cols * SLOT) return ItemStack.EMPTY;
        int i = ry / SLOT * cols + rx / SLOT;
        return i < view.ingredients().size() ? choice(view.ingredients().get(i)) : ItemStack.EMPTY;
    }

    private static ItemStack choice(List<ItemStack> choices) {
        return choices.isEmpty() ? ItemStack.EMPTY : choices.get((int) Math.floorMod(variantStep, (long) choices.size()));
    }

    private static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x + 1, y, x + w - 1, y + h, RIM);
        g.fill(x, y + 1, x + w, y + h - 1, RIM);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, SHEET);
        g.fill(x + 2, y + 1, x + w - 2, y + 2, HI);
        g.fill(x + 1, y + 2, x + 2, y + h - 2, HI);
        g.fill(x + w - 2, y + 2, x + w - 1, y + h - 2, SHADOW);
        g.fill(x + 2, y + h - 2, x + w - 2, y + h - 1, SHADOW);
    }

    private static void arrow(GuiGraphicsExtractor g, int x, int y) {
        int c = 0xff8a8a8a;
        g.fill(x + 3, y + 8, x + 15, y + 10, c);
        for (int i = 0; i < 6; i++)
            g.fill(x + 15 + i, y + 3 + i, x + 16 + i, y + 15 - i, c);
    }

    private static void slot(GuiGraphicsExtractor g, Font font, int x, int y, ItemStack stack, int mx, int my) {
        g.fill(x, y, x + SLOT, y + SLOT, SHADOW);
        g.fill(x + 1, y + 1, x + SLOT, y + SLOT, HI);
        boolean over = !stack.isEmpty() && mx >= x && mx < x + SLOT && my >= y && my < y + SLOT;
        g.fill(x + 1, y + 1, x + SLOT - 1, y + SLOT - 1, over ? HOVER : SLOT_BG);
        if (!stack.isEmpty()) {
            g.item(stack, x + 1, y + 1);
            g.itemDecorations(font, stack, x + 1, y + 1);
        }
    }
}
