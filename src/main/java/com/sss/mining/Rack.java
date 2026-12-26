package com.sss.mining;

import net.minecraft.core.*;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkHooks;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

class Rack extends Block implements EntityBlock {
    static final DirectionProperty FACE=BlockStateProperties.HORIZONTAL_FACING;
    static final IntegerProperty LED=IntegerProperty.create("led",0,2);
    private final boolean asic;
    Rack(){this(false);}
    Rack(boolean asic){this(asic,false);}
    Rack(boolean asic,boolean tall){
        super(properties(tall));
        this.asic=asic;
        registerDefaultState(defaultBlockState().setValue(FACE,Direction.NORTH).setValue(LED,0));
    }
    private static Properties properties(boolean tall){
        Properties p=Properties.of().strength(3,6).sound(SoundType.METAL).noOcclusion().requiresCorrectToolForDrops();
        return tall?p.pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK):p;
    }
    @Override public MutableComponent getName(){
        return super.getName().withStyle(asic?ChatFormatting.GOLD:ChatFormatting.GREEN);
    }
    protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACE,LED);}
    public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(FACE,c.getHorizontalDirection().getOpposite());}
    public BlockState rotate(BlockState s,Rotation r){return s.setValue(FACE,r.rotate(s.getValue(FACE)));}
    public BlockState mirror(BlockState s,Mirror m){return rotate(s,m.getRotation(s.getValue(FACE)));}
    public BlockEntity newBlockEntity(BlockPos pos,BlockState s){return new Rig(pos,s);}
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> t){
        if(t!=Mining.TYPE.get())return null;
        return l.isClientSide?(w,p,b,e)->Client.sound((Rig)e):(w,p,b,e)->((Rig)e).tick();
    }
    public void setPlacedBy(Level l,BlockPos p,BlockState s,LivingEntity entity,ItemStack stack){
        if(!l.isClientSide&&l.getBlockEntity(p) instanceof Rig r){
            if(entity instanceof Player player&&r.owner==null){
                r.owner=r.recipient=player.getUUID();
                r.ownerName=r.name=player.getGameProfile().getName();
                r.changed();
            }
            var saved=BlockItem.getBlockEntityData(stack);
            r.bindIdentity(entity instanceof ServerPlayer&&saved!=null&&saved.hasUUID("Serial")
                    &&saved.getUUID("Serial").equals(r.serial));
        }
    }
    @Override public void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving){
        if(!level.isClientSide&&!state.is(next.getBlock())&&level.getBlockEntity(pos) instanceof Rig rig)
            rig.releaseIdentity();
        super.onRemove(state,level,pos,next,moving);
    }
    public InteractionResult use(BlockState s,Level l,BlockPos p,Player player,InteractionHand hand,BlockHitResult hit){
        if(player instanceof ServerPlayer sp&&l.getBlockEntity(p) instanceof Rig r){
            if(r.canAccess(sp))NetworkHooks.openScreen(sp,r,p);
            else sp.displayClientMessage(Mining.tr("denied"),true);
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
    @Override public void appendHoverText(ItemStack s,BlockGetter world,List<Component> out,TooltipFlag f){
        boolean tall=s.is(Mining.SERVER_RACK.get().asItem());
        if(asic){
            out.add(Mining.tr("hardware_asic").copy().withStyle(ChatFormatting.GRAY));
            if(Rules.configLoaded()){
                int mh=Rules.asicHash();
                out.add(Component.literal(mh+" MH/s   "+Rules.ASIC_FE+" FE/t"));
                if(world instanceof Level level&&level.isClientSide)Client.details(out,mh);
            }
        }else if(tall){
            out.add(Mining.tr("hardware_modules",6).copy().withStyle(ChatFormatting.AQUA));
            out.add(Component.literal("  ").append(Component.translatable(Mining.MODULE.get().getDescriptionId()))
                .withStyle(ChatFormatting.GRAY));
        }else{
            out.add(Mining.tr("hardware_gpus",6).copy().withStyle(ChatFormatting.AQUA));
            for(int i=0;i<Rules.GPUS.length;i+=3){
                var row=Component.literal("  ");
                for(int n=i;n<Math.min(i+3,Rules.GPUS.length);n++){
                    if(n>i)row.append(" / ");
                    row.append(Component.translatable("item."+Mining.ID+"."+Rules.GPUS[n]));
                }
                out.add(row.withStyle(ChatFormatting.GRAY));
            }
        }
        var t=BlockItem.getBlockEntityData(s);
        if(t==null)return;
        String owner=t.getString("OwnerName");
        if(!owner.isEmpty()){
            out.add(Mining.tr("tooltip.owner",coloredName(owner)).copy().withStyle(ChatFormatting.GRAY));
        }
        boolean publicAccess=t.getBoolean("Public");
        var access=Mining.tr(publicAccess?"security.public":"security.private").copy()
            .withStyle(publicAccess?ChatFormatting.GREEN:ChatFormatting.RED);
        out.add(Mining.tr("security.tooltip",access).copy().withStyle(ChatFormatting.GRAY));
        var energy=Component.literal(Math.max(0,t.getInt("Energy"))+" FE");
        if(Rules.configLoaded())energy.append(" / "+Rig.capacity(asic,tall)+" FE");
        out.add(Mining.tr("tooltip.stored_energy",energy.withStyle(ChatFormatting.GRAY)).copy()
            .withStyle(ChatFormatting.GREEN));
        String recipient=t.getString("Name");
        if(!recipient.isEmpty())out.add(Mining.tr("recipient",coloredName(recipient)).copy().withStyle(ChatFormatting.GRAY));
        if(!asic)appendInstalledParts(t,out,tall);
    }
    private static MutableComponent coloredName(String name){
        return Component.literal(name).withStyle(ChatFormatting.GREEN);
    }
    private static void appendInstalledParts(CompoundTag t,List<Component> out,boolean tall){
        int cards=0;
        var models=new LinkedHashMap<Gpu,Integer>();
        var upgrades=new ArrayList<ItemStack>();
        for(var entry:t.getCompound("Items").getList("Items",Tag.TAG_COMPOUND)){
            var itemTag=(CompoundTag)entry;
            int slot=itemTag.getInt("Slot");
            ItemStack item=InstalledSpeedData.read(itemTag);
            if(slot>=0&&slot<6&&item.getItem() instanceof Gpu gpu){
                cards++;
                models.merge(gpu,1,Integer::sum);
            }else if(slot>=6&&slot<9&&!item.isEmpty()){
                upgrades.add(item);
            }
        }
        var count=Component.literal(cards+"/6 "+(tall?Mining.tr("modules").getString():"GPU")).withStyle(ChatFormatting.GRAY);
        out.add(Mining.tr("tooltip.inventory",count).copy().withStyle(ChatFormatting.AQUA));
        models.forEach((gpu,amount)->out.add(partLine(gpu.getName(ItemStack.EMPTY),amount)));
        for(ItemStack item:upgrades)out.add(partLine(item.getHoverName(),item.getCount()));
    }
    private static Component partLine(Component name,int count){
        return Component.literal("  ").append(name).append(Component.literal(" x"+count).withStyle(ChatFormatting.GRAY));
    }
}
