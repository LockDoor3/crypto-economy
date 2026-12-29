package com.sss.cryptoeconomy;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.lwjgl.glfw.GLFW;

/** The Forge mod configuration's entry point to the laptop's local preferences. */
public final class LaptopClientSettings {
    private static final String LANG = "crypto_economy.laptop.";

    private LaptopClientSettings() {}

    public static Component balanceCaption() { return caption("hud_balance", CryptoEconomy.SHOW_BALANCE_HUD); }
    public static Component pricesCaption() { return caption("prices", CryptoEconomy.OUTSIDE_PRICES); }
    public static Component placementCaption() { return Component.translatable(LANG + "hud_position_title"); }
    public static Component styleCaption() { return HudBalanceOverlay.styleLabel(); }
    public static void cycleStyle() { HudBalanceOverlay.cycleStyle(); }
    public static boolean balanceEnabled() { return CryptoEconomy.SHOW_BALANCE_HUD.get(); }
    public static boolean pricesEnabled() { return CryptoEconomy.OUTSIDE_PRICES.get(); }
    /** Query the local loader, never load or require Jade classes from the settings screen. */
    public static boolean jadeAvailable() { return net.neoforged.fml.ModList.get().isLoaded("jade"); }
    public static boolean jadePricesEnabled() { return jadeAvailable() && CryptoEconomy.JADE_PRICES.get(); }
    public static Component styleValue() { return HudBalanceOverlay.styleName(); }

    private static Component caption(String key, ModConfigSpec.BooleanValue value) {
        return Component.translatable(LANG + key + (value.get() ? "_on" : "_off"));
    }

    public static void toggleBalance() { toggle(CryptoEconomy.SHOW_BALANCE_HUD); }
    public static void togglePrices() { toggle(CryptoEconomy.OUTSIDE_PRICES); }
    public static void toggleJadePrices() { if (jadeAvailable()) toggle(CryptoEconomy.JADE_PRICES); }

    /** Reset only the client preferences presented in the mod configuration. */
    public static void resetClientOptions() {
        var visible = CryptoEconomy.SHOW_BALANCE_HUD;
        var prices = CryptoEconomy.OUTSIDE_PRICES;
        var jadePrices = CryptoEconomy.JADE_PRICES;
        var style = CryptoEconomy.BALANCE_HUD_STYLE;
        var x = CryptoEconomy.BALANCE_HUD_X;
        var y = CryptoEconomy.BALANCE_HUD_Y;
        var oldVisible = visible.get();
        var oldPrices = prices.get();
        var oldJadePrices = jadePrices.get();
        var oldStyle = style.get();
        var oldX = x.get();
        var oldY = y.get();
        try {
            visible.set(visible.getDefault());
            prices.set(prices.getDefault());
            if (jadeAvailable()) jadePrices.set(jadePrices.getDefault());
            style.set(style.getDefault());
            x.set(x.getDefault());
            y.set(y.getDefault());
            UnifiedConfig.clientSpec().save();
        } catch (RuntimeException error) {
            visible.set(oldVisible);
            prices.set(oldPrices);
            if (jadeAvailable()) jadePrices.set(oldJadePrices);
            style.set(oldStyle);
            x.set(oldX);
            y.set(oldY);
            throw error;
        }
    }

    private static void toggle(ModConfigSpec.BooleanValue value) {
        value.set(!value.get());
        UnifiedConfig.clientSpec().save();
    }

    public static void openPlacement(Minecraft client, Screen parent) {
        client.setScreen(new BalancePositionScreen(parent));
    }

    static boolean isBalancePlacementScreen(Screen screen) { return screen instanceof BalancePositionScreen; }

    /** Hosts the exact same X/Y and drag editor without requiring a laptop menu or server. */
    private static final class BalancePositionScreen extends Screen {
        private final Screen parent;
        private LaptopBalancePosition position;

        private BalancePositionScreen(Screen parent) {
            super(placementCaption());
            this.parent = parent;
        }

        // It is intentional that this is a plain Screen: inventory overlays such as JEI
        // should not register a sidebar, search box or their hotkeys on this canvas.
        private boolean parentAvailable() {
            if (!(parent instanceof LaptopScreen laptop)) return true;
            return minecraft.player != null && minecraft.level != null && minecraft.player.isAlive()
                    && minecraft.player.containerMenu == laptop.getMenu();
        }

        @Override protected void init() {
            int x = position == null ? HudBalanceOverlay.savedX() : position.x();
            int y = position == null ? HudBalanceOverlay.savedY() : position.y();
            position = new LaptopBalancePosition(font, width, height, this::save, this::onClose, parent instanceof LaptopScreen);
            position.open(x, y);
            for (var widget : position.widgets()) addRenderableWidget(widget);
            position.show(true);
        }

        private void save() {
            position.apply();
            onClose();
        }


        @Override public void tick() {
            if (!parentAvailable()) onClose();
        }

        @Override public void render(GuiGraphics g, int x, int y, float partial) {
            // Screen.render calls renderBackground again in this version. Never blur the preview.
            g.fill(0, 0, width, height, minecraft.level == null ? 0xff191b20 : 0x88000000);
            position.show(true);
            position.render(g);
            super.render(g, x, y, partial);
        }

        @Override public void renderBackground(GuiGraphics g, int x, int y, float partial) {}

        @Override public boolean mouseClicked(double x, double y, int button) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && position.startDrag(x, y)) {
                setFocused(null);
                return true;
            }
            return super.mouseClicked(x, y, button);
        }

        @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
            return (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && position.drag(x, y))
                    || super.mouseDragged(x, y, button, dx, dy);
        }

        @Override public boolean mouseReleased(double x, double y, int button) {
            return (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && position.endDrag())
                    || super.mouseReleased(x, y, button);
        }

        @Override public boolean keyPressed(int key, int scanCode, int modifiers) {
        if((key==org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE||(com.sss.cryptoeconomy.client.MenuCloseKeys.inventory(minecraft,key,scanCode)&&!com.sss.cryptoeconomy.client.MenuCloseKeys.textFocused(this)))){
            if(com.sss.cryptoeconomy.client.MenuCloseKeys.accept(key)){onClose();}
            return true;
        }
            if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && getFocused() instanceof EditBox) {
                position.confirmFields();
                return true;
            }
            return super.keyPressed(key, scanCode, modifiers);
        }

        @Override public void onClose() {
            if (minecraft.screen == this) minecraft.setScreen(parentAvailable() ? parent : null);
        }
        @Override public boolean isPauseScreen() { return false; }
    }
}

