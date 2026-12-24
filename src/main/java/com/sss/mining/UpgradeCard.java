package com.sss.mining;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.ItemStack;

/** Native mining upgrade. Each card is accepted only in its assigned internal slot. */
final class UpgradeCard extends Item {
    static final int FIRST=6, END=9;
    private final int slot;

    UpgradeCard(int slot){
        super(new Item.Properties().setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ITEM,Mining.id(UpgradeInventory.path(slot)))));
        this.slot=slot;
    }
    @Override public InteractionResult useOn(UseOnContext context){
        var player=context.getPlayer();
        var level=context.getLevel();
        var pos=context.getClickedPos();
        var state=level.getBlockState(pos);
        if(player==null||player.isSpectator()||!player.isShiftKeyDown()||!(state.getBlock() instanceof Rack))
            return InteractionResult.PASS;
        if(level.isClientSide())return InteractionResult.SUCCESS;
        if(state.getBlock() instanceof ServerRack&&ServerRack.upper(state))pos=pos.below();
        if(!(player instanceof ServerPlayer server)||!(level.getBlockEntity(pos) instanceof Rig rig))
            return InteractionResult.CONSUME;
        if(!rig.canAccess(server)){
            server.sendSystemMessage(Mining.tr("denied"),true);
            return InteractionResult.CONSUME;
        }
        var held=context.getItemInHand();
        int installed=rig.io.installFromHand(held);
        if(installed>0){
            if(!server.getAbilities().instabuild)held.shrink(installed);
            server.getInventory().setChanged();
            server.containerMenu.broadcastChanges();
            server.sendSystemMessage(Component.translatableWithFallback("crypto_mining.quick_upgrade_installed",
                    "Upgrades installed: %s",installed),true);
        }else server.sendSystemMessage(Component.translatableWithFallback("crypto_mining.quick_upgrade_full",
                "There is no room for this upgrade."),true);
        return InteractionResult.CONSUME;
    }

    static int slotOf(ItemStack stack){
        return !stack.isEmpty()&&stack.getItem() instanceof UpgradeCard card?card.slot:-1;
    }
}
