package com.sss.mining;

import com.sss.cryptoeconomy.PortNbt;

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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

class Rack extends Block implements EntityBlock {
    static final EnumProperty<Direction> FACE=BlockStateProperties.HORIZONTAL_FACING;
    static final IntegerProperty LED=IntegerProperty.create("led",0,2);
    private final boolean asic;
    Rack(){this(false);}
    Rack(boolean asic){this(asic,false);}
    Rack(boolean asic,boolean tall){
        super(properties(asic,tall));
        this.asic=asic;
        registerDefaultState(defaultBlockState().setValue(FACE,Direction.NORTH).setValue(LED,0));
    }
    private static Properties properties(boolean asic,boolean tall){
        Properties p=Properties.of().setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BLOCK,Mining.id(tall?"server_mining_rig":asic?"asic_rock":"basic_mining_rig"))).strength(3,6).sound(SoundType.METAL).noOcclusion().requiresCorrectToolForDrops();
        return tall?p.pushReaction(net.minecraft.world.level.material.PushReaction.IMMOVEABLE):p;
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
        return l.isClientSide()?(w,p,b,e)->Client.sound((Rig)e):(w,p,b,e)->((Rig)e).tick();
    }
    public void setPlacedBy(Level l,BlockPos p,BlockState s,LivingEntity entity,ItemStack stack){
        if(!l.isClientSide()&&l.getBlockEntity(p) instanceof Rig r){
            if(entity instanceof Player player&&r.owner==null){
                r.owner=r.recipient=player.getUUID();
                r.ownerName=r.name=player.getGameProfile().name();
                r.changed();
            }
            var saved=MiningStackData.blockEntity(stack);
            r.bindIdentity(entity instanceof ServerPlayer&&saved!=null&&PortNbt.hasUuid(saved,"Serial")
                    &&PortNbt.uuid(saved,"Serial").equals(r.serial));
        }
    }
    private static final java.util.Set<String> DROP_FIELDS=java.util.Set.of("Owner","OwnerName","To","Name","Items","Energy","Serial","Seq","Work","Paused","Remainders","Ticks","Coin","Mode","On","Public","UpgradeInput","UpgradeOutput","Install");
    @Override protected List<ItemStack> getDrops(BlockState state,net.minecraft.world.level.storage.loot.LootParams.Builder params){
        var drops=super.getDrops(state,params);
        if(params.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY) instanceof Rig rig){
            // Old copy_nbt loot functions populated BlockEntityTag. In 1.21 the same whitelist
            // belongs in BLOCK_ENTITY_DATA, not the unrelated CUSTOM_DATA component.
            var saved=rig.saveCustomOnly(params.getLevel().registryAccess());
            var payload=new CompoundTag();
            for(String key:DROP_FIELDS)if(saved.contains(key))payload.put(key,saved.get(key).copy());
            for(var stack:drops)if(stack.is(asItem()))stack.set(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA,net.minecraft.world.item.component.TypedEntityData.of(rig.getType(),payload.copy()));
        }
        return drops;
    }
    public InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player player,BlockHitResult hit){
        if(player instanceof ServerPlayer sp&&l.getBlockEntity(p) instanceof Rig r){
            if(r.canAccess(sp))sp.openMenu(r,p);
            else sp.sendOverlayMessage(Mining.tr("denied"));
        }
        return l.isClientSide()?InteractionResult.SUCCESS:InteractionResult.SUCCESS_SERVER;
    }
    public void appendHoverText(ItemStack s,Item.TooltipContext context,List<Component> out,TooltipFlag f){
        boolean tall=s.is(Mining.SERVER_RACK.get().asItem());
        if(asic){
            out.add(Mining.tr("hardware_asic").copy().withStyle(ChatFormatting.GRAY));
            if(Rules.configLoaded()){
                int mh=Rules.asicHash();
                out.add(Component.literal(mh+" MH/s   "+Rules.ASIC_FE+" FE/t"));
                if(context.registries()!=null&&net.neoforged.fml.loading.FMLEnvironment.getDist().isClient())Client.details(out,mh);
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
        var t=MiningStackData.blockEntity(s);
        if(t==null)return;
        String owner=t.getStringOr("OwnerName","");
        if(!owner.isEmpty()){
            out.add(Mining.tr("tooltip.owner",coloredName(owner)).copy().withStyle(ChatFormatting.GRAY));
        }
        boolean publicAccess=t.getBooleanOr("Public",false);
        var access=Mining.tr(publicAccess?"security.public":"security.private").copy()
            .withStyle(publicAccess?ChatFormatting.GREEN:ChatFormatting.RED);
        out.add(Mining.tr("security.tooltip",access).copy().withStyle(ChatFormatting.GRAY));
        var energy=Component.literal(Math.max(0,t.getIntOr("Energy",0))+" FE");
        if(Rules.configLoaded())energy.append(" / "+Rig.capacity(asic,tall)+" FE");
        out.add(Mining.tr("tooltip.stored_energy",energy.withStyle(ChatFormatting.GRAY)).copy()
            .withStyle(ChatFormatting.GREEN));
        String recipient=t.getStringOr("Name","");
        if(!recipient.isEmpty())out.add(Mining.tr("recipient",coloredName(recipient)).copy().withStyle(ChatFormatting.GRAY));
        if(!asic&&context.registries()!=null)appendInstalledParts(t,out,tall,context.registries());
    }
    private static MutableComponent coloredName(String name){
        return Component.literal(name).withStyle(ChatFormatting.GREEN);
    }
    private static void appendInstalledParts(CompoundTag t,List<Component> out,boolean tall,HolderLookup.Provider lookup){
        int cards=0;
        var models=new LinkedHashMap<Gpu,Integer>();
        var upgrades=new ArrayList<ItemStack>();
        for(var entry:PortNbt.list(t.getCompoundOrEmpty("Items"),"Items",Tag.TAG_COMPOUND)){
            var itemTag=(CompoundTag)entry;
            int slot=itemTag.getIntOr("Slot",0);
            ItemStack item=MiningStackData.parseInstalled(lookup,itemTag);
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
