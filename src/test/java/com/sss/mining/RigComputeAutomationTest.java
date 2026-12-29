package com.sss.mining;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.sss.cryptoeconomy.UnifiedConfig;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.registries.*;

/** Real Forge stacks, slot storage, block entities and capability routing; no real world/save needed. */
public final class RigComputeAutomationTest {
    private static void check(boolean value,String what){if(!value)throw new AssertionError(what);}
    public static void main(String[] args)throws Exception{
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.Map.of());
        SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var items=(MappedRegistry<Item>)BuiltInRegistries.ITEM;
        items.unfreeze();
        var gpu=new Gpu(5);var cassette=new Gpu(5,3,true);
        Registry.register(items,Mining.id("cmp_170hx"),gpu);Registry.register(items,Mining.id("gpu_module_170hx"),cassette);
        Rules.contribute();var config=UnifiedConfig.serverBuilder().build();var memory=CommentedConfig.inMemory();MiningTestConfig.load(config,memory);

        var blocks=(MappedRegistry<Block>)BuiltInRegistries.BLOCK;
        blocks.unfreeze();
        var basic=new Rack();var server=new ServerRack();
        var asic=new Rack(true);
        Registry.register(blocks,Mining.id("basic_mining_rig"),basic);Registry.register(blocks,Mining.id("server_mining_rig"),server);
        Registry.register(blocks,Mining.id("asic_rock"),asic);
        var types=(MappedRegistry<BlockEntityType<?>>)BuiltInRegistries.BLOCK_ENTITY_TYPE;types.unfreeze();
        Registry.register(types,Mining.id("basic_mining_rig"),BlockEntityType.Builder.of(Rig::new,basic,server,asic).build(null));
        Registry.register(types,Mining.id("server_miner_item_port"),BlockEntityType.Builder.of(ServerRackTop::new,server).build(null));

