package com.sss.cryptoexchange.client;

import com.sss.cryptoexchange.network.ExchangeWire;
import net.minecraft.client.Minecraft;

public final class ClientExchangePackets {
    private ClientExchangePackets() {}

    public static void receive(ExchangeWire.Reply reply) {
        if (Minecraft.getInstance().gui.screen() instanceof ExchangeScreen screen) screen.receive(reply);
    }

    public static void show(ExchangeWire.Notice notice) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.gui.screen() instanceof ExchangeScreen screen) screen.notice(notice);
    }

    public static void activity(ExchangeWire.Activity notice) {
        ExchangeAlerts.enqueue(notice);
    }
}
