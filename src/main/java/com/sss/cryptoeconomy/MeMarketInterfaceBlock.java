package com.sss.cryptoeconomy;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

@EventBusSubscriber(modid=CryptoEconomy.ID)
final class MeMarketInterfaceBlock extends Block implements EntityBlock {
    MeMarketInterfaceBlock(BlockBehaviour.Properties properties) {
        super(properties.strength(3f, 6f).sound(SoundType.METAL).pushReaction(PushReaction.BLOCK));
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new MeMarketInterfaceEntity(pos, state); }

    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level instanceof ServerLevel && level.getBlockEntity(pos) instanceof MeMarketInterfaceEntity market)
            market.placedBy(placer instanceof ServerPlayer player && !(player instanceof net.neoforged.neoforge.common.util.FakePlayer) ? player : null);
    }

    private static void ownerLine(MeMarketInterfaceEntity market, ServerPlayer player) {
        if (player.connection != null) player.sendSystemMessage(Component.translatable("crypto_economy.market.owner_label", market.ownerDisplay(player)), true);
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isSpectator() || !player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof MeMarketInterfaceEntity market) {
            if (!market.isOwner(sp)) {
                if (sp.connection != null) sp.sendSystemMessage(Component.translatable("crypto_economy.market.owner_denied", market.ownerDisplay(sp)), true);
            } else if (market.toggleBuying(sp)) {
                if (sp.connection != null) sp.sendSystemMessage(Component.translatable(market.buyingEnabled()
                        ? "crypto_economy.me_market.buy_enabled" : "crypto_economy.me_market.buy_disabled")
                        .withStyle(market.buyingEnabled() ? net.minecraft.ChatFormatting.GREEN : net.minecraft.ChatFormatting.RED), true);
            } else if (sp.connection != null) {
                sp.sendSystemMessage(Component.translatable("crypto_economy.me_market.server_disabled"), true);
            }
        }
        return level.isClientSide ? InteractionResult.SUCCESS : InteractionResult.CONSUME;
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                     Player player, InteractionHand hand, BlockHitResult hit) {
        // Preserve the item's normal placement/use (Storage Bus, cables, tools).
        // Only a genuinely empty main-hand click with no offhand item opts in/out.
        return hand == InteractionHand.MAIN_HAND && stack.isEmpty() && player.getOffhandItem().isEmpty()
                ? ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION : ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
    }

    @SubscribeEvent
    public static void onMining(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START
                || !(event.getEntity() instanceof ServerPlayer sp) || sp.isSpectator()
                || !(event.getLevel().getBlockState(event.getPos()).getBlock() instanceof MeMarketInterfaceBlock)
                || !(event.getLevel().getBlockEntity(event.getPos()) instanceof MeMarketInterfaceEntity market)) return;
        ownerLine(market, sp);
        if (!market.canBreak(sp)) event.setCanceled(true);
    }

    @Override public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player,
                                                boolean harvest, net.minecraft.world.level.material.FluidState fluid) {
        return !(level instanceof ServerLevel && level.getBlockEntity(pos) instanceof MeMarketInterfaceEntity market
                && !market.canBreak(player))
                && super.onDestroyedByPlayer(state, level, pos, player, harvest, fluid);
    }

    @Override protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        var drops = super.getDrops(state, params);
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof MeMarketInterfaceEntity market
                && market.owner() != null)
            for (var drop : drops) if (drop.is(CryptoEconomy.ME_MARKET_ITEM.get()))
                MarketItemOwner.remember(drop, market.owner(), market.ownerName());
        return drops;
    }

}