        var a=(Rig)basic.newBlockEntity(BlockPos.ZERO,basic.defaultBlockState());
        var b=(Rig)server.newBlockEntity(BlockPos.ZERO,server.defaultBlockState());
        var c=(Rig)asic.newBlockEntity(BlockPos.ZERO,asic.defaultBlockState());
        verifyCardPower(basic);
        verifyCardPower(server);
        verifyCardPower(asic);
        check(!RigConfigCard.applySettings(b,RigConfigCard.capture(a)),"Card cannot cross machine types");
        var ts=server.defaultBlockState().setValue(ServerRack.HALF,DoubleBlockHalf.UPPER);
        var top=(ServerRackTop)server.newBlockEntity(BlockPos.ZERO.above(),ts);
        check(server.getTicker(null,ts,Mining.SERVER_TOP.get())==null,"no second mining inventory or ticker");
        var topRef=top.computePort(Direction.UP);
        for(Direction face:Direction.values()){
            check(a.computePort(face)==a.io.compute,"same basic inventory on "+face);
            check(b.computePort(face)==b.io.compute,"same server inventory on "+face);
            check(top.computePort(face)==topRef,"all upper faces route to one port");
            check(c.computePort(face)==null,"ASIC cannot import compute parts");
        }
        var detached=topRef;
        check(detached.insertItem(0,new ItemStack(cassette),false).getCount()==1,"detached upper cannot store items");
        top.setRemoved();
        check(topRef.insertItem(0,new ItemStack(cassette),false).getCount()==1,"upper invalidates existing capability");
        top.clearRemoved();
        check(top.computePort(Direction.UP)!=null&&top.computePort(Direction.UP)!=topRef,"upper capability revives");
        exercise(a,gpu,cassette);exercise(b,cassette,gpu);
        System.out.println("All six NeoForge faces, both server halves, component filters, power switch, dry-runs, stack conservation and wear passed.");
    }
    private static void verifyCardPower(Rack block){
        var source=(Rig)block.newBlockEntity(BlockPos.ZERO,block.defaultBlockState());
        var target=(Rig)block.newBlockEntity(BlockPos.ZERO,block.defaultBlockState());
        var owner=java.util.UUID.randomUUID();target.owner=owner;
        var serial=target.serial;
        target.io.energy=123;target.work=new java.math.BigDecimal("12.34");target.progress=17;
        source.mode=2;source.publicAccess=true;source.name="Test";
        for(boolean enabled:new boolean[]{true,false}){
            source.enabled=enabled;target.enabled=!enabled;
            var payload=RigConfigCard.capture(source).encode();
            var read=RigConfigData.read(payload,Rules.COINS.length);
            check(RigConfigCard.applySettings(target,read)&&target.enabled==enabled,"Copied rig power switch");
            check(target.mode==source.mode&&target.publicAccess&&target.name.equals(source.name),"Other settings still copied");
            check(target.owner.equals(owner)&&target.serial.equals(serial)&&target.io.energy==123
                    &&target.progress==17&&target.work.compareTo(new java.math.BigDecimal("12.34"))==0,
                    "Configuration card never copies owner, identity, charge or unfinished work");
            var recovered=(Rig)block.newBlockEntity(BlockPos.ZERO,block.defaultBlockState());
            var data=new net.minecraft.nbt.CompoundTag();
            var lookup=net.minecraft.data.registries.VanillaRegistries.createLookup();
            target.saveAdditional(data,lookup);
            recovered.loadAdditional(data,lookup);
            check(recovered.enabled==enabled,"Copied switch persists on block save/reload");
            payload.remove("On");
            target.enabled=enabled;
            check(RigConfigCard.applySettings(target,RigConfigData.read(payload,Rules.COINS.length))
                    &&target.enabled==enabled,"Legacy card preserves target's switch");
        }
    }

    private static void exercise(Rig r,Gpu correct,Gpu wrong){
        // Use the real endpoint/slot store. An attached world provides this same endpoint to the handler.
        boolean[] loaded={true};
        var port=new ComputeItemPort(()->loaded[0]?r.io:null);
        var hardware=new ItemStack(correct,4);
        MiningStackData.update(hardware,t->t.putLong("Work",27));
        MiningStackData.update(hardware,t->t.putString("Label","keep"));
        var other=new ItemStack(wrong);var worn=new ItemStack(correct);
        MiningStackData.update(worn,t->t.putLong("Work",correct.max()));
        check(!port.isItemValid(0,other)&&!port.isItemValid(0,worn)&&!port.isItemValid(0,new ItemStack(Items.STONE)),"type and wear filter");
        check(port.insertItem(0,other,false).getCount()==1&&port.insertItem(0,worn,false).getCount()==1,"invalid input unchanged");
        check(port.getSlots()==6&&port.getSlotLimit(6)==0&&!port.isItemValid(6,hardware),"upgrades never exposed");
        for(boolean running:new boolean[]{false,true}){
            r.enabled=running;
            for(int i=5;i>=0;i--){
                check(port.getSlotLimit(i)==1&&port.isItemValid(i,hardware),"valid free bay");
                check(port.insertItem(i,hardware,true).getCount()==3&&r.slot(i).isEmpty(),"simulation writes nothing");
                var remainder=port.insertItem(i,hardware,false);
                check(remainder.getCount()==3&&hardware.getCount()==4&&r.slot(i).getCount()==1,"only one transferred");
                check(port.insertItem(i,hardware,false).getCount()==4&&r.slot(i).getCount()==1,"no second insert into full bay");
                check(Gpu.wear(r.slot(i))==27&&"keep".equals(MiningStackData.tag(r.slot(i)).getString("Label")),"wear and other NBT preserved");
                port.getStackInSlot(i).setCount(0);check(r.slot(i).getCount()==1,"getStackInSlot does not expose mutable store");
                var predicted=port.extractItem(i,64,true);
                check(predicted.isEmpty()==running&&r.slot(i).getCount()==1,"simulate extraction observes explicit power switch");
                if(running)check(port.extractItem(i,1,false).isEmpty()&&r.slot(i).getCount()==1,"even energy-starved enabled rig stays locked");
                else check(port.extractItem(i,64,false).getCount()==1&&r.slot(i).isEmpty(),"off allows actual extraction");
            }
        }
        r.enabled=false;
        for(int i=0;i<6;i++)check(port.extractItem(i,1,false).getCount()==1&&port.extractItem(i,1,false).isEmpty(),"explicit stop releases each item once");
        r.io.slots.setStackInSlot(0,worn);
        check(Gpu.wear(port.extractItem(0,1,false))==correct.max(),"fully used item can be removed intact when off");
        loaded[0]=false;
        check(port.insertItem(1,hardware,false).getCount()==4&&r.slot(1).isEmpty(),"unloaded store rejects writes");
        var original=r.io.compute;
        r.setRemoved();check(original.insertItem(0,hardware,false).getCount()==4,"original capability invalidated");
    }
}
