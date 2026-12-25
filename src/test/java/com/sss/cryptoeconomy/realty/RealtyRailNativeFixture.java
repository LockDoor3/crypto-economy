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
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/** Test-only subscriber injected into a private disposable JAR. Drives the real construction order. */
@EventBusSubscriber(modid="crypto_economy")
public final class RealtyRailNativeFixture {
    private static ServerPlayer player;private static UUID order;
    private static long unpaid,charged;private static BigInteger balanceBefore;
    private static boolean done;
    private static final BlockPos SITE=new BlockPos(2,150,2);
    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
    private static final Map<BlockPos,BlockState> EXPECTED=new LinkedHashMap<>();
    private static final Set<BlockPos> SKIPPED=new HashSet<>();
    private static final BlockPos POWER=new BlockPos(6,151,3);
    private static final BlockPos NORMAL=new BlockPos(2,151,3);
    private static void must(boolean v,String s){if(!v)throw new AssertionError(s);}
    private static BlockState rail(Block b,RailShape shape){return b.defaultBlockState().setValue(((BaseRailBlock)b).getShapeProperty(),shape);}

    @SubscribeEvent(priority=EventPriority.LOWEST) public static void onTick(ServerTickEvent.Post e) throws Exception {
        if(done||!Boolean.getBoolean("crypto.economy.railFixture"))return;
        Path dir=Path.of(".").toAbsolutePath().normalize();
        if(!dir.getParent().getFileName().toString().equals("rail-fixture-120")||!dir.getFileName().toString().startsWith("server-"))throw new IllegalStateException("Fixture directory only");
        var server=e.getServer();var level=server.overworld();String result=null;
        try{
            if(server.getTickCount()<5)return;
            if(player==null)prepare(server);
            else {
                var history=RealtyBuild.orders(player).stream().filter(o->o.id().equals(order)).findFirst();
                if(history.isEmpty()||!history.get().status().equals("completed_partial")){
                    if(server.getTickCount()<450)return;
                    throw new AssertionError("Order did not finish: "+history);
                }
                var last=history.get();
                must(last.blocks()==EXPECTED.size()+SKIPPED.size()&&last.placed()==EXPECTED.size(),"true material count: "+last);
                for(var entry:EXPECTED.entrySet()){
                    var found=level.getBlockState(entry.getKey());
                    must(RealtyBuild.placementMatches(entry.getValue(),found),"exact shape/config of "+entry.getKey()+": "+found+" expected "+entry.getValue());
                    if(RealtyRailPlacement.vanilla(found))must(RealtyAttachmentSupport.missing(found,level,entry.getKey())==null,"native rail support");
                }
                for(var pos:SKIPPED)must(level.getBlockState(pos).isAir(),"invalid rail stayed absent");
                must(level.getBlockState(POWER).getValue(BlockStateProperties.POWERED),"powered rail immediately reacts to an existing redstone block");
                must(last.refund()==unpaid&&last.charged()==charged&&last.spent()==charged-unpaid,"exact commitment and refund: "+last);
                must(GameWallet.balance(server,player.getUUID()).equals(balanceBefore.subtract(BigInteger.valueOf(last.spent()))),"wallet includes only real rails and supports");
                must(level.getEntitiesOfClass(ItemEntity.class,new AABB(SITE).inflate(20)).isEmpty(),"no free drops during construction");
                // Physics was not disabled globally: the built powered rail depowers when support power changes,
                // and an ordinary built rail drops normally if a player removes its actual supporting block.
                level.setBlockAndUpdate(POWER.below(),Blocks.STONE.defaultBlockState());
                var unpowered=level.getBlockState(POWER);must(unpowered.is(Blocks.POWERED_RAIL)&&!unpowered.getValue(BlockStateProperties.POWERED)
                        &&RealtyBuild.placementMatches(EXPECTED.get(POWER),unpowered),"subsequent signal update preserves rail geometry");
                level.setBlockAndUpdate(NORMAL.below(),Blocks.AIR.defaultBlockState());
                must(level.getBlockState(NORMAL).isAir(),"ordinary native support physics still active");
                must(level.getEntitiesOfClass(ItemEntity.class,new AABB(NORMAL).inflate(3)).stream().anyMatch(x->x.getItem().is(Items.RAIL)),"only intentionally removed rail drops normally");
                result="PASS real rail construction: "+last.blocks()+" requested, "+last.placed()+" built, "+SKIPPED.size()+" physically unsupported skipped; charge "+last.charged()+", spent "+last.spent()+", refunded "+last.refund()+" cents; all vanilla shapes/configs, actual old auto-orient bug, no construction drops, later signal/support dynamics.";
            }
        }catch(Throwable failure){failure.printStackTrace();result="FAIL "+failure;}
        if(result!=null){done=true;System.out.println(result);Files.writeString(dir.resolve("rail-result.txt"),result);server.halt(false);}
    }

