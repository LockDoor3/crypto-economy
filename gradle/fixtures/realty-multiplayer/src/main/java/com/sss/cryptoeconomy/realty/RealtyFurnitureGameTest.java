package com.sss.cryptoeconomy.realty;

import com.sss.cryptoexchange.economy.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.neoforged.neoforge.gametest.*;
import java.util.*;
import java.math.BigInteger;

@GameTestHolder("crypto_economy") @PrefixGameTestTemplate(false)
public class RealtyFurnitureGameTest {
    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
    static void bed(ServerLevel level,BlockPos foot,Block color){
        var s=color.defaultBlockState().setValue(BedBlock.FACING,Direction.EAST).setValue(BedBlock.PART,BedPart.FOOT);
        level.setBlock(foot,s,FLAGS);level.setBlock(foot.east(),s.setValue(BedBlock.PART,BedPart.HEAD),FLAGS);
    }
    private static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
    record Site(ServerPlayer p,RealtyBuild.Offer offer,BlockPos foot,List<LitematicReader.Cell> cells){}
    private static Site site(GameTestHelper h)throws Exception{
        var p=RealtyServerGameTest.peer(h,"FurnitureOwner");var base=h.absolutePos(new BlockPos(1,1,1));var foot=h.absolutePos(new BlockPos(4,1,4));
        p.setPos(base.getX()+.5,base.getY(),base.getZ()+.5);
        check(GameWallet.change(p.server,p.getUUID(),UUID.randomUUID(),BigInteger.ZERO,BigInteger.valueOf(5000000L)),"Funding");
        var gate=RealtyAccess.status(p);check(gate.unlocked()||RealtyAccess.confirm(p,gate.priceCents()).status().unlocked(),"Access");
        var bp=new LitematicReader.Blueprint("Furniture",List.of(new LitematicReader.Cell(BlockPos.ZERO,Blocks.WATER.defaultBlockState()),
                new LitematicReader.Cell(new BlockPos(1,0,0),Blocks.WATER.defaultBlockState())));
        var offer=RealtyBuild.bindOriginal(p,RealtyBuild.beginOffer(p,p.position()),bp);
        return new Site(p,offer,foot,RealtyPose.transform(bp,foot,0,false));
    }
    private static RealtyBuild.Preflight q(Site s,List<LitematicReader.Cell> cells,boolean replace,boolean full){
        return RealtyBuild.preflight(s.p,s.offer,s.foot,cells,RealtySpeed.SLOW,replace,full,List.of());
    }
    @GameTest(template="empty",batch="realty_furniture",timeoutTicks=180)
    public static void furnitureGuards(GameTestHelper h)throws Exception{
        var s=site(h);var l=h.getLevel();var p=s.p;var pos=s.foot;var one=s.cells.subList(0,1);
        for(var block:List.of(Blocks.NOTE_BLOCK,Blocks.REDSTONE_LAMP,Blocks.TORCH,Blocks.CRAFTING_TABLE,Blocks.ANVIL,Blocks.ENCHANTING_TABLE,Blocks.BEACON,Blocks.BELL,Blocks.DAYLIGHT_DETECTOR)){
            l.setBlock(pos,block.defaultBlockState(),FLAGS);
            check(!q(s,one,true,true).blocked(),"Default safe "+block+": "+(l.getBlockEntity(pos)==null?"no entity":l.getBlockEntity(pos).saveWithoutMetadata(l.registryAccess())));
            check(q(s,one,false,false).blocked(),"No replacement without consent "+block);
            var tile=l.getBlockEntity(pos);if(tile!=null){
                tile.getPersistentData().putInt("owner",7);check(q(s,one,true,true).blocked(),"Custom persistent "+block);tile.getPersistentData().remove("owner");
            }
        }
        var viewer=RealtyServerGameTest.peer(h,"FurnitureViewer");viewer.setPos(p.getX(),p.getY(),p.getZ());
        for(var block:List.of(Blocks.BEACON,Blocks.ENCHANTING_TABLE)){
            l.setBlock(pos,block.defaultBlockState(),FLAGS);var be=l.getBlockEntity(pos);
            var clean=be.saveWithoutMetadata(l.registryAccess());var named=clean.copy();named.putString("CustomName","\"Kept\"");be.loadWithComponents(named,l.registryAccess());
            check(q(s,one,true,true).blocked(),"Named");l.setBlock(pos,Blocks.AIR.defaultBlockState(),FLAGS);l.setBlock(pos,block.defaultBlockState(),FLAGS);
            be=l.getBlockEntity(pos);
            if(block==Blocks.BEACON){
                var effect=be.saveWithoutMetadata(l.registryAccess());effect.putString("primary_effect","minecraft:speed");be.loadWithComponents(effect,l.registryAccess());
                check(q(s,one,true,true).blocked(),"Configured beacon");be.loadWithComponents(clean,l.registryAccess());
            }
            var access=ContainerLevelAccess.create(l,pos);
            viewer.containerMenu=block==Blocks.BEACON?new BeaconMenu(222,viewer.getInventory(),new SimpleContainerData(3),access):new EnchantmentMenu(222,viewer.getInventory(),access);
            viewer.containerMenu.getSlot(0).set(new ItemStack(Items.EMERALD));
            check(q(s,one,true,true).blocked() && viewer.containerMenu.getSlot(0).getItem().is(Items.EMERALD),"Viewer and temporary item on this block "+block);
            viewer.containerMenu.getSlot(0).set(ItemStack.EMPTY);
            access=ContainerLevelAccess.create(l,pos.north());
            viewer.containerMenu=block==Blocks.BEACON?new BeaconMenu(223,viewer.getInventory(),new SimpleContainerData(3),access):new EnchantmentMenu(223,viewer.getInventory(),access);
            check(!q(s,one,true,true).blocked(),"Different menu source "+block);viewer.containerMenu=viewer.inventoryMenu;
        }
        for(var block:List.of(Blocks.LECTERN,Blocks.OAK_SIGN,Blocks.PLAYER_HEAD,Blocks.WHITE_BANNER,Blocks.COMMAND_BLOCK,Blocks.ENDER_CHEST)){
            l.setBlock(pos,block.defaultBlockState(),FLAGS);check(q(s,one,true,true).blocked(),"Protected special "+block);
        }
        for(var color:net.minecraft.world.item.DyeColor.values()){
            var block=net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.withDefaultNamespace(color.getName()+"_bed"));
            bed(l,pos,block);check(!q(s,s.cells,true,true).blocked(),"Pair "+color);
        }
        var crop=q(s,one,true,true);
        check(crop.blocked() && crop.blocker().reason().equals("bed_pair_required"),"Cropping half must identify the missing companion");
        var head=pos.east();var actual=l.getBlockState(head);l.setBlock(head,actual.setValue(BedBlock.OCCUPIED,true),FLAGS);
        check(q(s,s.cells,true,true).blocked(),"Occupied");l.setBlock(head,actual,FLAGS);
        viewer.startSleeping(head);l.setBlock(head,actual.setValue(BedBlock.OCCUPIED,false),FLAGS);
        check(q(s,s.cells,true,true).blocked(),"Real sleeper even when its occupied flag is stale");
        viewer.stopSleeping();viewer.setPos(p.getX(),p.getY(),p.getZ());
        l.getBlockEntity(head).getPersistentData().putString("owner","protected");check(q(s,s.cells,true,true).blocked(),"Mate NBT");
        h.succeed();
    }

    @GameTest(template="empty",batch="realty_packed_bed",timeoutTicks=200)
    public static void packedPairRecovery(GameTestHelper h)throws Exception{
        var dir=java.nio.file.Files.createTempDirectory(h.getLevel().getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT),"packed-bed-");
        try{
            int n=RealtyPackedPlan.THRESHOLD;long rate=900,material=50;
            var center=new BlockPos(32,64,32);var range=new RealtyPlacementRange(center,100);
            var plan=new RealtyPackedPlan(n);var foot=Blocks.BLUE_BED.defaultBlockState().setValue(BedBlock.FACING,Direction.EAST).setValue(BedBlock.PART,BedPart.FOOT);
            var stone=Blocks.STONE.defaultBlockState();var air=Blocks.AIR.defaultBlockState();
            for(int i=0;i<n;i++){var before=i==0?foot:i==1?RealtyContainerRemoval.mateState(foot):air;
                long fee=i<2?10:0;plan.setStep(i,new BlockPos(i%64,64,i/64),before,stone,rate+material+fee,fee);}
            plan.freeze();var jobClass=Class.forName(RealtyBuild.class.getName()+"$Job");
            var ctor=jobClass.getDeclaredConstructor(UUID.class,UUID.class,net.minecraft.resources.ResourceKey.class,boolean.class,long.class,List.class,
                    String.class,long.class,long.class,boolean.class,boolean.class,RealtyPlacementRange.class,long.class,boolean.class);
            var storeClass=Class.forName(RealtyBuild.class.getName()+"$Store");var storeCtor=storeClass.getDeclaredConstructor(java.nio.file.Path.class);
            ctor.setAccessible(true);storeCtor.setAccessible(true);var id=UUID.randomUUID();var file=dir.resolve("job.dat");
            var job=ctor.newInstance(id,UUID.randomUUID(),net.minecraft.world.level.Level.OVERWORLD,false,n*(rate+material)+20,plan,"Packed bed",10L,rate,true,true,range,10_000L,true);
            var store=storeCtor.newInstance(file);var advance=jobClass.getDeclaredMethod("advance");advance.setAccessible(true);advance.invoke(job);
            var prove=jobClass.getDeclaredMethod("proveFirstPlacement",int.class,BlockState.class);prove.setAccessible(true);check((boolean)prove.invoke(job,0,stone),"First verified change");
            var write=storeClass.getDeclaredMethod("write",jobClass);write.setAccessible(true);plan.prepare(dir,id);write.invoke(store,job);
            var loaded=storeCtor.newInstance(file);var saved=storeClass.getDeclaredField("job");saved.setAccessible(true);var resumed=saved.get(loaded);
            check(resumed!=null,"Restored from the real packed-plan sidecar");
            var mateStep=jobClass.getDeclaredMethod("mateStep",RealtyBuild.Step.class);mateStep.setAccessible(true);
            var done=jobClass.getDeclaredMethod("mateDone",RealtyBuild.Step.class);done.setAccessible(true);
            check(plan.get(0).equals(mateStep.invoke(resumed,plan.get(1))) && (boolean)done.invoke(resumed,plan.get(0))
                    && !(boolean)done.invoke(resumed,plan.get(1)),"Restored second half requires its own already-applied mate");
        }finally{
            try(var files=java.nio.file.Files.list(dir)){for(var file:files.toList())java.nio.file.Files.deleteIfExists(file);}
            java.nio.file.Files.deleteIfExists(dir);
        }
        h.succeed();
    }

    @net.neoforged.fml.common.EventBusSubscriber(modid="crypto_economy")
    public static class Guard {
        static ServerPlayer owner;static BlockPos denied;static boolean seen;
        @net.neoforged.bus.api.SubscribeEvent
        public static void stop(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent e){
            if(e.getPlayer()==owner && e.getPos().equals(denied)){e.setCanceled(true);seen=true;}
        }
    }

    @GameTest(template="empty",batch="realty_bed_reload",timeoutTicks=600)
    public static void pairedLargeReload(GameTestHelper h)throws Exception{
        var s=site(h);var p=s.p;var l=p.serverLevel();var foot=s.foot;var head=foot.east();bed(l,foot,Blocks.WHITE_BED);
        var order=UUID.randomUUID();var waitFuture=new java.util.concurrent.atomic.AtomicReference<Throwable>();
        var simple=q(s,s.cells,true,false);check(!simple.blocked() && simple.quote().replacement()==0,"No ordinary mode surcharge");
        var chain=RealtyLargePreflight.quote(p,s.offer,foot,s.cells.subList(0,1),RealtySpeed.SLOW,true,true,List.of(),()->true)
                .thenCompose(partial->{check(partial.blocked() && partial.blocker().reason().equals("bed_pair_required"),"Large partial footprint");return RealtyLargePreflight.quote(p,s.offer,foot,s.cells,RealtySpeed.SLOW,true,true,List.of(),()->true);})
                .thenCompose(all->{check(!all.blocked() && all.quote().replacement()==20,"Two paid cells once");
                    Guard.owner=p;Guard.denied=head;Guard.seen=false;
                    return RealtyLargePreflight.start(p,s.offer,foot,order,s.cells,RealtySpeed.SLOW,true,true,List.of(),all.quote(),"White bed",()->true);})
                .thenAccept(r->check(r.accepted(),"Large admission "+r.code())).whenComplete((ok,err)->waitFuture.set(err));
        class Progress{int phase;void next(){
            if(waitFuture.get()!=null)throw new AssertionError(waitFuture.get());
            var row=RealtyBuild.orders(p).stream().filter(o->o.id().equals(order)).findFirst().orElse(null);if(row==null)return;
            if(phase==0 && Guard.seen && row.status().equals("waiting_obstacle")){
                check(row.placed()==0 && l.getBlockState(foot).is(Blocks.WHITE_BED)&&l.getBlockState(head).is(Blocks.WHITE_BED),"Mate claim before changing either cell");
                Guard.owner=null;Guard.denied=null;phase++;return;
            }
            if(phase==1 && row.placed()==1){
                check(l.getBlockState(foot).is(Blocks.WATER) && l.getBlockState(head).is(Blocks.WHITE_BED),"No implicit removal of companion");
                // Use the mod's real shutdown checkpoint and subsequent async reload, not a forged cursor.
                RealtyBuild.stopping(new net.neoforged.neoforge.event.server.ServerStoppingEvent(p.server));phase++;return;
            }
            if(phase!=2 || !row.status().equals("completed"))return;
            check(row.placed()==2 && row.spentReplacement()==20 && l.getBlockState(head).is(Blocks.WATER),"Own recovered order finished second cell once");
            check(l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new net.minecraft.world.phys.AABB(foot).inflate(2)).isEmpty(),"No bed drops");
            h.succeed();
        }}
        var progress=new Progress();h.onEachTick(progress::next);
    }
}
