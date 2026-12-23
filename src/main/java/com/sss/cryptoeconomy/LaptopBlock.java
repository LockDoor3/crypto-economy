package com.sss.cryptoeconomy;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

@net.neoforged.fml.common.EventBusSubscriber(modid=CryptoEconomy.ID,bus=net.neoforged.fml.common.EventBusSubscriber.Bus.GAME)
public final class LaptopBlock extends HorizontalDirectionalBlock implements EntityBlock {
    private static final com.mojang.serialization.MapCodec<LaptopBlock> CODEC=com.mojang.serialization.MapCodec.unit(LaptopBlock::new);
    @Override protected com.mojang.serialization.MapCodec<? extends HorizontalDirectionalBlock> codec(){return CODEC;}
    private static final BooleanProperty OPEN=BooleanProperty.create("open");
    static final IntegerProperty POWER=IntegerProperty.create("power",0,LaptopScreenCycle.SHUTDOWN);
    // Match the physical lid in the three open baked models.
    private static final double HINGE_Y=1.30,HINGE_BACK=11.90,LID_LENGTH=9.86,LID_HALF_THICKNESS=.25;
    private static final double LID_TILT=Math.PI/8;
    private static final VoxelShape CLOSED_NORTH=closedShape(Direction.NORTH);
    private static final VoxelShape CLOSED_SOUTH=closedShape(Direction.SOUTH);
    private static final VoxelShape CLOSED_EAST=closedShape(Direction.EAST);
    private static final VoxelShape CLOSED_WEST=closedShape(Direction.WEST);
    private static final VoxelShape NORTH=openShape(Direction.NORTH);
    private static final VoxelShape SOUTH=openShape(Direction.SOUTH);
    private static final VoxelShape EAST=openShape(Direction.EAST);
    private static final VoxelShape WEST=openShape(Direction.WEST);

    private static VoxelShape orientedBox(Direction facing,double x0,double y0,double z0,double x1,double y1,double z1){
        return switch(facing){
            case EAST->Block.box(16-z1,y0,x0,16-z0,y1,x1);
            case SOUTH->Block.box(16-x1,y0,16-z1,16-x0,y1,16-z0);
            case WEST->Block.box(z0,y0,16-x1,z1,y1,16-x0);
            default->Block.box(x0,y0,z0,x1,y1,z1);
        };
    }

    private static VoxelShape closedShape(Direction facing){
        return orientedBox(facing,.5,0,1.5,15.5,1.58,12.73);
    }

    private static VoxelShape openShape(Direction facing){
        VoxelShape shape=orientedBox(facing,.5,0,1.5,15.5,1.28,12.73);
        double slopeY=Math.cos(LID_TILT),slopeBack=Math.sin(LID_TILT);
        // Use thin bands bounded by the rotated corners, rather than a solid box behind the lid.
        int bands=7;
        for(int i=0;i<bands;i++){
            double a=LID_LENGTH*i/bands,b=LID_LENGTH*(i+1)/bands;
            double y0=HINGE_Y+a*slopeY-LID_HALF_THICKNESS*slopeBack;
            double y1=HINGE_Y+b*slopeY+LID_HALF_THICKNESS*slopeBack;
            double z0=HINGE_BACK+a*slopeBack-LID_HALF_THICKNESS*slopeY;
            double z1=HINGE_BACK+b*slopeBack+LID_HALF_THICKNESS*slopeY;
            shape=Shapes.or(shape,orientedBox(facing,.68,y0,z0,15.32,y1,z1));
        }
        return shape;
    }

