package com.sss.cryptoeconomy;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.datafixers.util.Either;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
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
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/** Standalone client-only fallback. If GuideME is installed it owns the hint, gesture and opening. */
@Mod.EventBusSubscriber(modid="crypto_economy", value=Dist.CLIENT, bus=Mod.EventBusSubscriber.Bus.FORGE)
public final class EcoGuideInput {
    private EcoGuideInput() {}
    private static final EcoGuideHold HOLD = new EcoGuideHold();
    private static KeyMapping binding;
    private static Screen frameScreen;
    private static Item hoveredItem;
    private static String hoveredPage;
    private static boolean pressed;
    private static boolean waitForRelease;
    private static int physicalKey = GLFW.GLFW_KEY_UNKNOWN;
    private static int physicalButton = -1;
    private static final long CLIENT_TICK_NANOS = 50_000_000L;
    private static long lastHoldTick;

    private record HoldBar(int width, float progress) implements TooltipComponent, ClientTooltipComponent {
        @Override public int getHeight() { return 10; }
        @Override public int getWidth(Font font) { return width; }
        @Override public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
            int filled = Math.round(width * progress);
            graphics.fill(x, y + 3, x + width, y + 7, 0xff43454c);
            if (filled > 0) graphics.fill(x, y + 3, x + filled, y + 7, 0xffb7c8d4);
        }
    }

    @Mod.EventBusSubscriber(modid="crypto_economy", value=Dist.CLIENT, bus=Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent public static void register(RegisterKeyMappingsEvent event) {
            if (ModList.get().isLoaded("guideme")) return;
            binding = new KeyMapping("key.crypto_economy.open_guide", KeyConflictContext.GUI,
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, "key.categories.inventory");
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
        Screen screen = mc.screen;
        return binding != null && !binding.isUnbound() && mc.level != null && mc.player != null
                && mc.isWindowActive() && mc.getOverlay() == null && screen != null
                && !(screen instanceof ChatScreen) && !(screen instanceof EcoGuideScreen)
                && (!(screen instanceof AbstractContainerScreen<?> menu) || menu.getMenu().getCarried().isEmpty())
                && !textFocus(screen);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void beginFrame(ScreenEvent.Render.Pre event) {
        if (binding == null) return;
        Screen top = Minecraft.getInstance().screen;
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
        if (frameScreen != mc.screen || !eligible(mc)) return;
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
        if (frameScreen != mc.screen || !eligible(mc)) return;
        ItemStack shown = event.getItemStack();
        // Keep only the actual rendered item, not the last stack indexed by JEI.
        hoveredPage = shown.isEmpty() ? null : EcoGuideContent.pageFor(shown);
        hoveredItem = hoveredPage == null ? null : shown.getItem();
    }

    private static boolean canStart(Screen screen) {
        Minecraft mc = Minecraft.getInstance();
        return !waitForRelease && screen == mc.screen && frameScreen == screen && hoveredPage != null && eligible(mc);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void keyDown(ScreenEvent.KeyPressed.Pre event) {
        if (binding == null || !canStart(event.getScreen())) return;
        if (binding.isActiveAndMatches(InputConstants.getKey(event.getKeyCode(), event.getScanCode()))) {
            pressed = true;
            physicalKey = event.getKeyCode();
            physicalButton = -1;
        }
        // Do not cancel. Other item and screen shortcuts retain their normal routing.
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST, receiveCanceled=true)
    public static void keyUp(ScreenEvent.KeyReleased.Pre event) {
        if (binding != null && binding.matches(event.getKeyCode(), event.getScanCode())) pressed = false;
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void mouseDown(ScreenEvent.MouseButtonPressed.Pre event) {
        if (binding == null || !canStart(event.getScreen())) return;
        if (binding.isActiveAndMatches(InputConstants.Type.MOUSE.getOrCreate(event.getButton()))) {
            pressed = true;
            physicalButton = event.getButton();
            physicalKey = GLFW.GLFW_KEY_UNKNOWN;
        }
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST, receiveCanceled=true)
    public static void mouseUp(ScreenEvent.MouseButtonReleased.Pre event) {
        if (binding != null && binding.matchesMouse(event.getButton())) pressed = false;
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (binding == null || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (pressed) {
            long window = mc.getWindow().getWindow();
            if (physicalButton >= 0) pressed = GLFW.glfwGetMouseButton(window, physicalButton) == GLFW.GLFW_PRESS;
            else if (physicalKey != GLFW.GLFW_KEY_UNKNOWN) pressed = InputConstants.isKeyDown(window, physicalKey);
        }
        // Auto-repeat can arrive after the player closes the guide without releasing G.
        if (waitForRelease) {
            if (pressed && mc.isWindowActive()) return;
            waitForRelease = false;
            forgetPress();
        }
        if (frameScreen != mc.screen || !eligible(mc)) {
            if (frameScreen != mc.screen) {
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
            Screen origin = mc.screen;
            waitForRelease = true;
            mc.pushGuiLayer(new EcoGuideScreen(origin, page));
        }
    }

    private static void forgetPress() {
        pressed = false;
        physicalButton = -1;
        physicalKey = GLFW.GLFW_KEY_UNKNOWN;
        HOLD.clear();
    }
}
