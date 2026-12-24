package com.sss.cryptoeconomy;

import com.sss.cryptoexchange.economy.ExchangeMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuConstructor;

/** Replace one laptop window with another without briefly returning the client to gameplay. */
public final class LaptopMenuProvider implements MenuProvider {
    private final MenuConstructor constructor;
    private final Component title;
    private final boolean preserveCursor;

    LaptopMenuProvider(MenuConstructor constructor, Component title, boolean preserveCursor) {
        this.constructor = constructor;
        this.title = title;
        this.preserveCursor = preserveCursor;
    }

    public static MenuProvider forLaptop(ServerPlayer player, boolean laptopDestination,
                                         MenuConstructor constructor, Component title) {
        AbstractContainerMenu current = player.containerMenu;
        boolean laptopSource = current instanceof LaptopMenu || current instanceof LaptopGamblingMenu
                || current instanceof MiningPayoutMenu
                || current instanceof ExchangeMenu exchange && exchange.fromLaptop();
        return new LaptopMenuProvider(constructor, title, laptopDestination && laptopSource);
    }

    @Override public Component getDisplayName() { return title; }

    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return constructor.createMenu(id, inventory, player);
    }

    @Override public boolean shouldTriggerClientSideContainerClosingOnOpen() {
        // NeoForge still runs ServerPlayer.doCloseContainer(), including the normal
        // removal/event/slot cleanup, but omits the intermediate client close packet.
        // True closures and unrelated containers keep vanilla mouse-grab behavior.
        return !preserveCursor;
    }
}
