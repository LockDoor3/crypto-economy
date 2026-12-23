package com.sss.cryptoeconomy;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** Origin captured only by the server's laptop menu; the client never supplies a return position. */
public final class LaptopOrigin {
    public static final int HOME_BUTTON = 1;

    private final ServerLevel level;
    private final BlockPos pos;

    LaptopOrigin(ServerLevel level, BlockPos pos) {
        this.level = level;
        this.pos = pos == null ? null : pos.immutable();
    }

    public static LaptopOrigin captureRealty(ServerPlayer player) {
        return LaptopMenu.captureRealtyOrigin(player);
    }

    public net.minecraft.world.phys.Vec3 realtyPreviewCenter(net.minecraft.world.phys.Vec3 fallback) {
        return pos==null?fallback:net.minecraft.world.phys.Vec3.atCenterOf(pos);
    }

    public BlockPos realtyPlacementAnchor() {
        if(pos==null)return null;
        var above=pos.above();
        return level.isInWorldBounds(above)&&level.getWorldBorder().isWithinBounds(above)?above:null;
    }

    public void reopenAfterRealty(ServerPlayer player) {
        if(player.containerMenu==player.inventoryMenu&&valid(player))LaptopMenu.openLauncher(player,pos);
    }

    /** The hologram can be moved away from its laptop, but not used after that laptop closes/disappears. */
    public boolean previewValid(ServerPlayer player) {
        return player.isAlive()&&!player.isSpectator()&&player.serverLevel()==level&&(pos==null?LaptopMenu.canUse(player,null):
                  level.hasChunkAt(pos)&&LaptopBlock.isOpen(level.getBlockState(pos)));
    }

    public boolean valid(ServerPlayer player) {
        return player.serverLevel() == level && LaptopMenu.canUse(player, pos);
    }

    public boolean at(ServerLevel level, BlockPos pos) { return this.level == level && this.pos != null && this.pos.equals(pos); }

    public void keepOn(ServerPlayer player) {
        if (pos != null && valid(player)) LaptopBlock.keepScreenOn(level, pos);
    }

    public boolean returnHome(ServerPlayer player, AbstractContainerMenu app) {
        if (player.containerMenu != app) return false;
        if (!valid(player)) {
            player.closeContainer();
            return false;
        }
        // Open the existing laptop launcher without starting the physical laptop/splash again.
        LaptopMenu.openLauncher(player, pos);
        return true;
    }
}
