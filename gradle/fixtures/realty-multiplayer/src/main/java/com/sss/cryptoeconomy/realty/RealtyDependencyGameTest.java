package com.sss.cryptoeconomy.realty;

import java.lang.reflect.Field;
import java.math.BigInteger;
import java.util.*;
import com.mojang.authlib.GameProfile;
import com.sss.cryptoeconomy.ShopResearch;
import com.sss.cryptoexchange.economy.GameWallet;
import com.sss.cryptoexchange.economy.RealtyAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/** Native test of both a frozen legacy sequence and a newly accepted chain. */
@GameTestHolder("crypto_economy")
@PrefixGameTestTemplate(false)
public final class RealtyDependencyGameTest {
    private static Field f(Class<?> c,String name)throws Exception{var v=c.getDeclaredField(name);v.setAccessible(true);return v;}
    private static void must(boolean v,String s){if(!v)throw new AssertionError(s);}
    private static BlockState sign(Direction d){return Blocks.OAK_WALL_SIGN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,d);}
    @GameTest(template="empty",batch="realty_native_dependency_signs",timeoutTicks=800)
    public static void signChain(GameTestHelper h)throws Exception{
        var state=new Fixture(h);
        h.onEachTick(()->{
            try{state.tick();}
            catch(Exception e){throw new RuntimeException(e);}
        });
    }
    private static final class Fixture{
        final GameTestHelper h;
        final MinecraftServer server;
        final ServerPlayer player;
        UUID order;long charged;BigInteger balanceBefore;boolean sawJournal,finished;int phase;
        BlockPos site;
        final Map<BlockPos,BlockState> expected=new LinkedHashMap<>();
        final Set<UUID> initialDrops=new HashSet<>();
        static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
        @SuppressWarnings("unchecked") Fixture(GameTestHelper helper)throws Exception{
            h=helper;var level=h.getLevel();server=level.getServer();var home=h.absolutePos(new BlockPos(0,3,0));
            player=FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"SignFixture"));
            player.setPos(home.getX()+.5,home.getY(),home.getZ()+.5);
            ((Map<UUID,ServerPlayer>)f(PlayerList.class,"playersByUUID").get(server.getPlayerList())).put(player.getUUID(),player);
            must(GameWallet.change(server,player.getUUID(),UUID.randomUUID(),BigInteger.ZERO,BigInteger.valueOf(5000000L)),"isolated wallet");
            var gate=RealtyAccess.status(player);if(!gate.unlocked())must(RealtyAccess.confirm(player,gate.priceCents()).status().unlocked(),"native access");
            var mark=ShopResearch.class.getDeclaredMethod("mark",ServerPlayer.class,ItemStack.class);mark.setAccessible(true);
            for(var item:List.of(Items.STONE,Items.OAK_SIGN))mark.invoke(null,player,new ItemStack(item));
            begin(true);
        }
        void tick()throws Exception{
            if(finished)return;
            var level=h.getLevel();var stores=(Map<?,?>)f(RealtyBuild.class,"STORES").get(null);var s=stores.get(server);
            if(s!=null){var job=f(s.getClass(),"job").get(s);
                if(job!=null){
                    var dep=(RealtyDependencyOrder)f(job.getClass(),"dependencies").get(job);
                    if(!dep.unchanged()){must(phase==0,"new plan already dependency ordered");sawJournal=true;}
                }
            }
            var history=RealtyBuild.orders(player).stream().filter(o->o.id().equals(order)).findFirst();
            if(history.isEmpty()||!history.get().status().equals("completed"))return;
            var last=history.get();
            must(last.blocks()==4&&last.placed()==4&&last.refund()==0&&last.charged()==charged&&last.spent()==charged,"all native placements billed once");
            for(var entry:expected.entrySet()){
                var found=level.getBlockState(entry.getKey());
                must(RealtyBuild.placementMatches(entry.getValue(),found),"native exact placement "+entry.getKey()+": "+found);
                if(found.getBlock() instanceof WallSignBlock)must(found.canSurvive(level,entry.getKey()),"native sign survives on a sign");
            }
            must(GameWallet.balance(server,player.getUUID()).equals(balanceBefore.subtract(BigInteger.valueOf(charged))),"wallet exact: no refund/duplicate debit");
            must(level.getEntitiesOfClass(ItemEntity.class,new AABB(site).inflate(6)).stream()
                    .noneMatch(e->!initialDrops.contains(e.getUUID())&&(e.getItem().is(Items.OAK_SIGN)||e.getItem().is(Items.STONE))),
                    "no new drops of the constructed blocks");
            if(phase==0){must(sawJournal,"legacy order migrated by live runtime");phase=1;begin(false);return;}
            finished=true;h.succeed();
        }
        void begin(boolean legacy)throws Exception{
            var level=h.getLevel();site=h.absolutePos(new BlockPos(legacy?2:8,3,2));var air=Blocks.AIR.defaultBlockState();
            var a=site.offset(0,0,1);var b=site.offset(1,0,1);var c=site.offset(1,0,0);var support=site.offset(2,0,0);
            expected.clear();expected.put(support,Blocks.STONE.defaultBlockState());expected.put(a,sign(Direction.WEST));
            expected.put(b,sign(Direction.SOUTH));expected.put(c,sign(Direction.WEST));
            for(var pos:expected.keySet())level.setBlock(pos,air,FLAGS);
            // GameTest batches share a level. Ignore unrelated drops (mobs, test buttons, etc.)
            // and any already present target-material entities captured before this order.
            initialDrops.clear();for(var item:level.getEntitiesOfClass(ItemEntity.class,new AABB(site).inflate(6)))initialDrops.add(item.getUUID());
            var cells=new ArrayList<LitematicReader.Cell>();
            for(var entry:expected.entrySet())cells.add(new LitematicReader.Cell(entry.getKey().subtract(site),entry.getValue()));
            var bp=new LitematicReader.Blueprint("Sign chain",cells);
            var offer=RealtyBuild.bindOriginal(player,RealtyBuild.beginOffer(player,player.position()),bp);must(offer!=null,"real quote offer");
            var active=RealtyPose.transform(bp,site,0,false);var speed=RealtySpeed.SLOW;
            var q=RealtyBuild.preflight(player,offer,site,active,speed,false,false,List.of());
            must(!q.blocked()&&q.quote().blocks()==4,"real chain quote "+q);
            balanceBefore=GameWallet.balance(server,player.getUUID());charged=q.quote().total();order=UUID.randomUUID();
            RealtyBuild.Result result;
            if(legacy){
                var prices=RealtyQuote.calculateDetailed(player,active,speed.cents(player));var frozen=new ArrayList<RealtyBuild.Step>();
                for(var p:List.of(support,a,b,c)){
                    must(prices.cellCents().containsKey(p),"exact cost");
                    frozen.add(new RealtyBuild.Step(p,air,expected.get(p),prices.cellCents().get(p),0));
                }
                result=RealtyBuild.commitPlan(player,offer,order,speed,false,"Legacy fixture",q.quote(),frozen,Map.of());
            }else result=RealtyBuild.start(player,offer,site,order,active,speed,false,false,List.of(),q.quote(),"New fixture");
            must(result.accepted(),"real order accepted "+result);
        }
    }
}
