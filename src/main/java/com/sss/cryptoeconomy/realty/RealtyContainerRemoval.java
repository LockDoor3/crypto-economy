package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.PortNbt;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.inventory.*;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/** The persisted block state is only a candidate, never proof that it is safe to remove. */
final class RealtyContainerRemoval {
    private RealtyContainerRemoval() {}

    static boolean candidate(BlockState state) {
        return state.is(Blocks.CHEST) && state.getValue(ChestBlock.TYPE)==ChestType.SINGLE
                || state.is(Blocks.BARREL) && !state.getValue(BarrelBlock.OPEN)
                || bed(state) && !state.getValue(BedBlock.OCCUPIED)
                || state.is(Blocks.ENCHANTING_TABLE) || state.is(Blocks.BEACON)
                || state.is(Blocks.BELL) || state.is(Blocks.DAYLIGHT_DETECTOR);
    }

    static boolean bed(BlockState state){
        return state.getBlock().getClass()==BedBlock.class && BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals("minecraft");
    }
    static BlockPos mate(BlockPos pos,BlockState state){return pos.relative(BedBlock.getConnectedDirection(state));}
    static BlockState mateState(BlockState state){return state.cycle(BedBlock.PART);}
    static boolean sleepingAt(ServerLevel level,BlockPos pos){
        return !level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,new net.minecraft.world.phys.AABB(pos).inflate(2),
                e->e.getSleepingPos().filter(pos::equals).isPresent()).isEmpty();
    }
    private static boolean emptyAttachment(CompoundTag data,String key){
        return (key.equals("ForgeData") || key.equals("ForgeCaps") || key.equals("NeoForgeData") || key.equals("neoforge:attachments") || key.equals("components")) && data.get(key) instanceof CompoundTag tag && tag.isEmpty();
    }
    private static boolean plainFurnitureData(BlockState state,CompoundTag data){
        boolean beacon=state.is(Blocks.BEACON);
        if(beacon){
            // Since 1.21, unset effect fields are absent. Any serialized selection is protected.
            if(data.contains("primary_effect")||data.contains("secondary_effect")
                    ||!PortNbt.contains(data,"Levels",Tag.TAG_INT)||data.getIntOr("Levels",0)<0||data.getIntOr("Levels",0)>4)return false;
        }
        for(var key:data.keySet()){
            if(emptyAttachment(data,key))continue;
            if(beacon && key.equals("Levels"))continue;
            return false;
        }
        return true;
    }
    // Vanilla keeps the exact source private. Resolve its stable FIELD TYPE once (works with SRG names);
    // missing/inaccessible source protects every matching open menu, never assumes an eight-block radius.
    private static java.lang.reflect.Field sourceField(Class<?> menu){
        try{
            var fields=java.util.Arrays.stream(menu.getDeclaredFields()).filter(f->f.getType()==ContainerLevelAccess.class).toList();
            return fields.size()==1 && fields.get(0).trySetAccessible()?fields.get(0):null;
        }catch(RuntimeException e){return null;}
    }
    private static final java.lang.reflect.Field ENCHANT_SOURCE=sourceField(EnchantmentMenu.class),BEACON_SOURCE=sourceField(BeaconMenu.class);
    private static boolean hasViewer(ServerLevel level,BlockPos pos,boolean beacon){
        var field=beacon?BEACON_SOURCE:ENCHANT_SOURCE;
        for(var player:level.players()){
            var menu=player.containerMenu;
            if(!(beacon?menu instanceof BeaconMenu:menu instanceof EnchantmentMenu))continue;
            if(field==null)return true;
            try{
                if(!(field.get(menu) instanceof ContainerLevelAccess source) ||
                        source.evaluate((world,where)->world==level&&where.equals(pos)).orElse(true))return true;
            }catch(ReflectiveOperationException|RuntimeException unknown){return true;}
        }
        return false;
    }

    /** saveWithoutMetadata never opens/unpacks vanilla loot; checking Container.isEmpty() does. */
    static boolean plainEmptyData(CompoundTag data) {
        if(!(data.get("Items") instanceof ListTag items) || !items.isEmpty())return false;
        for(var key:data.keySet()){
            if(key.equals("Items"))continue;
            // An empty serialized Forge attachment holds no state. Any nonempty/unknown tag is protected.
            if(emptyAttachment(data,key))continue;
            return false;
        }
        return true;
    }

    static boolean protectedAt(ServerLevel level,BlockPos pos,BlockState state,boolean replace) {
        var entity=level.getBlockEntity(pos);
        // 26.3 beds are no longer block entities. Preserve the prior exact consent and sleeping protection.
        if(bed(state))return !replace || entity!=null || !candidate(state) || sleepingAt(level,pos) || sleepingAt(level,mate(pos,state));
        if(!state.hasBlockEntity() && entity==null)return false;
        if(!replace || entity==null || entity.isRemoved() || entity.getBlockState()!=state || !candidate(state))return true;
        if(state.is(Blocks.CHEST)){
            if(entity.getClass()!=ChestBlockEntity.class || ChestBlockEntity.getOpenCount(level,pos)!=0)return true;
            // Do not touch either half of a double chest, even in a temporarily inconsistent connection.
            for(var side:Direction.Plane.HORIZONTAL){
                var neighbor=pos.relative(side);
                var chunk=RealtyChunkReadiness.loadedChunk(level,neighbor);
                if(chunk==null)return true;
                var other=chunk.getBlockState(neighbor);
                if(other.is(Blocks.CHEST) && other.getValue(ChestBlock.TYPE)!=ChestType.SINGLE
                        && ChestBlock.getConnectedDirection(other)==side.getOpposite())return true;
            }
        } else if(state.is(Blocks.BARREL)){
            if(entity.getClass()!=BarrelBlockEntity.class)return true;
        } else {
            if(state.is(Blocks.ENCHANTING_TABLE)){
                if(entity.getClass()!=EnchantingTableBlockEntity.class || hasViewer(level,pos,false))return true;
            } else if(state.is(Blocks.BEACON)){
                if(entity.getClass()!=BeaconBlockEntity.class || hasViewer(level,pos,true))return true;
            } else if(state.is(Blocks.BELL)){if(entity.getClass()!=BellBlockEntity.class)return true;}
            else if(state.is(Blocks.DAYLIGHT_DETECTOR)){if(entity.getClass()!=DaylightDetectorBlockEntity.class)return true;}
            else return true;
            try{return !plainFurnitureData(state,entity.saveWithoutMetadata(level.registryAccess()));}catch(RuntimeException unknownData){return true;}
        }
        try{return !plainEmptyData(entity.saveWithoutMetadata(level.registryAccess()));}
        catch(RuntimeException unknownData){return true;} // a capability which cannot serialize safely is not replaceable
    }
}
