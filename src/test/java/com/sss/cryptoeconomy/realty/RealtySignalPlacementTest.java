package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.PortNbt;

import java.nio.file.*;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.*;

public final class RealtySignalPlacementTest {
    private static void check(boolean yes,String what){if(!yes)throw new AssertionError(what);}
    private static void equal(BlockState a,BlockState b){
        check(RealtyBuild.placementMatches(a,b)&&RealtyBuild.placementMatches(b,a),"signal: "+a+" / "+b);
    }
    private static void different(BlockState a,BlockState b){
        check(!RealtyBuild.placementMatches(a,b)&&!RealtyBuild.placementMatches(b,a),"geometry/setting: "+a+" / "+b);
    }
    public static void main(String[] args)throws Exception{
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);BuiltInRegistries.bootStrap();
        var east=Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING,Direction.EAST);
        var locked=east.setValue(HopperBlock.ENABLED,false);
        equal(locked,east);check(LitematicReader.inactiveRedstoneState(locked)==east,"east hopper imports unlocked");
        different(locked,east.setValue(HopperBlock.FACING,Direction.WEST));
        different(locked,Blocks.DROPPER.defaultBlockState().setValue(FACING,Direction.EAST));
        check(!RealtyBuild.paidPlacementVisible(locked,east,true),"inventory block entity is not proof of an earlier stock debit");
        check(!RealtyBuild.frozenBeforeMatches(locked,east,false),"legacy exact gate preserved");
        for(var block:List.of(Blocks.DISPENSER,Blocks.DROPPER)){
            var s=block.defaultBlockState().setValue(FACING,Direction.UP);var t=s.setValue(TRIGGERED,true);
            equal(s,t);different(t,s.setValue(FACING,Direction.DOWN));check(LitematicReader.inactiveRedstoneState(t)==s,"stale pulse");
        }
        var target=Blocks.TARGET.defaultBlockState();equal(target,target.setValue(POWER,13));
        var bell=Blocks.BELL.defaultBlockState();equal(bell,bell.setValue(POWERED,true));
        different(bell,bell.setValue(BellBlock.ATTACHMENT,BellAttachType.CEILING));
        var note=Blocks.NOTE_BLOCK.defaultBlockState().setValue(NoteBlock.NOTE,8);equal(note,note.setValue(POWERED,true));
        different(note,note.setValue(NoteBlock.NOTE,9));different(note,note.setValue(NoteBlock.INSTRUMENT,NoteBlockInstrument.BASS));
        var lectern=Blocks.LECTERN.defaultBlockState();equal(lectern,lectern.setValue(POWERED,true));different(lectern,lectern.setValue(LecternBlock.HAS_BOOK,true));
        var rod=Blocks.LIGHTNING_ROD.weathering().unaffected().defaultBlockState();equal(rod,rod.setValue(POWERED,true));
        different(rod,rod.setValue(WATERLOGGED,true));different(rod,rod.setValue(FACING,Direction.WEST));
        for(var b:List.of(Blocks.SCULK_SENSOR,Blocks.CALIBRATED_SCULK_SENSOR)){
            var s=b.defaultBlockState();equal(s,s.setValue(SculkSensorBlock.PHASE,SculkSensorPhase.ACTIVE).setValue(POWER,10));
            equal(s,s.setValue(SculkSensorBlock.PHASE,SculkSensorPhase.COOLDOWN));different(s,s.setValue(WATERLOGGED,true));
        }
        for(var b:List.of(Blocks.OAK_DOOR,Blocks.IRON_TRAPDOOR,Blocks.OAK_FENCE_GATE)){
            var s=b.defaultBlockState();equal(s,s.setValue(POWERED,true));different(s,s.setValue(OPEN,true));different(s,s.setValue(HORIZONTAL_FACING,Direction.WEST));
        }
        var lever=Blocks.LEVER.defaultBlockState();different(lever,lever.setValue(POWERED,true));
        var chest=Blocks.CHEST.defaultBlockState();different(chest.setValue(CHEST_TYPE,ChestType.LEFT),chest.setValue(CHEST_TYPE,ChestType.RIGHT));
        var water=Blocks.WATER.defaultBlockState();different(water,water.setValue(LiquidBlock.LEVEL,3));
        var stairs=Blocks.OAK_STAIRS.defaultBlockState();
        different(stairs,stairs.setValue(StairBlock.SHAPE,StairsShape.INNER_LEFT));
        different(stairs,stairs.setValue(StairBlock.HALF,Half.TOP));
        different(stairs,stairs.setValue(StairBlock.FACING,Direction.EAST));
        var wire=Blocks.REDSTONE_WIRE.defaultBlockState().setValue(NORTH_REDSTONE,RedstoneSide.UP).setValue(POWER,13);
        var idle=LitematicReader.inactiveRedstoneState(wire);
        check(idle.getValue(POWER)==0 && idle.getValue(NORTH_REDSTONE)==RedstoneSide.UP,"import wire unpowered with its geometry");
        equal(wire,idle);different(wire,idle.setValue(NORTH_REDSTONE,RedstoneSide.SIDE));
        var sugar=Blocks.SUGAR_CANE.defaultBlockState();equal(sugar,sugar.setValue(SugarCaneBlock.AGE,15));
        var wheat=Blocks.WHEAT.defaultBlockState();different(wheat,wheat.setValue(CropBlock.AGE,7));
        var rail=Blocks.RAIL.defaultBlockState();different(rail,rail.setValue(RailBlock.SHAPE,RailShape.EAST_WEST));
        var fixture=Files.createTempFile("eco-hopper-signal-",".litematic");
        try{
            var properties=new CompoundTag();properties.putString("enabled","false");properties.putString("facing","east");
            var paletteState=new CompoundTag();paletteState.putString("Name","minecraft:hopper");paletteState.put("Properties",properties);
            var palette=new ListTag();palette.add(paletteState);var region=new CompoundTag();
            region.put("BlockStatePalette",palette);region.putLongArray("BlockStates",new long[]{0});region.put("Position",point(0));region.put("Size",point(1));
            var regions=new CompoundTag();regions.put("Hopper",region);var root=new CompoundTag();root.putInt("Version",6);
            root.putInt("MinecraftDataVersion",SharedConstants.WORLD_VERSION);root.put("Regions",regions);NbtIo.writeCompressed(root,fixture);
            check(read(fixture).getOrDefault(east,0L)==1L,"placement entry point");
        }finally{Files.deleteIfExists(fixture);}
        if(args.length>0){
            Path f=Path.of(args[0]);var raw=NbtIo.readCompressed(f, net.minecraft.nbt.NbtAccounter.create(256L*1024*1024));var regions=raw.getCompoundOrEmpty("Regions");int states=0,lockedEastStates=0;
            for(var key:regions.keySet())for(var t:PortNbt.list(regions.getCompoundOrEmpty(key),"BlockStatePalette",Tag.TAG_COMPOUND)){
                var c=(CompoundTag)t;states++;var pr=c.getCompoundOrEmpty("Properties");
                if(c.getStringOr("Name","").equals("minecraft:hopper")&&"false".equals(pr.getStringOr("enabled",""))&&"east".equals(pr.getStringOr("facing","")))lockedEastStates++;
            }
            var cells=read(f);long n=cells.values().stream().mapToLong(Long::longValue).sum(),hoppers=cells.entrySet().stream().filter(e->e.getKey().is(Blocks.HOPPER)).mapToLong(Map.Entry::getValue).sum();
            long invalid=cells.entrySet().stream().filter(e->e.getKey().is(Blocks.HOPPER)&&!e.getKey().getValue(HopperBlock.ENABLED)).count();
            check(lockedEastStates>0&&cells.getOrDefault(east,0L)>0&&invalid==0,"actual logged schematic hopper");
            System.out.printf("User schematic: %d raw palette entries, %d disabled/east entries, %d imported cells; %d hoppers (%d east), 0 stale ENABLED bits.%n",states,lockedEastStates,n,hoppers,cells.get(east));
        }
        System.out.println("Hopper regression, analogous transient fields, structural negative controls, and catalog/construction parity passed.");
    }
    private static CompoundTag point(int n){var t=new CompoundTag();t.putInt("x",n);t.putInt("y",n);t.putInt("z",n);return t;}
    private static Map<BlockState,Long> read(Path file)throws Exception{
        Map<BlockState,Long> a=new HashMap<>(),b=new HashMap<>();
        for(var c:SchemeImports.readAnchored(file,RealtyLimits.HARD,false).cells())a.merge(c.state(),1L,Long::sum);
        for(var c:SchemeImports.readForCatalog(file,RealtyLimits.HARD).cells())b.merge(c.state(),1L,Long::sum);
        check(a.equals(b),"catalog and anchored construction states/counts");return a;
    }
}
