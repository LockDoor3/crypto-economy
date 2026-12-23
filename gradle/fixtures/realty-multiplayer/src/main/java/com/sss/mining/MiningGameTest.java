package com.sss.mining;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.*;

/** Actual registered miners, stack data, placement and capability API in disposable NeoForge world. */
@GameTestHolder("crypto_economy")
@PrefixGameTestTemplate(false)
public final class MiningGameTest {
    private static void check(GameTestHelper h,boolean condition,String message){h.assertTrue(condition,message);}
    @GameTest(template="empty",batch="mining_ports",timeoutTicks=200)
    public static void miningPorts(GameTestHelper h){
        var level=h.getLevel();
        var basic=h.absolutePos(new BlockPos(1,1,1));var server=h.absolutePos(new BlockPos(3,1,1));
        var asic=h.absolutePos(new BlockPos(5,1,1));
        level.setBlock(basic,Mining.RACK.get().defaultBlockState(),Block.UPDATE_ALL);
        var state=Mining.SERVER_RACK.get().defaultBlockState();
        level.setBlock(server,state,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
        level.setBlock(server.above(),state.setValue(ServerRack.HALF,DoubleBlockHalf.UPPER),Block.UPDATE_ALL);
        level.setBlock(asic,Mining.ASIC.get().defaultBlockState(),Block.UPDATE_ALL);
        var gpu=new ItemStack(BuiltInRegistries.ITEM.get(Mining.id("cmp_170hx")),4);
        var cassette=new ItemStack(Mining.MODULE.get(),4);
        MiningStackData.update(gpu,t->{t.putLong("Work",27);t.putString("Label","test");});
        MiningStackData.update(cassette,t->t.putLong("Work",31));
        var a=(Rig)level.getBlockEntity(basic);var b=(Rig)level.getBlockEntity(server);
        check(h,a!=null&&b!=null,"Both rigs placed");
        int i=0;
        for(Direction direction:Direction.values()){
            var port=level.getCapability(Capabilities.ItemHandler.BLOCK,basic,direction);
            var lower=level.getCapability(Capabilities.ItemHandler.BLOCK,server,direction);
            var upper=level.getCapability(Capabilities.ItemHandler.BLOCK,server.above(),direction);
            check(h,port!=null&&lower!=null&&upper!=null&&level.getCapability(Capabilities.ItemHandler.BLOCK,asic,direction)==null,"All six directions; ASIC excluded");
            check(h,port.getSlots()==6&&lower.getSlots()==6&&upper.getSlots()==6,"Only compute slots");
            check(h,!port.isItemValid(i,cassette)&&!lower.isItemValid(i,gpu),"No cross-type insertion");
            a.enabled=true;b.enabled=true;
            check(h,port.insertItem(i,gpu,false).getCount()==3&&upper.insertItem(i,cassette,false).getCount()==3,"Insert while manually switched on");
            check(h,lower.getStackInSlot(i).getCount()==1&&Gpu.wear(lower.getStackInSlot(i))==31,"Upper and lower share inventory");
            check(h,Gpu.wear(port.getStackInSlot(i))==27&&MiningStackData.tag(port.getStackInSlot(i)).getString("Label").equals("test"),"Wear and custom component unchanged");
            check(h,port.extractItem(i,1,false).isEmpty()&&lower.extractItem(i,1,false).isEmpty(),"Enabled rigs reject extraction");
            a.enabled=false;b.enabled=false;
            check(h,port.extractItem(i,1,false).getCount()==1&&upper.extractItem(i,1,false).getCount()==1,"Off rigs release once");
            check(h,lower.extractItem(i,1,false).isEmpty(),"No duplicate from alternate half");
            i++;
        }
        var energy=level.getCapability(Capabilities.EnergyStorage.BLOCK,basic,Direction.SOUTH);
        check(h,energy!=null&&level.getCapability(Capabilities.EnergyStorage.BLOCK,basic,Direction.NORTH)==null,"Energy remains directional");
        check(h,energy.receiveEnergy(100,false)==100&&energy.getEnergyStored()==100,"Real energy capability");
        h.succeed();
    }
    @GameTest(template="empty",batch="mining_saved_items",timeoutTicks=200)
    public static void miningSavedItems(GameTestHelper h){
        var level=h.getLevel();var lookup=level.registryAccess();
        var pos=h.absolutePos(new BlockPos(2,1,2));var state=Mining.RACK.get().defaultBlockState();
        level.setBlock(pos,state,Block.UPDATE_ALL);var rig=(Rig)level.getBlockEntity(pos);
        var legacy=new CompoundTag();legacy.putString("id","project_mining:cmp_170hx");legacy.putByte("Count",(byte)1);
        var oldTag=new CompoundTag();oldTag.putLong("Work",12345);oldTag.putString("Label","legacy");legacy.put("tag",oldTag);
        var converted=MiningStackData.parse(lookup,legacy);
        check(h,converted.getItem() instanceof Gpu&&Gpu.wear(converted)==12345&&MiningStackData.tag(converted).getString("Label").equals("legacy"),"Legacy stack DFU migrated component data, preserved exact wear");
        rig.io.slots.setStackInSlot(0,converted);
        rig.owner=java.util.UUID.randomUUID();rig.recipient=rig.owner;rig.name="TestMiner";rig.io.energy=100;
        var drops=Block.getDrops(state,level,pos,rig);
        check(h,drops.size()==1&&drops.getFirst().is(Mining.RACK.get().asItem()),"Real loot table yields one miner");
        var drop=drops.getFirst();var nbt=drop.get(DataComponents.BLOCK_ENTITY_DATA);
        check(h,nbt!=null&&nbt.copyTag().hasUUID("Serial")&&nbt.copyTag().getUUID("Owner").equals(rig.owner),"Drop component contains identity and owner");
        var restored=new Rig(pos,state);restored.setLevel(level);
        check(h,nbt.loadInto(restored,lookup),"Load real block-entity component");
        check(h,restored.slot(0).getItem()==converted.getItem()&&Gpu.wear(restored.slot(0))==12345&&restored.io.energy==100&&restored.serial.equals(rig.serial),"Drop/restoration payload retains contents, energy and identity");
        h.succeed();
    }
}
