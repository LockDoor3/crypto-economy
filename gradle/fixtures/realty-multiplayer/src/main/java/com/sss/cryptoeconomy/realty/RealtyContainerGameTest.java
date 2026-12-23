package com.sss.cryptoeconomy.realty;

import com.sss.cryptoexchange.economy.GameWallet;
import com.sss.cryptoexchange.economy.RealtyAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.*;
import java.util.*;
import java.math.BigInteger;

@GameTestHolder("crypto_economy")
@PrefixGameTestTemplate(false)
public class RealtyContainerGameTest {
    private static void check(boolean b,String message){if(!b)throw new AssertionError(message);}
    record Site(ServerPlayer p,BlockPos pos,RealtyBuild.Offer offer,List<LitematicReader.Cell> cells){}
    private static Site site(GameTestHelper h)throws Exception{
        var p=RealtyServerGameTest.peer(h,"ContainerTest");
        var home=h.absolutePos(new BlockPos(1,1,1));var target=h.absolutePos(new BlockPos(5,1,4));
        p.setPos(home.getX()+.5,home.getY(),home.getZ()+.5);
        check(GameWallet.change(p.server,p.getUUID(),UUID.randomUUID(),BigInteger.ZERO,BigInteger.valueOf(5000000L)),"Funding");
        var gate=RealtyAccess.status(p);check(gate.unlocked()||RealtyAccess.confirm(p,gate.priceCents()).status().unlocked(),"Access");
        var bp=new LitematicReader.Blueprint("Container",List.of(new LitematicReader.Cell(BlockPos.ZERO,Blocks.WATER.defaultBlockState())));
        var offer=RealtyBuild.bindOriginal(p,RealtyBuild.beginOffer(p,p.position()),bp);
        p.serverLevel().setBlockAndUpdate(target.below(),Blocks.STONE.defaultBlockState());
        return new Site(p,target,offer,RealtyPose.transform(bp,target,0,false));
    }
    private static RealtyBuild.Preflight quote(Site s,boolean replace,boolean full){
        return RealtyBuild.preflight(s.p,s.offer,s.pos,s.cells,RealtySpeed.NORMAL,replace,full,List.of());
    }

