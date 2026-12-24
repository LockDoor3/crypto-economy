package com.sss.cryptoeconomy;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.datafixers.util.Either;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import org.lwjgl.sdl.SDLMouse;

/** Standalone client-only fallback. If GuideME is installed it owns the hint, gesture and opening. */
@EventBusSubscriber(modid="crypto_economy", value=Dist.CLIENT)
public final class EcoGuideInput {
    private EcoGuideInput() {}
    private static final EcoGuideHold HOLD = new EcoGuideHold();
    private static KeyMapping binding;
    private static Screen frameScreen;
    private static Item hoveredItem;
    private static String hoveredPage;
    private static boolean pressed;
    private static boolean waitForRelease;
    private static int physicalKey = 0;
    private static int physicalButton = -1;
    private static final long CLIENT_TICK_NANOS = 50_000_000L;
    private static long lastHoldTick;

    private record HoldBar(int width, float progress) implements TooltipComponent, ClientTooltipComponent {
        @Override public int getHeight(Font font) { return 10; }
        @Override public int getWidth(Font font) { return width; }
        @Override public void extractImage(Font font, int x, int y, int tooltipWidth, int tooltipHeight, GuiGraphicsExtractor graphics) {
            int filled = Math.round(width * progress);
            graphics.fill(x, y + 3, x + width, y + 7, 0xff43454c);
            if (filled > 0) graphics.fill(x, y + 3, x + filled, y + 7, 0xffb7c8d4);
        }
    }

    @EventBusSubscriber(modid="crypto_economy", value=Dist.CLIENT)
    public static final class Registration {
        @SubscribeEvent public static void register(RegisterKeyMappingsEvent event) {
            if (ModList.get().isLoaded("guideme")) return;
            binding = new KeyMapping("key.crypto_economy.open_guide", KeyConflictContext.GUI,
                    InputConstants.Type.KEYBOARD, com.mojang.blaze3d.platform.InputConstants.KEY_G, KeyMapping.Category.INVENTORY);
            event.register(binding);
        }

        @SubscribeEvent public static void registerTooltip(RegisterClientTooltipComponentFactoriesEvent event) {
            event.register(HoldBar.class, bar -> bar);
        }
    }

    private static boolean textFocus(Screen screen) {
        GuiEventListener child = screen.getFocused();
        while (child != null) {
            if (child instanceof EditBox box && box.isFocused()) return true;
            if (!(child instanceof ContainerEventHandler container)) break;
            GuiEventListener next = container.getFocused();
            if (next == child) break;
            child = next;
        }
        // Some screens (notably creative) focus a search box outside the normal focus chain.
        for (GuiEventListener widget : screen.children())
            if (widget instanceof EditBox box && box.visible && box.isFocused()) return true;
        return false;
    }

