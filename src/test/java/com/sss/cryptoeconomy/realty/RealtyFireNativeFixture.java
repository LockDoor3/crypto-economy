
package com.sss.cryptoeconomy.realty;

import java.lang.reflect.Field;
import java.math.BigInteger;
import java.nio.file.*;
import java.util.*;
import com.mojang.authlib.GameProfile;
import com.sss.cryptoeconomy.ShopResearch;
import com.sss.cryptoexchange.economy.GameWallet;
import com.sss.cryptoexchange.economy.RealtyAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.PortalShape;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

@EventBusSubscriber(modid="crypto_economy")
public final class RealtyFireNativeFixture {
    private static ServerPlayer player;private static UUID order;
    private static long charged;private static BigInteger balanceBefore;
    private static boolean done, learned, woodLearned;private static int start;
    private static BlockPos portal, side, sideSupport;
    private static final Map<BlockPos,BlockState> EXPECTED=new LinkedHashMap<>();
    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
    private static Field f(Class<?> c,String name)throws Exception{var v=c.getDeclaredField(name);v.setAccessible(true);return v;}
    private static void must(boolean v,String s){if(!v)throw new AssertionError(s);}
    private static void frame(net.minecraft.server.level.ServerLevel level,BlockPos bottom){
        for(int x=0;x<4;x++)for(int y=0;y<5;y++){
            var pos=bottom.offset(x,y,0);
            level.setBlock(pos,x==0||x==3||y==0||y==4?Blocks.OBSIDIAN.defaultBlockState():Blocks.AIR.defaultBlockState(),FLAGS);
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void onTick(ServerTickEvent.Post e) throws Exception {
        if(done||!Boolean.getBoolean("crypto.economy.fireFixture"))return;
        Path dir=Path.of(".").toAbsolutePath().normalize();
        if(!dir.getParent().getFileName().toString().equals("fire-native-verify")||!dir.getFileName().toString().equals("native-server"))
            throw new IllegalStateException("Fixture directory only");
        var server=e.getServer();var level=server.overworld();String result=null;
        try{
            if(server.getTickCount()<5)return;
            if(player==null){
                level.setChunkForced(0,0,true);level.getChunkAt(new BlockPos(2,150,2));
                player=FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"FlameFixture"));player.setPos(.5,150,.5);
                ((Map<UUID,ServerPlayer>)f(PlayerList.class,"playersByUUID").get(server.getPlayerList())).put(player.getUUID(),player);
                must(GameWallet.change(server,player.getUUID(),UUID.randomUUID(),BigInteger.ZERO,BigInteger.valueOf(5000000L)),"isolated wallet");
                var gate=RealtyAccess.status(player);if(!gate.unlocked())must(RealtyAccess.confirm(player,gate.priceCents()).status().unlocked(),"native access");
                var site=new BlockPos(2,150,2); var fire=Blocks.FIRE.defaultBlockState();var soul=Blocks.SOUL_FIRE.defaultBlockState();
                level.setBlock(site.below(),Blocks.NETHERRACK.defaultBlockState(),FLAGS);
                level.setBlock(site.offset(2,-1,0),Blocks.SOUL_SOIL.defaultBlockState(),FLAGS);
                side=site.offset(4,0,0);sideSupport=side.east();level.setBlock(side.below(),Blocks.AIR.defaultBlockState(),FLAGS);
                level.setBlock(sideSupport,Blocks.AIR.defaultBlockState(),FLAGS);
                var base=new BlockPos(9,149,2); frame(level,base);portal=base.offset(1,1,0);
                EXPECTED.put(site,fire);EXPECTED.put(site.offset(2,0,0),soul);EXPECTED.put(side,fire);EXPECTED.put(portal,fire);
                for(var pos:EXPECTED.keySet())level.setBlock(pos,Blocks.AIR.defaultBlockState(),FLAGS);
                must(PortalShape.findEmptyPortalShape(level,portal,Direction.Axis.X).isPresent(),"native valid portal frame upfront");
                must(RealtyBuild.missingResearch(player,Blocks.FIRE,false).equals(List.of(Items.FLINT_AND_STEEL))&&RealtyBuild.missingResearch(player,Blocks.SOUL_FIRE,false).equals(List.of(Items.FLINT_AND_STEEL)),"both require studied ignition");
                var cells=new ArrayList<LitematicReader.Cell>();
                for(var entry:EXPECTED.entrySet())cells.add(new LitematicReader.Cell(entry.getKey().subtract(site),entry.getValue()));
                cells.add(new LitematicReader.Cell(sideSupport.subtract(site),Blocks.OAK_PLANKS.defaultBlockState()));
                var bp=new LitematicReader.Blueprint("Fire native fixture",cells);
                var offer=RealtyBuild.bindOriginal(player,RealtyBuild.beginOffer(player,player.position()),bp);must(offer!=null,"real quote offer");
                var active=RealtyPose.transform(bp,site,0,false);var speed=RealtySpeed.INSTANT;
                var q=RealtyBuild.preflight(player,offer,site,active,speed,false,false,List.of());
                must(!q.blocked()&&q.quote().blocks()==5&&q.quote().materials()==8&&q.blocker()!=null&&q.blocker().reason().equals("materials_unstudied"),"four flames four cents, researched tool advisory: "+q);
                var rows=RealtyPlacementData.palette(player,bp,Set.of(),null);
                must(rows.size()==3&&rows.stream().filter(row->row.id().getPath().contains("fire")).allMatch(row->row.icon().is(Items.FLINT_AND_STEEL)&&row.studyRequired()&&row.unstudied().equals(List.of(Items.FLINT_AND_STEEL))),"material icons are flint and steel, lock visible");
                balanceBefore=GameWallet.balance(server,player.getUUID());charged=q.quote().total();order=UUID.randomUUID();
                var placed=RealtyBuild.start(player,offer,site,order,active,speed,false,false,List.of(),q.quote(),"Flame fixture");
                must(placed.accepted(),"real order accepted "+placed);start=server.getTickCount();
            }else if(!learned){
                for(var pos:EXPECTED.keySet())must(level.getBlockState(pos).isAir(),"no premature ignition before research");
                if(server.getTickCount()<start+25)return;
                var mark=ShopResearch.class.getDeclaredMethod("mark",ServerPlayer.class,ItemStack.class);mark.setAccessible(true);
                mark.invoke(null,player,new ItemStack(Items.FLINT_AND_STEEL));learned=true;
                must(RealtyBuild.missingResearch(player,Blocks.FIRE,false).isEmpty()&&RealtyBuild.missingResearch(player,Blocks.SOUL_FIRE,false).isEmpty(),"study unlocks both");
            }else if(!woodLearned){
                if(server.getTickCount()<start+60)return;
                must(level.getBlockState(side).isAir()&&level.getBlockState(sideSupport).isAir(),"side flame waits for locked support");
                must(RealtyBuild.missingResearch(player,Blocks.OAK_PLANKS,false).contains(Items.OAK_PLANKS),"support still unstudied");
                var mark=ShopResearch.class.getDeclaredMethod("mark",ServerPlayer.class,ItemStack.class);mark.setAccessible(true);
                mark.invoke(null,player,new ItemStack(Items.OAK_PLANKS));woodLearned=true;
            }else{
                var history=RealtyBuild.orders(player).stream().filter(o->o.id().equals(order)).findFirst();
                if(history.isEmpty()||!history.get().status().equals("completed")){
                    if(server.getTickCount()<start+500)return;
                    throw new AssertionError("Order did not finish: "+history);
                }
                var last=history.get();
                must(last.blocks()==5&&last.placed()==5&&last.refund()==0&&last.charged()==charged&&last.spent()==charged,"exact settlement "+last);
                for(var entry:EXPECTED.entrySet()){
                    var found=level.getBlockState(entry.getKey());
                    must(RealtyFirePlacement.sameFire(entry.getValue(),found),"native exact flame "+entry.getKey()+": "+found);
                    must(found.canSurvive(level,entry.getKey()),"native survival");
                }
                must(level.getBlockState(sideSupport).is(Blocks.OAK_PLANKS),"deferred side fuel installed before flame");
                must(level.getBlockState(portal.above()).isAir()&&level.getBlockState(portal.east()).isAir(),"automatic portal suppressed only at Realty ignition");
                must(GameWallet.balance(server,player.getUUID()).equals(balanceBefore.subtract(BigInteger.valueOf(charged))),"wallet exact 4 cents materials plus normal fees");
                must(player.getInventory().countItem(Items.FLINT_AND_STEEL)==0,"no tool purchased or consumed");
                // Direct vanilla fire in another frame must still create a portal; the scoped hook cannot leak.
                var base=new BlockPos(9,149,6);frame(level,base);
                var direct=base.offset(1,1,0);
                level.setBlock(direct,Blocks.FIRE.defaultBlockState(),FLAGS);
                must(level.getBlockState(direct).is(Blocks.NETHER_PORTAL),"ordinary vanilla portal outside Realty still works");
                result="PASS native 4 flames + 1 planned plank: unstudied fire waits; unstudied side support deferred and then installed; normal/soul/portal flames exact; 4 cents fire + 4 plank + labor & fee; no tool inventory use; only Realty portal creation suppressed.";
            }
        }catch(Throwable failure){failure.printStackTrace();result="FAIL "+failure;}
        if(result!=null){done=true;System.out.println(result);Files.writeString(dir.resolve("fire-result.txt"),result);server.halt(false);}
    }
}