    @GameTest(template="empty",batch="realty_container_guards",timeoutTicks=140)
    public static void containerGuards(GameTestHelper h)throws Exception{
        var s=site(h);var level=h.getLevel();var p=s.p;var pos=s.pos;
        p.getAbilities().mayBuild=false;check(quote(s,true,true).blocked(),"No build permission");p.getAbilities().mayBuild=true;
        var extra=new CompoundTag();extra.put("Items",new net.minecraft.nbt.ListTag());extra.putInt("UnknownState",3);
        check(!RealtyContainerRemoval.plainEmptyData(extra),"Unrecognized data");
        for(var block:List.of(Blocks.CHEST,Blocks.BARREL)){
            level.setBlockAndUpdate(pos,block.defaultBlockState());
            check(quote(s,false,false).blocked(),"Replacement off");
            var simple=quote(s,true,false);var full=quote(s,true,true);
            check(!simple.blocked() && simple.quote().replacement()==0,"Ordinary replacement "+block);
            check(!full.blocked() && full.quote().replacement()==10,"Full replacement "+block);
            var device=(RandomizableContainerBlockEntity)level.getBlockEntity(pos);
            device.startOpen(p);check(quote(s,true,true).blocked(),"Open container");device.stopOpen(p);
            device.setItem(0,new ItemStack(Items.DIAMOND));check(quote(s,true,true).blocked(),"Occupied");
            check(device.getItem(0).is(Items.DIAMOND),"No side effects when blocked");device.clearContent();
            var named=device.saveWithoutMetadata(level.registryAccess());named.putString("CustomName",Component.Serializer.toJson(Component.literal("Owner's box"),level.registryAccess()));
            device.loadWithComponents(named,level.registryAccess());check(quote(s,true,true).blocked(),"Custom name");
            level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());level.setBlockAndUpdate(pos,block.defaultBlockState());
            device=(RandomizableContainerBlockEntity)level.getBlockEntity(pos);
            device.getPersistentData().putInt("ownerValue",1);check(quote(s,true,true).blocked(),"Custom ForgeData");device.getPersistentData().remove("ownerValue");
            var saved=device.saveWithoutMetadata(level.registryAccess());var locked=saved.copy();locked.putString("Lock","leave alone");
            device.loadWithComponents(locked,level.registryAccess());check(quote(s,true,true).blocked(),"Lock");device.loadWithComponents(saved,level.registryAccess());
            device.setLootTable(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,ResourceLocation.withDefaultNamespace("chests/simple_dungeon")),123L);
            check(quote(s,true,true).blocked(),"Sealed loot chest");
            check(device.saveWithoutMetadata(level.registryAccess()).contains("LootTable"),"Survey generated loot");device.setLootTable(null,0L);
            level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
        }
        for(var block:List.of(Blocks.HOPPER,Blocks.SHULKER_BOX,Blocks.ENDER_CHEST,Blocks.TRAPPED_CHEST,Blocks.FURNACE)){
            level.setBlockAndUpdate(pos,block.defaultBlockState());check(quote(s,true,true).blocked(),"Other device: "+block);
        }
        var state=Blocks.CHEST.defaultBlockState().setValue(ChestBlock.TYPE,ChestType.LEFT);
        var otherPos=pos.relative(ChestBlock.getConnectedDirection(state));int flags=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
        level.setBlock(pos,state,flags);level.setBlock(otherPos,state.setValue(ChestBlock.TYPE,ChestType.RIGHT),flags);
        var other=(ChestBlockEntity)level.getBlockEntity(otherPos);other.setItem(0,new ItemStack(Items.EMERALD));
        check(quote(s,true,true).blocked(),"Double chest with occupied neighbor");other.clearContent();
        check(quote(s,true,true).blocked(),"Empty double chest also protected");
        level.setBlock(pos,Blocks.CHEST.defaultBlockState(),flags);
        check(quote(s,true,true).blocked(),"Half-connected neighbor");
        check(!RealtyBuild.validSavedTerms(Blocks.HOPPER.defaultBlockState(),Blocks.WATER.defaultBlockState(),123,10,true),"Persisted arbitrary machine denied");
        check(RealtyBuild.validSavedTerms(Blocks.BARREL.defaultBlockState(),Blocks.WATER.defaultBlockState(),123,10,true),"Recoverable empty candidate");
        check(!RealtyBuild.paidPlacementVisible(Blocks.CHEST.defaultBlockState(),Blocks.CHEST.defaultBlockState(),true),"Container is not a paid placement proof");
        var path=java.nio.file.Files.createTempFile(p.server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT),"test-container-checkpoint-",".bin");
        try{
            var plan=new RealtyPackedPlan(1);var id=UUID.randomUUID();
            plan.setStep(0,pos,Blocks.CHEST.defaultBlockState(),Blocks.AIR.defaultBlockState(),10,10);
            plan.write(path,id);var restored=RealtyPackedPlan.read(path,id,s.offer.range,true,RealtySpeed.NORMAL.cents());
            check(restored.get(0).before().is(Blocks.CHEST) && restored.get(0).breakFee()==10,"Saved candidate + fee");
        }finally{java.nio.file.Files.deleteIfExists(path);}
        h.succeed();
    }

    // Inject ordinary server-side activity at a real Forge protection hook. No client-only prediction involved.
    @net.neoforged.fml.common.EventBusSubscriber(modid="crypto_economy")
    public static final class FixtureHook {
        static ServerPlayer owner,vetoOwner;static BlockPos target,vetoTarget;static boolean used,vetoed;
        @net.neoforged.bus.api.SubscribeEvent
        public static void claim(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent e){
            if(vetoOwner!=null && e.getPlayer()==vetoOwner && e.getPos().equals(vetoTarget)){vetoed=true;e.setCanceled(true);}
        }
        @net.neoforged.bus.api.SubscribeEvent
        public static void beforeWrite(net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent event){
            if(owner==null || used || event.getEntity()!=owner || !event.getPos().equals(target))return;
            var be=owner.serverLevel().getBlockEntity(target);
            if(be instanceof BarrelBlockEntity barrel){barrel.setItem(0,new ItemStack(Items.IRON_INGOT));used=true;}
        }
    }

    @GameTest(template="empty",batch="realty_claim_veto",timeoutTicks=300)
    public static void replacementRespectsProtection(GameTestHelper h)throws Exception{
        var s=site(h);var p=s.p;var pos=s.pos;p.serverLevel().setBlockAndUpdate(pos,Blocks.CHEST.defaultBlockState());
        var chest=p.serverLevel().getBlockEntity(pos);var order=UUID.randomUUID();var q=quote(s,true,true);
        check(!q.blocked(),"Empty candidate");
        FixtureHook.vetoOwner=p;FixtureHook.vetoTarget=pos;FixtureHook.vetoed=false;
        var result=RealtyBuild.start(p,s.offer,pos,order,s.cells,RealtySpeed.NORMAL,true,true,List.of(),q.quote(),"Protected");
        check(result.accepted(),"Admitted before protection hook");
        h.succeedWhen(()->{
            var row=RealtyBuild.orders(p).stream().filter(o->o.id().equals(order)).findFirst().orElseThrow();
            h.assertTrue(FixtureHook.vetoed && "cancelled".equals(row.status()),"Wait for normal protected cancellation");
            h.assertTrue(row.placed()==0 && row.spentReplacement()==0 && p.serverLevel().getBlockEntity(pos)==chest,"Veto preserves box and fee");
            FixtureHook.vetoOwner=null;FixtureHook.vetoTarget=null;
        });
    }

    @GameTest(template="empty",batch="realty_container_fill",timeoutTicks=440)
    public static void largeReplacementRechecksAndResumes(GameTestHelper h)throws Exception{
        var s=site(h);var p=s.p;var l=p.serverLevel();var pos=s.pos;var state=Blocks.BARREL.defaultBlockState();l.setBlockAndUpdate(pos,state);
        var barrel=(BarrelBlockEntity)l.getBlockEntity(pos);
        barrel.setItem(0,new ItemStack(Items.IRON_INGOT));
        var order=UUID.randomUUID();
        RealtyLargePreflight.quote(p,s.offer,pos,s.cells,RealtySpeed.NORMAL,true,true,List.of(),()->true).thenAccept(blocked->{
            check(blocked.blocked(),"Large survey must reject a filled barrel");
            barrel.clearContent();
            RealtyLargePreflight.quote(p,s.offer,pos,s.cells,RealtySpeed.NORMAL,true,true,List.of(),()->true).thenAccept(q->{
                check(!q.blocked() && q.quote().replacement()==10,"Large estimate");
                // Real 10-cent fee must survive each later pause, not recur at every retry.
                FixtureHook.owner=p;FixtureHook.target=pos;FixtureHook.used=false;
                RealtyLargePreflight.start(p,s.offer,pos,order,s.cells,RealtySpeed.NORMAL,true,true,List.of(),q.quote(),"Container",()->true).thenAccept(r->{
                    check(r.accepted(),"Large server start: "+r.code());
                });
            });
        });
        class Progress{boolean resumed;void next(){
            var row=RealtyBuild.orders(p).stream().filter(o->o.id().equals(order)).findFirst().orElse(null);
            if(!resumed && FixtureHook.used && row!=null && row.status().equals("waiting_obstacle")){
                check(l.getBlockEntity(pos)==barrel && barrel.getItem(0).is(Items.IRON_INGOT) && row.placed()==0,"Paused, no loss / no world mutation");
                barrel.removeItemNoUpdate(0);barrel.setChanged();resumed=true;
            }
            if(!resumed||row==null||!row.status().equals("completed"))return;
            check(row.placed()==1 && row.spentReplacement()==10 && l.getBlockState(pos).is(Blocks.WATER),"Exactly one paid change");
            check(l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new AABB(pos).inflate(1.0)).isEmpty(),"No dropped storage or item");
            FixtureHook.owner=null;FixtureHook.target=null;h.succeed();
        }}
        var progress=new Progress();h.onEachTick(progress::next);
    }
}
