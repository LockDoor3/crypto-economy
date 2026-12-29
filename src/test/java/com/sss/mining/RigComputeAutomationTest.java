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
        com.sss.cryptoeconomy.realty.PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var items=(MappedRegistry<Item>)BuiltInRegistries.ITEM;
        items.unfreeze(false);
        var gpu=new Gpu(5);var cassette=new Gpu(5,3,true);
        Registry.register(items,Mining.id("cmp_170hx"),gpu);Registry.register(items,Mining.id("gpu_module_170hx"),cassette);
        Rules.contribute();var config=UnifiedConfig.serverBuilder().build();var memory=CommentedConfig.inMemory();MiningTestConfig.load(config,memory);

        var blocks=(MappedRegistry<Block>)BuiltInRegistries.BLOCK;
        blocks.unfreeze(false);
        var basic=new Rack();var server=new ServerRack();
        var asic=new Rack(true);
        Registry.register(blocks,Mining.id("basic_mining_rig"),basic);Registry.register(blocks,Mining.id("server_mining_rig"),server);
        Registry.register(blocks,Mining.id("asic_rock"),asic);
        var types=(MappedRegistry<BlockEntityType<?>>)BuiltInRegistries.BLOCK_ENTITY_TYPE;types.unfreeze(false);
        Registry.register(types,Mining.id("basic_mining_rig"),new BlockEntityType<>(Rig::new,basic,server,asic));
        Registry.register(types,Mining.id("server_miner_item_port"),new BlockEntityType<>(ServerRackTop::new,server));

        var lookup=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
        com.sss.cryptoeconomy.realty.PortRealtyBootstrap.bindTestItems(lookup,gpu,cassette,Items.STONE,Items.DIAMOND);
        runChecks(basic,server,asic,gpu,cassette);
    }
    public static void nativeRun(net.minecraft.server.MinecraftServer server)throws Exception{
        var gpu=(Gpu)BuiltInRegistries.ITEM.getValue(Mining.id("cmp_170hx"));var cassette=Mining.MODULE.get();
        runChecks(Mining.RACK.get(),Mining.SERVER_RACK.get(),Mining.ASIC.get(),gpu,cassette);
        var level=server.overworld();var pos=new BlockPos(0,80,0);level.getChunkAt(pos);
        var original=level.getBlockState(pos);
        try{
            if(!original.isAir())throw new AssertionError("Fixture block unexpectedly occupied");
            var state=Mining.RACK.get().defaultBlockState();
            if(!level.setBlock(pos,state,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE))throw new AssertionError("Fixture rig not placed");
            var rig=(Rig)level.getBlockEntity(pos);check(rig!=null&&rig.io.live(),"native attached rig live");
            var cap=level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.Item.BLOCK,pos,Direction.UP);
            check(cap!=null&&cap==rig.computePort(Direction.UP),"native item capability resolves attached rig");
            var hardware=new ItemStack(gpu,4);MiningStackData.update(hardware,t->t.putLong("Work",23));
            try(var tx=net.neoforged.neoforge.transfer.transaction.Transaction.openRoot()){
                check(cap.insert(0,resource(hardware),4,tx)==1&&rig.slot(0).getCount()==1,"native tentative insertion");
            }
            check(rig.slot(0).isEmpty(),"native root abort restores exact empty bay");
            check(insert(cap,0,hardware,false).getCount()==3&&Gpu.wear(rig.slot(0))==23,"native commit preserves exact wear");
            rig.enabled=true;check(extract(cap,0,1,false).isEmpty(),"native active rig extraction refused");
            rig.enabled=false;check(extract(cap,0,1,false).getCount()==1&&rig.slot(0).isEmpty(),"native switched-off rig extracts once");
            var power=level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.Energy.BLOCK,pos,state.getValue(Rack.FACE).getOpposite());
            check(power!=null&&power==rig.io.power,"native sided energy capability");int start=rig.io.energy;
            try(var tx=net.neoforged.neoforge.transfer.transaction.Transaction.openRoot()){check(power.insert(100,tx)==100,"tentative energy");}
            check(rig.io.energy==start,"native energy root abort exact");
            try(var tx=net.neoforged.neoforge.transfer.transaction.Transaction.openRoot()){check(power.insert(100,tx)==100,"committed energy");tx.commit();}
            check(rig.io.energy==start+100,"native energy root commit exact");
            System.out.println("PASS: native attached capabilities, transaction abort/commit, extraction lock, conserved wear and FE");
        }finally{level.setBlock(pos,original,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);}
    }
    private static void runChecks(Rack basic,ServerRack server,Rack asic,Gpu gpu,Gpu cassette){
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
        check(insert(detached,0,new ItemStack(cassette),false).getCount()==1,"detached upper cannot store items");
        top.setRemoved();
        check(insert(topRef,0,new ItemStack(cassette),false).getCount()==1,"upper invalidates existing capability");
        top.clearRemoved();
        check(top.computePort(Direction.UP)!=null&&top.computePort(Direction.UP)!=topRef,"upper capability revives");
        exercise(a,gpu,cassette);exercise(b,cassette,gpu);
        System.out.println("All six NeoForge faces, both server halves, component filters, power switch, dry-runs, stack conservation and wear passed.");
    }
    private static net.neoforged.neoforge.transfer.item.ItemResource resource(ItemStack stack){return net.neoforged.neoforge.transfer.item.ItemResource.of(stack);}
    private static ItemStack insert(net.neoforged.neoforge.transfer.ResourceHandler<net.neoforged.neoforge.transfer.item.ItemResource> port,int slot,ItemStack stack,boolean simulate){try(var tx=net.neoforged.neoforge.transfer.transaction.Transaction.openRoot()){int moved=port.insert(slot,resource(stack),stack.getCount(),tx);if(!simulate)tx.commit();return stack.copyWithCount(stack.getCount()-moved);}}
    private static ItemStack extract(net.neoforged.neoforge.transfer.ResourceHandler<net.neoforged.neoforge.transfer.item.ItemResource> port,int slot,int count,boolean simulate){var res=slot<port.size()?port.getResource(slot):net.neoforged.neoforge.transfer.item.ItemResource.EMPTY;if(res.isEmpty())return ItemStack.EMPTY;try(var tx=net.neoforged.neoforge.transfer.transaction.Transaction.openRoot()){int moved=port.extract(slot,res,count,tx);if(!simulate)tx.commit();return moved==0?ItemStack.EMPTY:res.toStack(moved);}}
    private static boolean valid(net.neoforged.neoforge.transfer.ResourceHandler<net.neoforged.neoforge.transfer.item.ItemResource> port,int slot,ItemStack stack){return port.isValid(slot,resource(stack));}
    private static long capacity(net.neoforged.neoforge.transfer.ResourceHandler<net.neoforged.neoforge.transfer.item.ItemResource> port,int slot){return port.getCapacityAsLong(slot,net.neoforged.neoforge.transfer.item.ItemResource.EMPTY);}
    private static ItemStack stack(net.neoforged.neoforge.transfer.ResourceHandler<net.neoforged.neoforge.transfer.item.ItemResource> port,int slot){return port.getResource(slot).toStack((int)port.getAmountAsLong(slot));}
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
            var lookup=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
            var writer=net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING,lookup);
            target.saveAdditional(writer);
            recovered.loadAdditional(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING,lookup,writer.buildResult()));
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
        check(!valid(port,0,other)&&!valid(port,0,worn)&&!valid(port,0,new ItemStack(Items.STONE)),"type and wear filter");
        check(insert(port,0,other,false).getCount()==1&&insert(port,0,worn,false).getCount()==1,"invalid input unchanged");
        check(port.size()==6&&capacity(port,6)==0&&!valid(port,6,hardware),"upgrades never exposed");
        for(boolean running:new boolean[]{false,true}){
            r.enabled=running;
            for(int i=5;i>=0;i--){
                check(capacity(port,i)==1&&valid(port,i,hardware),"valid free bay");
                check(insert(port,i,hardware,true).getCount()==3&&r.slot(i).isEmpty(),"simulation writes nothing");
                var remainder=insert(port,i,hardware,false);
                check(remainder.getCount()==3&&hardware.getCount()==4&&r.slot(i).getCount()==1,"only one transferred");
                check(insert(port,i,hardware,false).getCount()==4&&r.slot(i).getCount()==1,"no second insert into full bay");
                check(Gpu.wear(r.slot(i))==27&&"keep".equals(MiningStackData.tag(r.slot(i)).getStringOr("Label","")),"wear and other NBT preserved");
                stack(port,i).setCount(0);check(r.slot(i).getCount()==1,"getStackInSlot does not expose mutable store");
                var predicted=extract(port,i,64,true);
                check(predicted.isEmpty()==running&&r.slot(i).getCount()==1,"simulate extraction observes explicit power switch");
                if(running)check(extract(port,i,1,false).isEmpty()&&r.slot(i).getCount()==1,"even energy-starved enabled rig stays locked");
                else check(extract(port,i,64,false).getCount()==1&&r.slot(i).isEmpty(),"off allows actual extraction");
            }
        }
        r.enabled=false;
        for(int i=0;i<6;i++)check(extract(port,i,1,false).getCount()==1&&extract(port,i,1,false).isEmpty(),"explicit stop releases each item once");
        r.io.slots.setStackInSlot(0,worn);
        check(Gpu.wear(extract(port,0,1,false))==correct.max(),"fully used item can be removed intact when off");
        loaded[0]=false;
        check(insert(port,1,hardware,false).getCount()==4&&r.slot(1).isEmpty(),"unloaded store rejects writes");
        var original=r.io.compute;
        r.setRemoved();check(insert(original,0,hardware,false).getCount()==4,"original capability invalidated");
    }
}
