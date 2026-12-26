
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
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

@EventBusSubscriber(modid="crypto_economy")
public final class RealtyAquaticNativeFixture {
    private static ServerPlayer player;private static UUID order;
    private static long charged,expectedRefund;private static BigInteger balanceBefore;
    private static boolean done;private static int phase;
    private static BlockPos site,solid;
    private static final Map<BlockPos,BlockState> PLANTS=new LinkedHashMap<>();
    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
    private static Field f(Class<?> c,String name)throws Exception{var v=c.getDeclaredField(name);v.setAccessible(true);return v;}
    private static void must(boolean v,String s){if(!v)throw new AssertionError(s);}
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void onTick(ServerTickEvent.Post e) throws Exception {
        if(done||!Boolean.getBoolean("crypto.economy.aquaticFixture"))return;
        Path dir=Path.of(".").toAbsolutePath().normalize();
        if(!dir.getParent().getFileName().toString().equals("aquatic-source-native-verify")||!dir.getFileName().toString().equals("native-server"))
            throw new IllegalStateException("Fixture directory only");
        var server=e.getServer();var level=server.overworld();String result=null;
        try{
            if(server.getTickCount()<5)return;
            if(player==null){
                level.setChunkForced(0,0,true);level.getChunkAt(new BlockPos(2,150,2));
                player=FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"AquaticFixture"));player.setPos(.5,150,.5);
                ((Map<UUID,ServerPlayer>)f(PlayerList.class,"playersByUUID").get(server.getPlayerList())).put(player.getUUID(),player);
                must(GameWallet.change(server,player.getUUID(),UUID.randomUUID(),BigInteger.ZERO,BigInteger.valueOf(5000000L)),"isolated wallet");
                var gate=RealtyAccess.status(player);if(!gate.unlocked())must(RealtyAccess.confirm(player,gate.priceCents()).status().unlocked(),"native access");
                var mark=ShopResearch.class.getDeclaredMethod("mark",ServerPlayer.class,ItemStack.class);mark.setAccessible(true);
                mark.invoke(null,player,new ItemStack(Items.STONE));
                begin(server,false);
            }else{
                var history=RealtyBuild.orders(player).stream().filter(o->o.id().equals(order)).findFirst();
                if(history.isEmpty()||!Set.of("completed","completed_partial").contains(history.get().status())){
                    if(server.getTickCount()<950)return;
                    throw new AssertionError("Order did not finish: "+history);
                }
                var last=history.get();
                must(last.blocks()==(phase==0?1:6)&&last.placed()==1&&last.refund()==expectedRefund
                      &&last.charged()==charged&&last.spent()==charged-expectedRefund,"exact settlement "+last);
                must(level.getBlockState(solid).is(Blocks.STONE),"real following block placed");
                for(var entry:PLANTS.entrySet()){
                    var found=level.getBlockState(entry.getKey());
                    must(found.getBlock()==entry.getValue().getBlock()&&RealtyBuild.waterSatisfiedByPlant(Blocks.WATER.defaultBlockState(),found,false),"plant source survives "+entry.getKey()+": "+found);
                }
                must(GameWallet.balance(server,player.getUUID()).equals(balanceBefore.subtract(BigInteger.valueOf(charged-expectedRefund))),"wallet exact: refund of unworked water only");
                must(level.getEntitiesOfClass(ItemEntity.class,new AABB(site).inflate(20)).isEmpty(),"no construction drops");
                System.out.println("PASS: native order phase "+phase+", actual 1 stone placed, 5 plant sources preserved, refund "+expectedRefund+", charged "+charged);
                if(phase==0){phase=1;begin(server,true);return;}
                result="PASS native preflight normal/replace/full and frozen AIR order: 2 actual orders, 10 plant-source cells preserved, 2 stones placed, no drops, exact wallet/refund.";
            }
        }catch(Throwable failure){failure.printStackTrace();result="FAIL "+failure;}
        if(result!=null){done=true;System.out.println(result);Files.writeString(dir.resolve("aquatic-result.txt"),result);server.halt(false);}
    }
    private static void begin(MinecraftServer server,boolean frozen)throws Exception{
        var level=server.overworld();site=new BlockPos(frozen?8:2,150,2);var air=Blocks.AIR.defaultBlockState();var water=Blocks.WATER.defaultBlockState();
        PLANTS.clear();PLANTS.put(site,Blocks.KELP_PLANT.defaultBlockState());PLANTS.put(site.above(),Blocks.KELP.defaultBlockState());
        PLANTS.put(site.offset(1,0,0),Blocks.SEAGRASS.defaultBlockState());
        PLANTS.put(site.offset(2,0,0),Blocks.TALL_SEAGRASS.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,DoubleBlockHalf.LOWER));
        PLANTS.put(site.offset(2,1,0),Blocks.TALL_SEAGRASS.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,DoubleBlockHalf.UPPER));
        solid=site.offset(3,0,0);level.setBlock(solid,air,FLAGS);
        for(int i=0;i<3;i++)level.setBlock(site.offset(i,-1,0),Blocks.STONE.defaultBlockState(),FLAGS);
        for(var pos:PLANTS.keySet())level.setBlock(pos,air,FLAGS);
        if(!frozen)for(var entry:PLANTS.entrySet())level.setBlock(entry.getKey(),entry.getValue(),FLAGS);
        var cells=new ArrayList<LitematicReader.Cell>();
        for(var pos:PLANTS.keySet())cells.add(new LitematicReader.Cell(pos.subtract(site),water));
        cells.add(new LitematicReader.Cell(solid.subtract(site),Blocks.STONE.defaultBlockState()));
        var bp=new LitematicReader.Blueprint("Aquatic source fixture",cells);
        var offer=RealtyBuild.bindOriginal(player,RealtyBuild.beginOffer(player,player.position()),bp);must(offer!=null,"real quote offer");
        var active=RealtyPose.transform(bp,site,0,false);var speed=RealtySpeed.SLOW;
        var q=RealtyBuild.preflight(player,offer,site,active,speed,false,false,List.of());
        must(!q.blocked()&&q.quote().blocks()==(frozen?6:1),"real quote "+q);
        if(!frozen){
            for(boolean full:new boolean[]{false,true}){
                var alternate=RealtyBuild.preflight(player,offer,site,active,speed,true,full,List.of());
                must(!alternate.blocked()&&alternate.quote().blocks()==1,"existing plant skip in replace/full");
            }
        }
        balanceBefore=GameWallet.balance(server,player.getUUID());charged=q.quote().total();order=UUID.randomUUID();
        expectedRefund=frozen?5*speed.cents(player):0;
        var result=RealtyBuild.start(player,offer,site,order,active,speed,false,false,List.of(),q.quote(),"Aquatic fixture");
        must(result.accepted(),"real order accepted "+result);
        if(frozen)for(var entry:PLANTS.entrySet())level.setBlock(entry.getKey(),entry.getValue(),FLAGS);
    }
}
