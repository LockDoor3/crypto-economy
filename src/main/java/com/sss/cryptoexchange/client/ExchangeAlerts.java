package com.sss.cryptoexchange.client;

import com.sss.cryptoeconomy.CryptoEconomy;
import com.sss.cryptoexchange.network.ExchangeWire;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.Font;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

import java.util.ArrayDeque;

import static com.sss.cryptoexchange.client.ExchangeTheme.*;

@EventBusSubscriber(modid = CryptoEconomy.ID, value = Dist.CLIENT)
public final class ExchangeAlerts {
    private static final ArrayDeque<ExchangeWire.Activity> QUEUE = new ArrayDeque<>();
    private static long next;

    private ExchangeAlerts() {}

    public static void enqueue(ExchangeWire.Activity message) {
        if (QUEUE.stream().anyMatch(item -> item.asset() == message.asset() && item.kind().equals(message.kind())
                && item.text().equals(message.text()))) return;
        if (QUEUE.size() >= 8) QUEUE.removeFirst();
        QUEUE.addLast(message);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) { QUEUE.clear(); next = 0; return; }
        if (QUEUE.isEmpty() || System.nanoTime() < next) return;
        var prefs = client.gui.screen() instanceof ExchangeScreen screen ? screen.preferences() : ExchangePreferences.load();
        if (!prefs.notifications) { QUEUE.clear(); return; }
        var message = QUEUE.removeFirst();
        client.gui.toastManager().addToast(new Notification(message, prefs.notificationSeconds * 1000L));
        next = System.nanoTime() + (prefs.notificationSeconds + 1) * 1_000_000_000L;
        if (prefs.soundVolume > 0) client.getSoundManager().play(SimpleSoundInstance.forUI(
                SoundEvents.EXPERIENCE_ORB_PICKUP, 1.1F, prefs.soundVolume / 100F));
    }

    private static final class Notification implements Toast {
        private final ExchangeWire.Activity activity;
        private final long duration;
        private Visibility visibility = Visibility.SHOW;
        Notification(ExchangeWire.Activity activity, long duration) {this.activity=activity;this.duration=duration;}
        @Override public Visibility getWantedVisibility() {return visibility;}
        @Override public void update(ToastManager manager, long elapsed) {visibility = elapsed >= duration ? Visibility.HIDE : Visibility.SHOW;}
        @Override
        public void extractRenderState(GuiGraphicsExtractor graphics, Font font, long elapsed) {
            surface(graphics, new Area(1, 1, width() - 2, height() - 3), PANEL);
            CoinAtlas.draw(graphics, activity.asset() == null ? "USDT" : activity.asset().name(), 8, 8, 15);
            graphics.text(font, ExchangeScreen.label("notify_" + activity.kind()), 29, 6,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(VIOLET), false);
            graphics.text(font, font.plainSubstrByWidth(activity.text().getString(), width() - 35),
                    29, 17,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(TEXT), false);
        }
    }
}