    private static boolean eligible(Minecraft mc) {
        // Also works in a recipe viewer's own Screen if it renders real Forge item tooltips.
        Screen screen = mc.gui.screen();
        return binding != null && !binding.isUnbound() && mc.level != null && mc.player != null
                && mc.isWindowActive() && mc.gui.overlay() == null && screen != null
                && !(screen instanceof ChatScreen) && !(screen instanceof EcoGuideScreen)
                && (!(screen instanceof AbstractContainerScreen<?> menu) || menu.getMenu().getCarried().isEmpty())
                && !textFocus(screen);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void beginFrame(ScreenEvent.Render.Pre event) {
        if (binding == null) return;
        Screen top = Minecraft.getInstance().gui.screen();
        if (top instanceof EcoGuideScreen && event.getScreen() != top) {
            // Keep the underlying container alive without painting its inventory behind the guide.
            event.setCanceled(true);
            return;
        }
        if (frameScreen != event.getScreen() && !waitForRelease) forgetPress();
        frameScreen = event.getScreen();
        hoveredItem = null;
        hoveredPage = null;
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void tooltip(RenderTooltipEvent.GatherComponents event) {
        Minecraft mc = Minecraft.getInstance();
        if (frameScreen != mc.gui.screen() || !eligible(mc)) return;
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty()) return;
        String page = EcoGuideContent.pageFor(stack);
        if (page == null) return;
        Component hint = Component.translatableWithFallback("gui.crypto_economy.guide.hold",
                "Hold [%s] to open guide", binding.getTranslatedKeyMessage()).withStyle(ChatFormatting.DARK_GRAY);
        int ticks = HOLD.progress(stack.getItem());
        var elements = event.getTooltipElements();
        int line = Math.min(1, elements.size());
        if (ticks > 0) {
            // The input still opens on the tenth client tick. Only the displayed fill uses frame time.
            float withinTick = Mth.clamp((System.nanoTime() - lastHoldTick) / (float) CLIENT_TICK_NANOS, 0f, 1f);
            float progress = Mth.clamp((ticks + (pressed ? withinTick : -2f * withinTick)) / EcoGuideHold.TICKS, 0f, 1f);
            elements.add(line, Either.right(new HoldBar(Math.max(1, mc.font.width(hint)), progress)));
        } else {
            elements.add(line, Either.left(hint));
        }
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void tooltipVisible(RenderTooltipEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (frameScreen != mc.gui.screen() || !eligible(mc)) return;
        ItemStack shown = event.getItemStack();
        // Keep only the actual rendered item, not the last stack indexed by JEI.
        hoveredPage = shown.isEmpty() ? null : EcoGuideContent.pageFor(shown);
        hoveredItem = hoveredPage == null ? null : shown.getItem();
    }

    private static boolean canStart(Screen screen) {
        Minecraft mc = Minecraft.getInstance();
        return !waitForRelease && screen == mc.gui.screen() && frameScreen == screen && hoveredPage != null && eligible(mc);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void keyDown(ScreenEvent.KeyPressed.Pre event) {
        if (binding == null || !canStart(event.getScreen())) return;
        if (binding.isActiveAndMatches(InputConstants.getKey(event.getKeyEvent()))) {
            pressed = true;
            physicalKey = event.getKey();
            physicalButton = -1;
        }
        // Do not cancel. Other item and screen shortcuts retain their normal routing.
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST, receiveCanceled=true)
    public static void keyUp(ScreenEvent.KeyReleased.Pre event) {
        if (binding != null && binding.matches(event.getKeyEvent())) pressed = false;
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void mouseDown(ScreenEvent.MouseButtonPressed.Pre event) {
        if (binding == null || !canStart(event.getScreen())) return;
        if (binding.isActiveAndMatches(InputConstants.Type.MOUSE.getOrCreate(event.getButton()))) {
            pressed = true;
            physicalButton = event.getButton();
            physicalKey = 0;
        }
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST, receiveCanceled=true)
    public static void mouseUp(ScreenEvent.MouseButtonReleased.Pre event) {
        if (binding != null && binding.matchesMouse(event.getMouseButtonEvent())) pressed = false;
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (binding == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (pressed) {
            // SDL buttons are one-based; use its actual mask, including optional mouse buttons 4..8.
            if (physicalButton >= 1 && physicalButton <= 32) pressed = (SDLMouse.SDL_GetMouseState(null,null) & (1 << (physicalButton-1))) != 0;
            else if (physicalKey != 0) pressed = InputConstants.isKeyDown(physicalKey);
        }
        // Auto-repeat can arrive after the player closes the guide without releasing G.
        if (waitForRelease) {
            if (pressed && mc.isWindowActive()) return;
            waitForRelease = false;
            forgetPress();
        }
        if (frameScreen != mc.gui.screen() || !eligible(mc)) {
            if (frameScreen != mc.gui.screen()) {
                frameScreen = null;
                hoveredItem = null;
                hoveredPage = null;
            }
            forgetPress();
            return;
        }
        lastHoldTick = System.nanoTime();
        if (HOLD.tick(hoveredItem, pressed) && hoveredPage != null) {
            String page = hoveredPage;
            Screen origin = mc.gui.screen();
            waitForRelease = true;
            mc.gui.pushScreenLayer(new EcoGuideScreen(origin, page));
        }
    }

    private static void forgetPress() {
        pressed = false;
        physicalButton = -1;
        physicalKey = 0;
        HOLD.clear();
    }
}
