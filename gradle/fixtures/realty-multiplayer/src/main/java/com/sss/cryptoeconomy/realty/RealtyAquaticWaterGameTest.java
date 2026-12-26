package com.sss.cryptoeconomy.realty;

import java.lang.reflect.Field;
import java.math.BigInteger;
import java.util.*;
import com.mojang.authlib.GameProfile;
import com.sss.cryptoeconomy.ShopResearch;
import com.sss.cryptoexchange.economy.GameWallet;
import com.sss.cryptoexchange.economy.RealtyAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/** Native world: all-mode eager/packed quotes, then a real order where vegetation occupies a frozen water cell. */
@GameTestHolder("crypto_economy")
@PrefixGameTestTemplate(false)
public final class RealtyAquaticWaterGameTest {
    private static void must(boolean v,String s){if(!v)throw new AssertionError(s);}
    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
    @GameTest(template="empty",batch="realty_native_aquatic_satisfaction",timeoutTicks=300)
    public static void aquaticWater(GameTestHelper h)throws Exception{
        var state=new Fixture(h);
        h.onEachTick(()->{
            try{state.tick();}
            catch(Exception e){throw new RuntimeException(e);}
        });
    }
    private static final class Fixture{
        final GameTestHelper h;final MinecraftServer server;final ServerPlayer player;final Map<UUID,ServerPlayer> players;
        final BlockState water=Blocks.WATER.defaultBlockState(),air=Blocks.AIR.defaultBlockState(),stone=Blocks.STONE.defaultBlockState();
        final Map<BlockPos,BlockState> plants=new LinkedHashMap<>();
        final RealtySpeed speed=RealtySpeed.NORMAL;
        java.util.concurrent.CompletableFuture<RealtyBuild.Result> pendingStart;
        UUID order;long charged,expectedRefund;BigInteger balanceBefore;int phase;boolean done;
        BlockPos dry,late;
        @SuppressWarnings("unchecked") Fixture(GameTestHelper helper)throws Exception{
            h=helper;var level=h.getLevel();server=level.getServer();var home=h.absolutePos(new BlockPos(0,4,0));
            player=FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"AquaticFixture"));
            player.setPos(home.getX()+.5,home.getY(),home.getZ()+.5);
            var f=PlayerList.class.getDeclaredField("playersByUUID");f.setAccessible(true);
            players=(Map<UUID,ServerPlayer>)f.get(server.getPlayerList());players.put(player.getUUID(),player);
            must(GameWallet.change(server,player.getUUID(),UUID.randomUUID(),BigInteger.ZERO,BigInteger.valueOf(5000000L)),"isolated wallet");
            var gate=RealtyAccess.status(player);if(!gate.unlocked())must(RealtyAccess.confirm(player,gate.priceCents()).status().unlocked(),"native access");
            var mark=ShopResearch.class.getDeclaredMethod("mark",ServerPlayer.class,ItemStack.class);mark.setAccessible(true);
            mark.invoke(null,player,new ItemStack(Items.STONE));
            beginExisting();
        }
        void plant(BlockPos p,BlockState state){
            var level=h.getLevel();
            level.setBlock(p,water,FLAGS);level.setBlock(p,state,FLAGS);
            plants.put(p,state);
            must(RealtyBuild.waterSatisfiedByPlant(water,level.getBlockState(p),false),"native plant contains source "+state);
        }
        void base(BlockPos p){
            // The empty GameTest structure has no terrain: native sand must not fall on the
            // next tick, otherwise the kelp would naturally uproot independently of Realty.
            h.getLevel().setBlock(p.below(2),stone,FLAGS);
            h.getLevel().setBlock(p.below(),Blocks.SAND.defaultBlockState(),FLAGS);
        }
        RealtyBuild.Preflight quoteBoth(RealtyBuild.Offer offer,BlockPos origin,List<LitematicReader.Cell> targets,boolean replace,boolean full){
            var eager=RealtyBuild.preflight(player,offer,origin,targets,speed,replace,full,List.of());
            var future=RealtyLargePreflight.quote(player,offer,origin,targets,speed,replace,full,List.of(),()->true);
            for(int i=0;i<200&&!future.isDone();i++)RealtyLargePreflight.tick(server);
            must(future.isDone(),"packed survey completes");var packed=future.join();
            must(eager.blocked()==packed.blocked()&&(!eager.blocked()?eager.quote().equals(packed.quote()):Objects.equals(eager.blocker().reason(),packed.blocker().reason())),"eager/packed parity");
            return eager;
        }
        void beginExisting(){
            var level=h.getLevel();var origin=h.absolutePos(new BlockPos(2,4,2));
            var kelp=origin;var body=origin.east(3);var sea=origin.south(3);var tall=origin.offset(3,0,3);
            for(var p:List.of(kelp,body,sea,tall))base(p);
            plant(kelp,Blocks.KELP.defaultBlockState());plant(body,Blocks.KELP_PLANT.defaultBlockState());plant(body.above(),Blocks.KELP.defaultBlockState());
            plant(sea,Blocks.SEAGRASS.defaultBlockState());
            plant(tall,Blocks.TALL_SEAGRASS.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,DoubleBlockHalf.LOWER));
            plant(tall.above(),Blocks.TALL_SEAGRASS.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,DoubleBlockHalf.UPPER));
            dry=origin.offset(0,4,0);level.setBlock(dry,air,FLAGS);
            var raw=new ArrayList<LitematicReader.Cell>();for(var p:plants.keySet())raw.add(new LitematicReader.Cell(p.subtract(origin),water));
            raw.add(new LitematicReader.Cell(dry.subtract(origin),stone));
            var bp=new LitematicReader.Blueprint("Already aquatic",raw);
            var offer=RealtyBuild.bindOriginal(player,RealtyBuild.beginOffer(player,player.position()),bp);
            must(offer!=null,"real offer");
            var targets=RealtyPose.transform(bp,origin,0,false);
            var one=quoteBoth(offer,origin,List.of(new LitematicReader.Cell(dry,stone)),false,false);
            for(int mode=0;mode<3;mode++){
                var q=quoteBoth(offer,origin,targets,mode==1,mode==2);
                must(!q.blocked()&&q.quote().blocks()==1&&q.quote().baseTotal()==one.quote().baseTotal()
                        &&q.quote().replacement()==0,"all-mode no-op water in plants "+mode+": "+q);
            }
            var q=quoteBoth(offer,origin,targets,false,false);
            balanceBefore=GameWallet.balance(server,player.getUUID());charged=q.quote().total();expectedRefund=0;order=UUID.randomUUID();
            pendingStart=RealtyLargePreflight.start(player,offer,origin,order,targets,speed,false,false,List.of(),q.quote(),"Already aquatic",()->true);
        }
        void beginLate(){
            var level=h.getLevel();var origin=h.absolutePos(new BlockPos(9,4,2));late=origin;dry=origin.offset(0,4,0);
            base(late);level.setBlock(late,air,FLAGS);level.setBlock(dry,air,FLAGS);
            var bp=new LitematicReader.Blueprint("Late aquatic",List.of(new LitematicReader.Cell(BlockPos.ZERO,water),new LitematicReader.Cell(new BlockPos(0,4,0),stone)));
            var offer=RealtyBuild.bindOriginal(player,RealtyBuild.beginOffer(player,player.position()),bp);
            must(offer!=null,"real second offer");
            var targets=RealtyPose.transform(bp,origin,0,false);
            var q=quoteBoth(offer,origin,targets,false,false);must(!q.blocked()&&q.quote().blocks()==2,"frozen source from AIR");
            var single=quoteBoth(offer,origin,List.of(new LitematicReader.Cell(dry,stone)),false,false);
            balanceBefore=GameWallet.balance(server,player.getUUID());charged=q.quote().total();expectedRefund=q.quote().baseTotal()-single.quote().baseTotal();order=UUID.randomUUID();
            must(expectedRefund==speed.cents(player),"exact source labor only");
            must(RealtyBuild.start(player,offer,origin,order,targets,speed,false,false,List.of(),q.quote(),"Late aquatic").accepted(),"real frozen water plan accepted");
            // Native aquatic cell appears after quote/acceptance, but before the placement tick.
            plant(late,Blocks.KELP.defaultBlockState());
        }
        void tick(){
            if(done)return;
            if(pendingStart!=null){
                if(!pendingStart.isDone())return;
                var accepted=pendingStart.join();must(accepted.accepted(),"real packed new plan accepted "+accepted);pendingStart=null;
            }
            var hst=RealtyBuild.orders(player).stream().filter(o->o.id().equals(order)).findFirst();
            if(hst.isEmpty()||!hst.get().status().equals(phase==0?"completed":"completed_partial"))return;
            var result=hst.get();
            must(result.placed()==1&&result.blocks()==(phase==0?1:2)&&result.refund()==expectedRefund
                    &&result.charged()==charged&&result.spent()==charged-expectedRefund,"real no-op accounting "+result);
            must(GameWallet.balance(server,player.getUUID()).equals(balanceBefore.subtract(BigInteger.valueOf(result.spent()))),"wallet debited only the paid block");
            must(h.getLevel().getBlockState(dry).is(Blocks.STONE),"paid solid placed");
            for(var pos:plants.keySet())must(RealtyBuild.waterSatisfiedByPlant(water,h.getLevel().getBlockState(pos),false),"vegetation not destroyed "+pos);
            if(phase==0){phase=1;beginLate();return;}
            done=true;players.remove(player.getUUID());h.succeed();
        }
    }
}
