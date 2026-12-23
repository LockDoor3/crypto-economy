package com.sss.cryptoeconomy;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkHooks;

/** Real container identity for a laptop-hosted Gambling screen; bets retain their own network protocol. */
public final class LaptopGamblingMenu extends AbstractContainerMenu {
    private final Player owner;
    private final LaptopOrigin origin;
    private LaptopDisplayApp displayApp=LaptopDisplayApp.GAMBLING;
    LaptopDisplayApp displayApp() { return displayApp; }

    public static int displayButton(int section) { return LaptopDisplayApp.gameButton(section); }

    private LaptopGamblingMenu(int id, Inventory inventory, LaptopOrigin origin) {
        super(type(), id);
        owner = inventory.player;
        this.origin = origin;
    }

    public static MenuType<LaptopGamblingMenu> type() { return CryptoEconomy.LAPTOP_GAMES_MENU.get(); }

    static LaptopGamblingMenu fromNetwork(int id, Inventory inventory, FriendlyByteBuf ignored) {
        return new LaptopGamblingMenu(id, inventory, null);
    }

    public static LaptopGamblingMenu open(ServerPlayer player, LaptopOrigin origin) {
        if (origin == null || !origin.valid(player)) return null;
        NetworkHooks.openScreen(player, new SimpleMenuProvider(
                (id, inventory, ignored) -> new LaptopGamblingMenu(id, inventory, origin),
                Component.translatable("gambling.open")));
        if (player.containerMenu instanceof LaptopGamblingMenu menu && menu.origin == origin) {
            origin.keepOn(player);
            return menu;
        }
        return null;
    }

    boolean at(ServerLevel level, BlockPos pos) { return origin != null && origin.at(level, pos); }

    @Override public boolean stillValid(Player player) {
        return owner == player && player.isAlive()
                && (!(player instanceof ServerPlayer server) || origin != null && origin.valid(server));
    }

    @Override public boolean clickMenuButton(Player player, int action) {
        if (!(player instanceof ServerPlayer server) || server.containerMenu != this || !stillValid(server)) return false;
        if (action == LaptopOrigin.HOME_BUTTON) return origin.returnHome(server, this);
        var selected=LaptopDisplayApp.forGameButton(action);
        if(selected==null)return false;
        displayApp=selected;
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
}
