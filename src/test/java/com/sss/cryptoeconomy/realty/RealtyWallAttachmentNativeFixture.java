package com.sss.cryptoeconomy.realty;

import com.mojang.authlib.GameProfile;
import com.sss.cryptoeconomy.ShopResearch;
import com.sss.cryptoexchange.economy.GameWallet;
import com.sss.cryptoexchange.economy.RealtyAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import java.math.BigInteger;
import java.nio.file.*;
import java.util.*;

@EventBusSubscriber(modid="crypto_economy")
public final class RealtyWallAttachmentNativeFixture {
    static boolean done, learned;
    static ServerPlayer p; static UUID request;
    static int mode, start; static long charged, actual;
    static BigInteger balance; static BlockPos base;
    static BlockState before;
    private static void must(boolean v,String s){if(!v)throw new AssertionError(s);}
    private static void learn(Item item)throws Exception{var mark=ShopResearch.class.getDeclaredMethod("mark",ServerPlayer.class,ItemStack.class);mark.setAccessible(true);mark.invoke(null,p,new ItemStack(item));}
    @SuppressWarnings("unchecked")
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void onTick(ServerTickEvent.Post e) throws Exception {
        if(done||!Boolean.getBoolean("crypto.economy.wallAuditFixture"))return;
        Path dir=Path.of(".").toAbsolutePath().normalize();
        if(!dir.getFileName().toString().equals("native-server")||!dir.getParent().getFileName().toString().equals("final-audit-realty-research-1226"))
            throw new IllegalStateException("Isolated audit directory only");
        var server=e.getServer(); var level=server.overworld(); String result=null;
        try{
            if(server.getTickCount()<5)return;
            var air=Blocks.AIR.defaultBlockState();var torch=Blocks.WALL_TORCH.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.NORTH);
            var sign=Blocks.OAK_WALL_SIGN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.NORTH);
            var wood=Blocks.OAK_PLANKS.defaultBlockState();
            int flags=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
            if(p==null){
                level.setChunkForced(0,0,true);level.getChunkAt(new BlockPos(2,160,2));
                p=FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"WallAudit"));p.setPos(.5,160,.5);
                var field=PlayerList.class.getDeclaredField("playersByUUID");field.setAccessible(true);
                ((Map<UUID,ServerPlayer>)field.get(server.getPlayerList())).put(p.getUUID(),p);
                must(GameWallet.change(server,p.getUUID(),UUID.randomUUID(),BigInteger.ZERO,BigInteger.valueOf(5000000L)),"isolated wallet");
                var gate=RealtyAccess.status(p);if(!gate.unlocked())must(RealtyAccess.confirm(p,gate.priceCents()).status().unlocked(),"real access");
                learn(Items.TORCH);learn(Items.OAK_SIGN);
            }
            if(request==null){
                base=new BlockPos(3,160+mode*5,3);
                before=mode==0?air:Blocks.DIRT.defaultBlockState();
                level.setBlock(base,before,flags);level.setBlock(base.south(),Blocks.OAK_SLAB.defaultBlockState(),flags);
                level.setBlock(base.east(2),air,flags);level.setBlock(base.east(2).south(),air,flags);
                level.setBlock(base.east(4),air,flags);level.setBlock(base.east(4).south(),air,flags);
                must(!torch.canSurvive(level,base)&&!sign.canSurvive(level,base.east(2)),"missing native wall faces");
                var cells=List.of(new LitematicReader.Cell(BlockPos.ZERO,torch),new LitematicReader.Cell(new BlockPos(2,0,0),sign),
                        new LitematicReader.Cell(new BlockPos(4,0,0),torch),new LitematicReader.Cell(new BlockPos(4,0,1),wood));
                var bp=new LitematicReader.Blueprint("Missing wall",cells);var offer=RealtyBuild.bindOriginal(p,RealtyBuild.beginOffer(p,p.position()),bp);
                var active=RealtyPose.transform(bp,base,0,false); var speed=RealtySpeed.INSTANT;
                var payable=active.stream().filter(x->x.pos().getX()>=base.getX()+4).toList();
                var ref=RealtyBuild.preflight(p,offer,base,payable,speed,mode>0,mode==2,List.of());must(!ref.blocked(),"payable reference");
                var q=RealtyBuild.preflight(p,offer,base,active,speed,mode>0,mode==2,List.of());
                must(!q.blocked()&&q.quote().blocks()==4,"full quote "+q);balance=GameWallet.balance(server,p.getUUID());charged=q.quote().total();actual=ref.quote().total();
                request=UUID.randomUUID();must(RealtyBuild.start(p,offer,base,request,active,speed,mode>0,mode==2,List.of(),q.quote(),"wall").accepted(),"actual order");start=server.getTickCount();return;
            }
            if(!learned&&server.getTickCount()>start+25){must(level.getBlockState(base.east(4)).isAir(),"wait for researched backing");learn(Items.OAK_PLANKS);learned=true;}
            var row=RealtyBuild.orders(p).stream().filter(o->o.id().equals(request)).findFirst().orElseThrow();
            if(!row.status().equals("completed_partial")&&server.getTickCount()<start+260)return;
            must(row.status().equals("completed_partial")&&row.placed()==2&&row.blocks()==4&&row.spent()==actual&&row.refund()==charged-actual,"exact charges "+row);
            must(balance.subtract(BigInteger.valueOf(actual)).equals(GameWallet.balance(server,p.getUUID())),"actual wallet");
            must(level.getBlockState(base)==before&&level.getBlockState(base.east(2)).isAir(),"dangling targets untouched");
            must(level.getBlockState(base.east(4))==torch&&level.getBlockState(base.east(4).south())==wood&&torch.canSurvive(level,base.east(4)),"future support completed first");
            must(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new net.minecraft.world.phys.AABB(base).inflate(8)).stream()
                    .noneMatch(x->x.getItem().is(Items.TORCH)||x.getItem().is(Items.OAK_SIGN)),"no manufactured drops");
            System.out.println("wall mode "+mode+" exact actual="+actual+" refund="+row.refund());request=null;
            if(++mode==3)result="PASS native Normal/Replace/Full: missing wall torch + sign skipped, free, original block intact; future wall built first, one supported torch, no item drops, exact wallet/fees/refunds.";
        }catch(Throwable fail){fail.printStackTrace();result="FAIL "+fail;}
        if(result!=null){done=true;System.out.println(result);Files.writeString(dir.resolve("audit-result.txt"),result);server.halt(false);}
    }
}