    private static void expect(BlockPos pos,BlockState state){EXPECTED.put(pos,state);}
    @SuppressWarnings("unchecked") private static void prepare(MinecraftServer server)throws Exception{
        var level=server.overworld();level.setChunkForced(0,0,true);level.getChunkAt(SITE);
        var air=Blocks.AIR.defaultBlockState();var stone=Blocks.STONE.defaultBlockState();var eastWest=rail(Blocks.POWERED_RAIL,RailShape.EAST_WEST);var ns=rail(Blocks.RAIL,RailShape.NORTH_SOUTH);
        var sample=new BlockPos(13,150,13);level.setBlock(sample.below(),stone,FLAGS);level.setBlock(sample.north().below(),stone,FLAGS);level.setBlock(sample.north(),ns,FLAGS|Block.UPDATE_SKIP_ON_PLACE);
        must(level.setBlock(sample,eastWest,FLAGS),"native placement accepted");
        var auto=level.getBlockState(sample);must(auto.is(Blocks.POWERED_RAIL)&&!RealtyBuild.placementMatches(eastWest,auto),"reproduced native rail reorientation: "+auto);
        must(RealtyRailPlacement.rollbackMismatch(level,sample,eastWest,air,auto)&&level.getBlockState(sample).isAir(),"rollback of wrong railway without drops");
        must(!RealtyRailPlacement.rollbackMismatch(level,sample,eastWest,air,stone),"cannot erase unrelated target");
        must(level.setBlock(sample,eastWest,RealtyRailPlacement.flags(eastWest,FLAGS))&&RealtyBuild.placementMatches(level.getBlockState(sample),eastWest),"native skip preserves exact geometry under same adjacency");
        level.setBlock(sample,air,FLAGS);level.setBlock(sample.north(),air,FLAGS);
        player=FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"RailFixture"));player.setPos(.5,150,.5);
        var f=PlayerList.class.getDeclaredField("playersByUUID");f.setAccessible(true);
        ((Map<UUID,ServerPlayer>)f.get(server.getPlayerList())).put(player.getUUID(),player);
        must(GameWallet.change(server,player.getUUID(),UUID.randomUUID(),BigInteger.ZERO,BigInteger.valueOf(5000000L)),"isolated wallet");
        var gate=RealtyAccess.status(player);if(!gate.unlocked())must(RealtyAccess.confirm(player,gate.priceCents()).status().unlocked(),"native access");
        var mark=ShopResearch.class.getDeclaredMethod("mark",ServerPlayer.class,ItemStack.class);mark.setAccessible(true);
        for(var item:List.of(Items.STONE,Items.REDSTONE_BLOCK,Items.RAIL,Items.POWERED_RAIL,Items.ACTIVATOR_RAIL,Items.DETECTOR_RAIL))mark.invoke(null,player,new ItemStack(item));
        balanceBefore=GameWallet.balance(server,player.getUUID());
        expect(NORMAL.below(),stone);expect(NORMAL,rail(Blocks.RAIL,RailShape.SOUTH_EAST));
        expect(POWER.below(),Blocks.REDSTONE_BLOCK.defaultBlockState());expect(POWER,eastWest);
        var ascending=new BlockPos(10,151,3);expect(ascending.below(),stone);expect(ascending.east(),stone);expect(ascending,rail(Blocks.ACTIVATOR_RAIL,RailShape.ASCENDING_EAST));
        var wet=new BlockPos(3,151,8);expect(wet.below(),stone);expect(wet,rail(Blocks.DETECTOR_RAIL,RailShape.EAST_WEST).setValue(BlockStateProperties.WATERLOGGED,true));
        var dangling=new BlockPos(8,151,8);var noSide=new BlockPos(12,151,8);expect(noSide.below(),stone);SKIPPED.add(dangling);SKIPPED.add(noSide);
        var cells=new ArrayList<LitematicReader.Cell>();for(var entry:EXPECTED.entrySet())cells.add(new LitematicReader.Cell(entry.getKey().subtract(SITE),entry.getValue()));
        for(var pos:SKIPPED)cells.add(new LitematicReader.Cell(pos.subtract(SITE),pos==noSide?rail(Blocks.ACTIVATOR_RAIL,RailShape.ASCENDING_EAST):eastWest));
        for(var pos:EXPECTED.keySet())level.setBlock(pos,air,FLAGS);
        for(var pos:SKIPPED)level.setBlock(pos,air,FLAGS);
        level.setBlock(dangling.below(),air,FLAGS);level.setBlock(noSide.east(),air,FLAGS);
        var src=new LitematicReader.Blueprint("Rail fixture",cells);
        var bp=RealtyGridTransfer.decode(RealtyGridTransfer.encode(src,RealtyLimits.snapshot()),"Rail fixture",RealtyLimits.snapshot());
        var offer=RealtyBuild.bindOriginal(player,RealtyBuild.beginOffer(player,player.position()),bp);must(offer!=null,"real offer");
        var active=RealtyPose.transform(bp,SITE,0,false);var speed=RealtySpeed.NORMAL;
        var one=RealtyBuild.preflight(player,offer,SITE,active.stream().filter(c->SKIPPED.contains(c.pos())).toList(),speed,false,false,List.of());
        must(!one.blocked(),"unsupported rail quote valid until site placement: "+one);unpaid=one.quote().baseTotal();
        var all=RealtyBuild.preflight(player,offer,SITE,active,speed,false,false,List.of());must(!all.blocked()&&all.quote().blocks()==cells.size(),"full construction quote "+all);
        charged=all.quote().total();order=UUID.randomUUID();
        var start=RealtyBuild.start(player,offer,SITE,order,active,speed,false,false,List.of(),all.quote(),"Rail fixture");must(start.accepted(),"real Start: "+start);
        System.out.println("Native rail fixture order accepted, old onPlace changed east-west to "+auto);
    }
}
