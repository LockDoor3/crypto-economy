package com.sss.mining;

import net.minecraft.core.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;

final class ServerRack extends Rack {
    static final EnumProperty<DoubleBlockHalf> HALF=BlockStateProperties.DOUBLE_BLOCK_HALF;
    ServerRack(){super(false,true);registerDefaultState(defaultBlockState().setValue(HALF,DoubleBlockHalf.LOWER));}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){
        super.createBlockStateDefinition(b);b.add(HALF);
    }
    static boolean upper(BlockState s){return s.getValue(HALF)==DoubleBlockHalf.UPPER;}
    private boolean matches(BlockState s,boolean top){return s.is(this)&&upper(s)==top;}
    @Override public BlockState getStateForPlacement(BlockPlaceContext c){
        BlockPos top=c.getClickedPos().above();
        return top.getY()<=c.getLevel().getMaxY()&&c.getLevel().getBlockState(top).canBeReplaced(c)
            ?super.getStateForPlacement(c):null;
    }
    @Override public void setPlacedBy(Level l,BlockPos p,BlockState s,LivingEntity entity,ItemStack stack){
        if(!l.isClientSide())l.setBlock(p.above(),s.setValue(HALF,DoubleBlockHalf.UPPER),Block.UPDATE_ALL);
        super.setPlacedBy(l,p,s,entity,stack);
    }
    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return upper(s)?new ServerRackTop(p,s):super.newBlockEntity(p,s);}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> t){
        return upper(s)?null:super.getTicker(l,s,t);
    }
    @Override public InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player player,BlockHitResult hit){
        if(upper(s)){p=p.below();s=l.getBlockState(p);}
        return matches(s,false)?super.useWithoutItem(s,l,p,player,hit):InteractionResult.PASS;
    }
    @Override public BlockState updateShape(BlockState s,LevelReader l,net.minecraft.world.level.ScheduledTickAccess ticks,BlockPos p,Direction d,BlockPos other,BlockState neighbor,net.minecraft.util.RandomSource random){
        boolean top=upper(s);
        if(d==(top?Direction.DOWN:Direction.UP)&&!matches(neighbor,!top))return Blocks.AIR.defaultBlockState();
        return super.updateShape(s,l,ticks,p,d,other,neighbor,random);
    }
    @Override public BlockState playerWillDestroy(Level l,BlockPos p,BlockState s,Player player){
        if(!l.isClientSide()&&upper(s)){
            BlockPos base=p.below();BlockState lower=l.getBlockState(base);
            if(matches(lower,false)){
                if(!player.isCreative()&&player.hasCorrectToolForDrops(lower))
                    Block.dropResources(lower,l,base,l.getBlockEntity(base),player,player.getMainHandItem());
                l.setBlock(base,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
            }
        }
        return super.playerWillDestroy(l,p,s,player);
    }
}