    LaptopBlock(){
        super(BlockBehaviour.Properties.of().strength(0.665f,2).sound(SoundType.METAL).noOcclusion()
                .lightLevel(state->!state.getValue(OPEN)||state.getValue(POWER)==LaptopScreenCycle.OFF?0:
                        state.getValue(POWER)==LaptopScreenCycle.ON?5:2));
        registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH).setValue(OPEN,false).setValue(POWER,0));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){
        builder.add(FACING,OPEN,POWER);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context){
        return defaultBlockState().setValue(FACING,context.getHorizontalDirection().getOpposite());
    }
    @Override public BlockState rotate(BlockState state,Rotation rotation){
        return state.setValue(FACING,rotation.rotate(state.getValue(FACING)));
    }
    @Override public BlockState mirror(BlockState state,Mirror mirror){
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }
    @Override public VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext ctx){
        if(!state.getValue(OPEN))return switch(state.getValue(FACING)){case EAST->CLOSED_EAST;case SOUTH->CLOSED_SOUTH;case WEST->CLOSED_WEST;default->CLOSED_NORTH;};
        return switch(state.getValue(FACING)){case EAST->EAST;case SOUTH->SOUTH;case WEST->WEST;default->NORTH;};
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){
        return new LaptopFinish(pos,state);
    }
    @Override public ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader level,BlockPos pos,BlockState state){
        ItemStack picked=super.getCloneItemStack(level,pos,state);
        if(level.getBlockEntity(pos) instanceof LaptopFinish finish)finish.decorateItem(picked);
        return picked;
    }
    @Override protected java.util.List<ItemStack> getDrops(BlockState state,net.minecraft.world.level.storage.loot.LootParams.Builder params){
        var drops=super.getDrops(state,params);
        if(params.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY) instanceof LaptopFinish finish)
            for(var stack:drops)if(stack.is(CryptoEconomy.LAPTOP.get()))finish.decorateItem(stack);
        return drops;
    }
    static boolean isOpen(BlockState state){
        return state.getBlock() instanceof LaptopBlock&&state.getValue(OPEN);
    }

    // Forge otherwise gives held items priority on secondary use, even on our lid.
    @SubscribeEvent public static void onSneakUseLaptop(PlayerInteractEvent.RightClickBlock event){
        if(!event.getEntity().isShiftKeyDown()||event.getHand()!=InteractionHand.MAIN_HAND
                ||!(event.getLevel().getBlockState(event.getPos()).getBlock() instanceof LaptopBlock))return;
        event.setUseBlock(net.neoforged.neoforge.common.util.TriState.TRUE);
        event.setUseItem(net.neoforged.neoforge.common.util.TriState.FALSE);
    }

    @Override public void appendHoverText(ItemStack stack,net.minecraft.world.item.Item.TooltipContext level,List<Component> lines,TooltipFlag flags){
        super.appendHoverText(stack,level,lines,flags);
        lines.add(Component.translatable("crypto_economy.laptop.open_hint").withStyle(ChatFormatting.GRAY));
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
        if(player.isShiftKeyDown()){
            if(hand!=InteractionHand.MAIN_HAND)return InteractionResult.PASS;
            if(level instanceof ServerLevel server){
                server.setBlock(pos,state.setValue(OPEN,!state.getValue(OPEN)).setValue(POWER,0),Block.UPDATE_CLIENTS);
                if(level.getBlockEntity(pos) instanceof LaptopFinish finish)finish.updateDisplayApp(LaptopDisplayApp.DESKTOP);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        ItemStack held=player.getItemInHand(hand);
        if(held.is(Items.WATER_BUCKET)){
            if(player.mayBuild()&&level instanceof ServerLevel server
                    &&server.getBlockEntity(pos) instanceof LaptopFinish finish&&finish.resetAppearance()){
                server.playSound(null,pos,net.minecraft.sounds.SoundEvents.BUCKET_EMPTY,
                        net.minecraft.sounds.SoundSource.BLOCKS,.7f,1.08f);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if((held.getItem() instanceof DyeItem||held.is(Items.GLOW_INK_SAC)||held.is(Items.GOLD_NUGGET))
                &&player.mayBuild()){
            if(level instanceof ServerLevel server){
                // Old worlds may already contain the laptop block without a finish entity.
                LaptopFinish finish;
                if(server.getBlockEntity(pos) instanceof LaptopFinish existing)finish=existing;
                else{
                    finish=new LaptopFinish(pos,state);
                    server.setBlockEntity(finish);
                }
                boolean changed;
                if(held.getItem() instanceof DyeItem dye)changed=finish.applyDye(dye);
                else if(held.is(Items.GOLD_NUGGET))changed=finish.applyGold();
                else changed=finish.enableRgb();
                if(changed&&!player.getAbilities().instabuild)held.shrink(1);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        // Consume an ordinary interaction with the closed laptop, without opening apps.
        if(!state.getValue(OPEN))return InteractionResult.sidedSuccess(level.isClientSide);
        if(level instanceof ServerLevel&&player instanceof ServerPlayer user){
            LaptopMenu.openLauncher(user,pos,true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    // Called after Forge has installed a menu anchored to this laptop, including /shop.
    static void keepScreenOn(ServerLevel level,BlockPos pos){
        BlockState state=level.getBlockState(pos);
        if(!isOpen(state))return;
        LaptopFinish finish;
        if(level.getBlockEntity(pos) instanceof LaptopFinish existing)finish=existing;
        else{
            finish=new LaptopFinish(pos,state);
            level.setBlockEntity(finish);
        }
        updateScreen(level,pos,state,finish,true);
    }

    private static void updateScreen(ServerLevel level,BlockPos pos,BlockState state,LaptopFinish finish,boolean viewer){
        int next=finish.screenCycle().advance(state.getValue(POWER),viewer,level.getGameTime());
        if(state.getValue(POWER)!=next)level.setBlock(pos,state.setValue(POWER,next),Block.UPDATE_CLIENTS);
        if(next!=LaptopScreenCycle.OFF)level.scheduleTick(pos,state.getBlock(),1);
    }

    // Null means nobody is viewing; DESKTOP is an active viewer at the launcher.
    private static LaptopDisplayApp viewedApp(ServerLevel level,BlockPos pos){
        LaptopDisplayApp current=null;
        for(ServerPlayer player:level.players()){
            LaptopDisplayApp next=null;
            if(player.containerMenu instanceof LaptopMenu laptop&&laptop.at(pos)&&laptop.stillValid(player))next=laptop.displayApp();
            else if(player.containerMenu instanceof MiningPayoutMenu payout&&payout.at(pos)&&payout.stillValid(player))next=LaptopDisplayApp.MINING;
            else if(player.containerMenu instanceof LaptopGamblingMenu games&&games.at(level,pos)&&games.stillValid(player))next=games.displayApp();
            else if(player.containerMenu instanceof com.sss.cryptoexchange.economy.ExchangeMenu exchange
                    &&exchange.atLaptop(level,pos)&&exchange.stillValid(player))next=LaptopDisplayApp.EXCHANGE;
            if(next!=null&&(current==null||current==LaptopDisplayApp.DESKTOP))current=next;
            if(current!=null&&current!=LaptopDisplayApp.DESKTOP)break;
        }
        return current;
    }

    @Override public void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random){
        if(!state.getValue(OPEN)||state.getValue(POWER)==LaptopScreenCycle.OFF)return;
        // Observe actual menus after opening/closing callbacks have completed.
        // Idle laptops never tick, and tab switches do not appear as a loss of viewers.
        if(level.getBlockEntity(pos) instanceof LaptopFinish finish){
            var app=viewedApp(level,pos);
            updateScreen(level,pos,state,finish,app!=null);
            finish.updateDisplayApp(app==null?LaptopDisplayApp.DESKTOP:app);
        }
        else level.setBlock(pos,state.setValue(POWER,LaptopScreenCycle.OFF),Block.UPDATE_CLIENTS);
    }
}
