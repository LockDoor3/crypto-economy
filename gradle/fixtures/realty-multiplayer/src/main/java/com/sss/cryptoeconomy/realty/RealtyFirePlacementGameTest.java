package com.sss.cryptoeconomy.realty;

import java.lang.reflect.Field;
import java.math.BigInteger;
import java.util.*;
import com.mojang.authlib.GameProfile;
import com.sss.cryptoeconomy.ShopMaterialPrice;
import com.sss.cryptoeconomy.ShopResearch;
import com.sss.cryptoexchange.economy.GameWallet;
import com.sss.cryptoexchange.economy.RealtyAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.PortalShape;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/** Native ignition, pricing/study even with missing price, portal isolation, and deferred side support. */
@GameTestHolder("crypto_economy")
@PrefixGameTestTemplate(false)
public final class RealtyFirePlacementGameTest {
    private static Field f(Class<?> c,String name)throws Exception{var v=c.getDeclaredField(name);v.setAccessible(true);return v;}
    private static void must(boolean v,String s){if(!v)throw new AssertionError(s);}
    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
    @GameTest(template="empty",batch="realty_native_fire_ignition",timeoutTicks=600)
    public static void firePlacement(GameTestHelper h)throws Exception{
        var state=new Fixture(h);
        h.onEachTick(()->{
            try{state.tick();}
            catch(Exception e){throw new RuntimeException(e);}
        });
    }
    private static final class Fixture{
        final GameTestHelper h;final MinecraftServer server;final ServerLevel level;final ServerPlayer player;final Map<UUID,ServerPlayer> players;
        final Map<Item,BigInteger> originalPrices; final Map<MinecraftServer,Map<Item,BigInteger>> overrides;
        final java.lang.reflect.Method mark,revision;
        final BlockState air=Blocks.AIR.defaultBlockState(),fire=Blocks.FIRE.defaultBlockState(),soul=Blocks.SOUL_FIRE.defaultBlockState();
        final Map<BlockPos,BlockState> expected=new LinkedHashMap<>();
        java.util.concurrent.CompletableFuture<RealtyBuild.Result> pending;
        UUID order;long charged;BigInteger balanceBefore;int phase,start=-1;boolean learned,done,sawDependency;
        BlockPos portal,portalBase,sideFuel;
        @SuppressWarnings("unchecked") Fixture(GameTestHelper helper)throws Exception{
            h=helper;level=h.getLevel();server=level.getServer();var home=h.absolutePos(new BlockPos(0,5,0));
            player=FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"FlameFixture"));player.setPos(home.getX()+.5,home.getY(),home.getZ()+.5);
            players=(Map<UUID,ServerPlayer>)f(PlayerList.class,"playersByUUID").get(server.getPlayerList());players.put(player.getUUID(),player);
            must(GameWallet.change(server,player.getUUID(),UUID.randomUUID(),BigInteger.ZERO,BigInteger.valueOf(5000000L)),"isolated wallet");
            var gate=RealtyAccess.status(player);if(!gate.unlocked())must(RealtyAccess.confirm(player,gate.priceCents()).status().unlocked(),"native access");
            mark=ShopResearch.class.getDeclaredMethod("mark",ServerPlayer.class,ItemStack.class);mark.setAccessible(true);
            revision=ShopMaterialPrice.class.getDeclaredMethod("pricesChanged");revision.setAccessible(true);
            var cls=Class.forName("com.sss.cryptoeconomy.ShopPriceOverrides");
            overrides=(Map<MinecraftServer,Map<Item,BigInteger>>)f(cls,"PRICES").get(null);originalPrices=overrides.get(server);
            beginFour();
        }
        void override(BigInteger price)throws Exception{
            var copy=new HashMap<Item,BigInteger>();if(originalPrices!=null)copy.putAll(originalPrices);
            copy.put(Items.FLINT_AND_STEEL,price);overrides.put(server,Map.copyOf(copy));revision.invoke(null);
        }
        void frame(BlockPos bottom){
            for(int x=0;x<4;x++)for(int y=0;y<5;y++){
                var pos=bottom.offset(x,y,0);
                level.setBlock(pos,x==0||x==3||y==0||y==4?Blocks.OBSIDIAN.defaultBlockState():air,FLAGS);
            }
        }
        void clearFrame(BlockPos bottom){for(int x=0;x<4;x++)for(int y=0;y<5;y++)level.setBlock(bottom.offset(x,y,0),air,FLAGS);}
        RealtyBuild.Preflight quoteBoth(RealtyBuild.Offer offer,BlockPos origin,List<LitematicReader.Cell> targets,RealtySpeed speed,boolean replace,boolean full){
            var eager=RealtyBuild.preflight(player,offer,origin,targets,speed,replace,full,List.of());
            var future=RealtyLargePreflight.quote(player,offer,origin,targets,speed,replace,full,List.of(),()->true);
            for(int i=0;i<200&&!future.isDone();i++)RealtyLargePreflight.tick(server);
            must(future.isDone(),"packed survey completes");var packed=future.join();
            must(eager.blocked()==packed.blocked()&&(!eager.blocked()?eager.quote().equals(packed.quote()):Objects.equals(eager.blocker().reason(),packed.blocker().reason())),"eager/packed fire parity");
            return eager;
        }
        void beginFour()throws Exception{
            var site=h.absolutePos(new BlockPos(2,5,2));
            level.setBlock(site.below(),Blocks.NETHERRACK.defaultBlockState(),FLAGS);
            level.setBlock(site.offset(2,-1,0),Blocks.SOUL_SOIL.defaultBlockState(),FLAGS);
            var side=site.offset(4,0,0);level.setBlock(side.below(),air,FLAGS);sideFuel=side.east();
            level.setBlock(sideFuel,Blocks.OAK_PLANKS.defaultBlockState(),FLAGS);
            portalBase=site.offset(7,-1,0);frame(portalBase);portal=portalBase.offset(1,1,0);
            expected.put(site,fire);expected.put(site.offset(2,0,0),soul);expected.put(side,fire.setValue(FireBlock.EAST,true));expected.put(portal,fire);
            for(var pos:expected.keySet())level.setBlock(pos,air,FLAGS);
            must(PortalShape.findEmptyPortalShape(level,portal,Direction.Axis.X).isPresent(),"native valid portal frame upfront");
            var cells=new ArrayList<LitematicReader.Cell>();for(var entry:expected.entrySet())cells.add(new LitematicReader.Cell(entry.getKey().subtract(site),entry.getValue()));
            var bp=new LitematicReader.Blueprint("Fire native fixture",cells);
            var offer=RealtyBuild.bindOriginal(player,RealtyBuild.beginOffer(player,player.position()),bp);must(offer!=null,"real quote offer");
            var active=RealtyPose.transform(bp,site,0,false);var speed=RealtySpeed.INSTANT;
            override(BigInteger.valueOf(99999));
            must(BigInteger.valueOf(99999).equals(ShopMaterialPrice.realtyCents(server,Items.FLINT_AND_STEEL,1)),"actual override exists");
            must(quoteBoth(offer,site,active,speed,false,false).quote().materials()==4,"expensive tool cannot raise flame price");
            override(BigInteger.ZERO);
            must(ShopMaterialPrice.realtyCents(server,Items.FLINT_AND_STEEL,1)==null,"unavailable ignition tool price test");
            must(RealtyBuild.missingResearch(player,Blocks.FIRE,false).equals(List.of(Items.FLINT_AND_STEEL))
                    &&RealtyBuild.missingResearch(player,Blocks.SOUL_FIRE,false).equals(List.of(Items.FLINT_AND_STEEL)),"both require studied ignition even without a tool price");
            for(int mode=0;mode<3;mode++){
                var q=quoteBoth(offer,site,active,speed,mode==1,mode==2);
                must(!q.blocked()&&q.quote().blocks()==4&&q.quote().materials()==4&&q.blocker()!=null
                        &&q.blocker().reason().equals("materials_unstudied"),"four flames four cents, researched tool advisory: "+q);
            }
            var rows=RealtyPlacementData.palette(player,bp,Set.of(),null);
            must(rows.size()==2&&rows.stream().allMatch(row->row.icon().is(Items.FLINT_AND_STEEL)&&row.studyRequired()
                    &&row.unstudied().equals(List.of(Items.FLINT_AND_STEEL))&&!row.fromInventory()),"material icons are flint and steel, lock visible, no stock");
            var q=quoteBoth(offer,site,active,speed,false,false);
            balanceBefore=GameWallet.balance(server,player.getUUID());charged=q.quote().total();order=UUID.randomUUID();
            pending=RealtyLargePreflight.start(player,offer,site,order,active,speed,false,false,List.of(),q.quote(),"Flame fixture",()->true);
        }
        void beginDependency()throws Exception{
            for(var pos:expected.keySet())level.setBlock(pos,air,FLAGS);clearFrame(portalBase);level.setBlock(sideFuel,air,FLAGS);
            var outside=portalBase.offset(0,0,4);frame(outside);var direct=outside.offset(1,1,0);
            level.setBlock(direct,fire,FLAGS);must(level.getBlockState(direct).is(Blocks.NETHER_PORTAL),"vanilla external portal unaffected");clearFrame(outside);
            var site=h.absolutePos(new BlockPos(4,5,8));sideFuel=site.east();level.setBlock(site.below(),air,FLAGS);
            level.setBlock(site,air,FLAGS);level.setBlock(sideFuel,air,FLAGS);
            expected.clear();expected.put(site,fire.setValue(FireBlock.EAST,true));expected.put(sideFuel,Blocks.OAK_PLANKS.defaultBlockState());
            mark.invoke(null,player,new ItemStack(Items.OAK_PLANKS));var tool=new ItemStack(Items.FLINT_AND_STEEL);tool.setDamageValue(7);
            must(player.getInventory().add(tool),"isolated inventory tool");
            var cells=List.of(new LitematicReader.Cell(BlockPos.ZERO,expected.get(site)),new LitematicReader.Cell(new BlockPos(1,0,0),expected.get(sideFuel)));
            var bp=new LitematicReader.Blueprint("Deferred side",cells);
            var offer=RealtyBuild.bindOriginal(player,RealtyBuild.beginOffer(player,player.position()),bp);must(offer!=null,"second offer");
            var active=RealtyPose.transform(bp,site,0,false);var speed=RealtySpeed.SLOW;
            var q=quoteBoth(offer,site,active,speed,false,false);must(!q.blocked()&&q.blocker()==null,"learned quote");
            var prices=RealtyQuote.calculateDetailed(player,active,speed.cents(player));
            var frozen=new ArrayList<RealtyBuild.Step>();for(var pos:expected.keySet())frozen.add(new RealtyBuild.Step(pos,air,expected.get(pos),prices.cellCents().get(pos),0));
            balanceBefore=GameWallet.balance(server,player.getUUID());charged=q.quote().total();order=UUID.randomUUID();
            // The deliberately reversed accepted plan exercises durable multi-side deferral.
            must(RealtyBuild.commitPlan(player,offer,order,speed,false,"Future side support",q.quote(),frozen,Map.of()).accepted(),"legacy reversed plan accepted");
        }
        void tick()throws Exception{
            if(done)return;
            if(pending!=null){
                if(!pending.isDone())return;
                var accepted=pending.join();must(accepted.accepted(),"packed order accepted "+accepted);pending=null;start=server.getTickCount();
            }
            if(!learned){
                for(var pos:expected.keySet())must(level.getBlockState(pos).isAir(),"no premature ignition before research");
                if(server.getTickCount()<start+25)return;
                mark.invoke(null,player,new ItemStack(Items.FLINT_AND_STEEL));learned=true;
                must(RealtyBuild.missingResearch(player,Blocks.FIRE,false).isEmpty()
                        &&RealtyBuild.missingResearch(player,Blocks.SOUL_FIRE,false).isEmpty(),"study unlocks both even unavailable price");
                return;
            }
            if(phase==1){
                var stores=(Map<?,?>)f(RealtyBuild.class,"STORES").get(null);var store=stores.get(server);
                if(store!=null){var job=f(store.getClass(),"job").get(store);
                    if(job!=null&&!((RealtyDependencyOrder)f(job.getClass(),"dependencies").get(job)).unchanged())sawDependency=true;}
            }
            var history=RealtyBuild.orders(player).stream().filter(o->o.id().equals(order)).findFirst();
            if(history.isEmpty()||!history.get().status().equals("completed"))return;
            var last=history.get();
            must(last.blocks()==expected.size()&&last.placed()==expected.size()&&last.refund()==0&&last.charged()==charged&&last.spent()==charged,"exact settlement "+last);
            for(var entry:expected.entrySet()){
                var found=level.getBlockState(entry.getKey());must(RealtyBuild.placementMatches(entry.getValue(),found),"native exact placement "+entry.getKey()+": "+found);
                if(RealtyFirePlacement.fire(found))must(found.canSurvive(level,entry.getKey()),"native survival");
            }
            must(GameWallet.balance(server,player.getUUID()).equals(balanceBefore.subtract(BigInteger.valueOf(charged))),"wallet exact");
            if(phase==0){
                must(level.getBlockState(portal.above()).isAir()&&level.getBlockState(portal.east()).isAir(),"automatic portal suppressed only at Realty ignition");
                must(player.getInventory().countItem(Items.FLINT_AND_STEEL)==0,"no tool purchased or consumed");
                phase=1;beginDependency();return;
            }
            must(sawDependency,"live planned side dependency durably reordered");
            int tools=0;for(int i=0;i<player.getInventory().getContainerSize();i++){var stack=player.getInventory().getItem(i);
                if(stack.is(Items.FLINT_AND_STEEL)){tools+=stack.getCount();must(stack.getDamageValue()==7,"tool durability unchanged");}}
            must(tools==1,"tool not consumed");
            for(var pos:expected.keySet())level.setBlock(pos,air,FLAGS);
            if(originalPrices==null)overrides.remove(server);else overrides.put(server,originalPrices);revision.invoke(null);
            players.remove(player.getUUID());done=true;h.succeed();
        }
    }
}
