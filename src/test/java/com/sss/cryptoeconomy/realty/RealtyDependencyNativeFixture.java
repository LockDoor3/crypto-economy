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
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/** Separate local-Minecraft native test; never enabled in the user's game or production JAR. */
@EventBusSubscriber(modid="crypto_economy")
public final class RealtyDependencyNativeFixture {
    private static ServerPlayer player;private static UUID order;
    private static long charged;private static BigInteger balanceBefore;
    private static boolean done,sawJournal;private static int phase;
    private static BlockPos site;
    private static final Map<BlockPos,BlockState> EXPECTED=new LinkedHashMap<>();
    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
    private static Field f(Class<?> c,String name)throws Exception{var v=c.getDeclaredField(name);v.setAccessible(true);return v;}
    private static void must(boolean v,String s){if(!v)throw new AssertionError(s);}
    private static BlockState sign(Direction d){return Blocks.OAK_WALL_SIGN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,d);}
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void onTick(ServerTickEvent.Post e) throws Exception {
        if(done||!Boolean.getBoolean("crypto.economy.dependencyFixture"))return;
        Path dir=Path.of(".").toAbsolutePath().normalize();
        if(!dir.getParent().getFileName().toString().equals("attachment-order-verify")||!dir.getFileName().toString().equals("native-server"))
            throw new IllegalStateException("Fixture directory only");
        var server=e.getServer();var level=server.overworld();String result=null;
        try{
            if(server.getTickCount()<5)return;
            if(player==null){
                level.setChunkForced(0,0,true);level.getChunkAt(new BlockPos(2,150,2));
                player=FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"SignFixture"));player.setPos(.5,150,.5);
                ((Map<UUID,ServerPlayer>)f(PlayerList.class,"playersByUUID").get(server.getPlayerList())).put(player.getUUID(),player);
                must(GameWallet.change(server,player.getUUID(),UUID.randomUUID(),BigInteger.ZERO,BigInteger.valueOf(5000000L)),"isolated wallet");
                var gate=RealtyAccess.status(player);if(!gate.unlocked())must(RealtyAccess.confirm(player,gate.priceCents()).status().unlocked(),"native access");
                var mark=ShopResearch.class.getDeclaredMethod("mark",ServerPlayer.class,ItemStack.class);mark.setAccessible(true);
                for(var item:List.of(Items.STONE,Items.OAK_SIGN))mark.invoke(null,player,new ItemStack(item));
                begin(server,true);
            }else{
                var stores=(Map<?,?>)f(RealtyBuild.class,"STORES").get(null);var s=stores.get(server);
                if(s!=null){var job=f(s.getClass(),"job").get(s);
                    if(job!=null){
                        var dep=(RealtyDependencyOrder)f(job.getClass(),"dependencies").get(job);
                        if(!dep.unchanged()){
                            must(phase==0,"new preordered plan must not need migration");
                            sawJournal=true;
                        }
                    }
                }
                var history=RealtyBuild.orders(player).stream().filter(o->o.id().equals(order)).findFirst();
                if(history.isEmpty()||!history.get().status().equals("completed")){
                    if(server.getTickCount()<800)return;
                    throw new AssertionError("Order did not finish: "+history);
                }
                var last=history.get();
                must(last.blocks()==4&&last.placed()==4&&last.refund()==0&&last.charged()==charged&&last.spent()==charged,"all native placements billed once");
                for(var entry:EXPECTED.entrySet()){
                    var found=level.getBlockState(entry.getKey());
                    must(RealtyBuild.placementMatches(entry.getValue(),found),"native exact placement "+entry.getKey()+": "+found);
                    if(found.getBlock() instanceof WallSignBlock)must(found.canSurvive(level,entry.getKey()),"native sign survives on a sign");
                }
                must(GameWallet.balance(server,player.getUUID()).equals(balanceBefore.subtract(BigInteger.valueOf(charged))),"wallet exact: no refund/duplicate debit");
                must(level.getEntitiesOfClass(ItemEntity.class,new AABB(site).inflate(20)).isEmpty(),"no construction drops");
                if(phase==0){
                    must(sawJournal,"legacy order migrated by live runtime");
                    phase=1;begin(server,false);return;
                }
                result="PASS native legacy order durably migrated and new order sorted: 2 orders, 8 exact placements, 6 wall-signs with sign-to-sign support; real wallet charges only once, no drops/refunds.";
            }
        }catch(Throwable failure){failure.printStackTrace();result="FAIL "+failure;}
        if(result!=null){done=true;System.out.println(result);Files.writeString(dir.resolve("dependency-result.txt"),result);server.halt(false);}
    }
    private static void begin(MinecraftServer server,boolean legacy)throws Exception{
        var level=server.overworld();site=new BlockPos(legacy?2:8,150,2);var air=Blocks.AIR.defaultBlockState();
        var a=site.offset(0,0,1);var b=site.offset(1,0,1);var c=site.offset(1,0,0);var support=site.offset(2,0,0);
        EXPECTED.clear();EXPECTED.put(support,Blocks.STONE.defaultBlockState());EXPECTED.put(a,sign(Direction.WEST));
        EXPECTED.put(b,sign(Direction.SOUTH));EXPECTED.put(c,sign(Direction.WEST));
        for(var pos:EXPECTED.keySet())level.setBlock(pos,air,FLAGS);
        var cells=new ArrayList<LitematicReader.Cell>();
        for(var entry:EXPECTED.entrySet())cells.add(new LitematicReader.Cell(entry.getKey().subtract(site),entry.getValue()));
        var bp=new LitematicReader.Blueprint("Sign chain",cells);
        var offer=RealtyBuild.bindOriginal(player,RealtyBuild.beginOffer(player,player.position()),bp);must(offer!=null,"real quote offer");
        var active=RealtyPose.transform(bp,site,0,false);var speed=RealtySpeed.SLOW;
        var q=RealtyBuild.preflight(player,offer,site,active,speed,false,false,List.of());
        must(!q.blocked()&&q.quote().blocks()==4,"real chain quote");
        balanceBefore=GameWallet.balance(server,player.getUUID());charged=q.quote().total();order=UUID.randomUUID();
        RealtyBuild.Result result;
        if(legacy){
            var prices=RealtyQuote.calculateDetailed(player,active,speed.cents(player));
            var frozen=new ArrayList<RealtyBuild.Step>();
            for(var p:List.of(support,a,b,c)){
                must(prices.cellCents().containsKey(p),"exact cost");
                frozen.add(new RealtyBuild.Step(p,air,EXPECTED.get(p),prices.cellCents().get(p),0));
            }
            // Deliberately pass the accepted old ordering; do not call the new topological planner.
            result=RealtyBuild.commitPlan(player,offer,order,speed,false,"Legacy fixture",q.quote(),frozen,Map.of());
        }else result=RealtyBuild.start(player,offer,site,order,active,speed,false,false,List.of(),q.quote(),"New fixture");
        must(result.accepted(),"real order accepted "+result);
    }
}
