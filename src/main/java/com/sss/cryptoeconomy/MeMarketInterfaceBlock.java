package com.sss.cryptoeconomy;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

@Mod.EventBusSubscriber(modid=CryptoEconomy.ID)
final class MeMarketInterfaceBlock extends Block implements EntityBlock {
    MeMarketInterfaceBlock() { super(Properties.of().strength(3f, 6f).sound(SoundType.METAL)); }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new MeMarketInterfaceEntity(pos, state); }

    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level instanceof ServerLevel && level.getBlockEntity(pos) instanceof MeMarketInterfaceEntity market)
            market.placedBy(placer instanceof ServerPlayer player && !(player instanceof FakePlayer) ? player : null);
    }

    private static void ownerLine(MeMarketInterfaceEntity market, ServerPlayer player) {
        if (player.connection != null)
            player.displayClientMessage(Component.translatable("crypto_economy.market.owner_label", market.ownerDisplay(player)), true);
    }

    @Override public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                            InteractionHand hand, BlockHitResult hit) {
        // Forge 1.20.1 calls Block.use before item placement. PASS when either hand is
        // occupied or the offhand was selected; don't accidentally consume cable placement.
        if (hand != InteractionHand.MAIN_HAND || player.isSpectator() || !player.getMainHandItem().isEmpty()
                || !player.getOffhandItem().isEmpty()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof MeMarketInterfaceEntity market) {
            if (!market.isOwner(sp)) {
                if (sp.connection != null)
                    sp.displayClientMessage(Component.translatable("crypto_economy.market.owner_denied", market.ownerDisplay(sp)), true);
            } else if (market.toggleBuying(sp)) {
                if (sp.connection != null) sp.displayClientMessage(Component.translatable(market.buyingEnabled()
                        ? "crypto_economy.me_market.buy_enabled" : "crypto_economy.me_market.buy_disabled")
                        .withStyle(market.buyingEnabled() ? net.minecraft.ChatFormatting.GREEN : net.minecraft.ChatFormatting.RED), true);
            } else if (sp.connection != null) {
                sp.displayClientMessage(Component.translatable("crypto_economy.me_market.server_disabled"), true);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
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

    @Override public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        var drops = super.getDrops(state, params);
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof MeMarketInterfaceEntity market
                && market.owner() != null)
            for (var drop : drops) if (drop.is(CryptoEconomy.ME_MARKET_ITEM.get()))
                MarketItemOwner.remember(drop, market.owner(), market.ownerName());
        return drops;
    }

    @Override public PushReaction getPistonPushReaction(BlockState state) { return PushReaction.BLOCK; }
}
