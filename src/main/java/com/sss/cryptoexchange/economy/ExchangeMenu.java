package com.sss.cryptoexchange.economy;

import com.sss.cryptoexchange.CryptoExchange;
import com.sss.cryptoeconomy.LaptopOrigin;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Server-owned Exchange session. There are no inventory slots or client-held balances. */
public final class ExchangeMenu extends AbstractContainerMenu {
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, CryptoExchange.LEGACY_ID);
    public static final RegistryObject<MenuType<ExchangeMenu>> TYPE =
            MENUS.register("exchange", () -> IForgeMenuType.create((id, inventory, data) -> new ExchangeMenu(id, inventory, null, data.readBoolean())));

    private final Player owner;
    private final LaptopOrigin origin;
    private final boolean fromLaptop;

    private ExchangeMenu(int id, Inventory inventory, LaptopOrigin origin, boolean fromLaptop) {
        super(TYPE.get(), id);
        owner = inventory.player;
        this.origin = origin;
        this.fromLaptop = fromLaptop;
    }

    public boolean fromLaptop() { return fromLaptop; }

    /** Standalone command sessions have no laptop return target. */
    public static boolean open(ServerPlayer player) { return open(player, null); }

    public static boolean open(ServerPlayer player, LaptopOrigin origin) {
        if (!player.isAlive() || player.server.getPlayerList().getPlayer(player.getUUID()) != player
                || EconomyLifecycle.get(player.server) == null || (origin != null && !origin.valid(player))) return false;
        NetworkHooks.openScreen(player, new SimpleMenuProvider(
                (id, inventory, ignored) -> new ExchangeMenu(id, inventory, origin, origin != null),
                Component.translatable("gui.crypto_exchange.open")),
                buffer -> buffer.writeBoolean(origin != null));
        if (!(player.containerMenu instanceof ExchangeMenu menu) || menu.origin != origin) return false;
        if (origin != null) origin.keepOn(player);
        return true;
    }

    public boolean atLaptop(ServerLevel level, BlockPos pos) { return origin != null && origin.at(level, pos); }

    @Override public boolean clickMenuButton(Player player, int action) {
        return action == LaptopOrigin.HOME_BUTTON && player instanceof ServerPlayer server && owner == player
                && origin != null && origin.returnHome(server, this);
    }

    @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }

    @Override public boolean stillValid(Player player) {
        return owner == player && player.isAlive()
                && (!(player instanceof ServerPlayer server) || origin == null || origin.valid(server));
    }
}