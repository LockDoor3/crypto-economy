package com.sss.cryptoeconomy;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.SubscribeEvent;

@net.neoforged.fml.common.EventBusSubscriber(modid=CryptoEconomy.ID)
public final class MarketInterfaceBlock extends HorizontalDirectionalBlock implements EntityBlock {
    private final float hardness;
    private static final com.mojang.serialization.MapCodec<MarketInterfaceBlock> CODEC=com.mojang.serialization.Codec.FLOAT.fieldOf("hardness").xmap(MarketInterfaceBlock::new,b->b.hardness);
    @Override protected com.mojang.serialization.MapCodec<? extends HorizontalDirectionalBlock> codec(){return CODEC;}
    MarketInterfaceBlock(){this(3f);}
    MarketInterfaceBlock(float hardness){
        super(Properties.of().strength(hardness,6).sound(SoundType.METAL));
        this.hardness=hardness;
        registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){builder.add(FACING);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext context){
        return defaultBlockState().setValue(FACING,context.getHorizontalDirection().getOpposite());
    }
    @Override public BlockState rotate(BlockState state,Rotation rotation){
        return state.setValue(FACING,rotation.rotate(state.getValue(FACING)));
    }
    @Override public BlockState mirror(BlockState state,Mirror mirror){
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new MarketInterfaceEntity(pos,state);}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type){
        if(!(level instanceof ServerLevel)||type!=CryptoEconomy.MARKET_ENTITY.get())return null;
        return (world,pos,current,entity)->{if(entity instanceof MarketInterfaceEntity market)market.tick((ServerLevel)world);};
    }
    @Override protected java.util.List<ItemStack> getDrops(BlockState state,net.minecraft.world.level.storage.loot.LootParams.Builder params){
        var drops=super.getDrops(state,params);
        if(params.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY)
                instanceof MarketInterfaceEntity market)
            for(var stack:drops)if(stack.is(asItem()))market.rememberDroppedOwner(stack);
        return drops;
    }
    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity placer,ItemStack stack){
        super.setPlacedBy(level,pos,state,placer,stack);
        if(placer instanceof ServerPlayer player&&level.getBlockEntity(pos) instanceof MarketInterfaceEntity market)
            market.setOwner(player);
    }
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit){
        return interact(state,level,pos,player,InteractionHand.MAIN_HAND,hit);
    }
    @Override protected net.minecraft.world.ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,Player player,InteractionHand hand,BlockHitResult hit){
        return switch(interact(state,level,pos,player,hand,hit)){
            case SUCCESS -> net.minecraft.world.ItemInteractionResult.SUCCESS;
            case CONSUME -> net.minecraft.world.ItemInteractionResult.CONSUME;
            case CONSUME_PARTIAL -> net.minecraft.world.ItemInteractionResult.CONSUME_PARTIAL;
            case FAIL -> net.minecraft.world.ItemInteractionResult.FAIL;
            default -> net.minecraft.world.ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        };
    }
    private InteractionResult interact(BlockState state,Level level,BlockPos pos,Player player,
                                           InteractionHand hand,BlockHitResult hit){
        if(player.isSpectator())return InteractionResult.PASS;
        if(player instanceof ServerPlayer user&&level.getBlockEntity(pos) instanceof MarketInterfaceEntity market){
            if(!market.isOwner(user)){
                user.displayClientMessage(Component.translatable("crypto_economy.market.owner_denied",
                        market.ownerDisplay(user)),true);
                return InteractionResult.CONSUME;
            }
            user.openMenu(new SimpleMenuProvider((id,inv,p)->new MarketInterfaceMenu(id,inv,market),
                    getName()),pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    private static Component ownerLine(MarketInterfaceEntity market,ServerPlayer player){
        return Component.translatable("crypto_economy.market.owner_label",market.ownerDisplay(player));
    }

    @SubscribeEvent
    public static void onMarketMining(PlayerInteractEvent.LeftClickBlock event){
        if(event.getAction()!=PlayerInteractEvent.LeftClickBlock.Action.START
                ||!(event.getEntity() instanceof ServerPlayer player)||player.isSpectator()
                ||!(event.getLevel().getBlockState(event.getPos()).getBlock() instanceof MarketInterfaceBlock)
                ||!(event.getLevel().getBlockEntity(event.getPos()) instanceof MarketInterfaceEntity market))return;
        player.displayClientMessage(ownerLine(market,player),true);
        if(!market.canBreak(player))event.setCanceled(true);
    }

    @Override public boolean onDestroyedByPlayer(BlockState state,Level level,BlockPos pos,Player player,
                                                  boolean harvest,net.minecraft.world.level.material.FluidState fluid){
        if(level instanceof ServerLevel&&level.getBlockEntity(pos) instanceof MarketInterfaceEntity market
                &&(market.hasPendingTrade()||!market.canBreak(player)))return false;
        return super.onDestroyedByPlayer(state,level,pos,player,harvest,fluid);
    }
    @Override public float getExplosionResistance(BlockState state,net.minecraft.world.level.BlockGetter level,
                                                   BlockPos pos,net.minecraft.world.level.Explosion explosion){
        return level.getBlockEntity(pos) instanceof MarketInterfaceEntity market&&market.hasPendingTrade()
                ? 3600000f:super.getExplosionResistance(state,level,pos,explosion);
    }
    @Override public void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving){
        if(state.getBlock()!=next.getBlock()&&level instanceof ServerLevel server
                &&level.getBlockEntity(pos) instanceof MarketInterfaceEntity market)market.dropInventory(server);
        super.onRemove(state,level,pos,next,moving);
    }
    @Override public net.minecraft.world.level.material.PushReaction getPistonPushReaction(BlockState state){
        return net.minecraft.world.level.material.PushReaction.BLOCK;
    }
}
