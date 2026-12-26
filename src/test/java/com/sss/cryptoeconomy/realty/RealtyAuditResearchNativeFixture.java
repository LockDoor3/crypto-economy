package com.sss.cryptoeconomy.realty;
import com.mojang.authlib.GameProfile;
import com.sss.cryptoeconomy.ShopResearch;
import com.sss.cryptoexchange.economy.GameWallet;
import com.sss.cryptoexchange.economy.RealtyAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import java.math.BigInteger;
import java.nio.file.*;
import java.util.*;

@EventBusSubscriber(modid="crypto_economy")
public final class RealtyAuditResearchNativeFixture {
    static boolean done, learned;
    static ServerPlayer p;
    static UUID request, caveOrder; static BigInteger caveBalance; static long caveCharge;
    static final BlockPos SITE=new BlockPos(4,160,4);
    static BigInteger balance;
    static long charged, perCell;
    static int start;
    private static void must(boolean v,String s){if(!v)throw new AssertionError(s);}
    @SuppressWarnings("unchecked")
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void onTick(ServerTickEvent.Post e) throws Exception {
        if(done||!Boolean.getBoolean("crypto.economy.auditResearchFixture"))return;
        Path dir=Path.of(".").toAbsolutePath().normalize();
        if(!dir.getFileName().toString().equals("native-server")||!dir.getParent().getFileName().toString().equals("final-audit-realty-research-1226"))
            throw new IllegalStateException("Isolated audit directory only");
        var server=e.getServer(); var level=server.overworld(); String result=null;
        try{
            if(server.getTickCount()<5)return;
            var stone=Blocks.STONE.defaultBlockState();var air=Blocks.AIR.defaultBlockState();int flags=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
            if(p==null){
                level.setChunkForced(0,0,true);level.getChunkAt(SITE);
                p=FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"ResearchAudit"));p.setPos(.5,160,.5);
                var field=PlayerList.class.getDeclaredField("playersByUUID");field.setAccessible(true);
                ((Map<UUID,ServerPlayer>)field.get(server.getPlayerList())).put(p.getUUID(),p);
                must(GameWallet.change(server,p.getUUID(),UUID.randomUUID(),BigInteger.ZERO,BigInteger.valueOf(5000000L)),"isolated wallet");
                var gate=RealtyAccess.status(p);if(!gate.unlocked())must(RealtyAccess.confirm(p,gate.priceCents()).status().unlocked(),"real access");
                var bp=new LitematicReader.Blueprint("Audit",List.of(new LitematicReader.Cell(BlockPos.ZERO,stone),new LitematicReader.Cell(new BlockPos(1,0,0),stone)));
                var offer=RealtyBuild.bindOriginal(p,RealtyBuild.beginOffer(p,p.position()),bp);var cells=RealtyPose.transform(bp,SITE,0,false);var speed=RealtySpeed.INSTANT;
                level.setBlock(SITE,Blocks.BUDDING_AMETHYST.defaultBlockState(),flags);level.setBlock(SITE.east(),air,flags);
                balance=GameWallet.balance(server,p.getUUID());
                for(boolean[] modes:List.of(new boolean[]{false,false},new boolean[]{true,false},new boolean[]{true,true})){
                    var eager=RealtyBuild.preflight(p,offer,SITE,cells,speed,modes[0],modes[1],List.of());
                    var future=RealtyLargePreflight.quote(p,offer,SITE,cells,speed,modes[0],modes[1],List.of(),()->true);
                    for(int i=0;i<100&&!future.isDone();i++)RealtyLargePreflight.tick(server);
                    var packed=future.join();
                    for(var q:List.of(eager,packed))must(q.blocked()&&q.blocker()!=null&&(!modes[0]||"protected_block".equals(q.blocker().reason())),"bad exclusion "+Arrays.toString(modes)+" "+q);
                    var startResult=RealtyBuild.start(p,offer,SITE,UUID.randomUUID(),cells,speed,modes[0],modes[1],List.of(),eager.quote(),"protected");
                    must(!startResult.accepted()&&level.getBlockState(SITE).is(Blocks.BUDDING_AMETHYST)&&balance.equals(GameWallet.balance(server,p.getUUID())),"invalid order mutated world/wallet");
                }
                level.setBlock(SITE,air,flags);
                var quote=RealtyBuild.preflight(p,offer,SITE,cells,speed,true,true,List.of());
                must(!quote.blocked()&&quote.blocker()!=null&&"materials_unstudied".equals(quote.blocker().reason()),"expected unstudied order "+quote);
                charged=quote.quote().total();perCell=quote.quote().baseTotal()/2L;request=UUID.randomUUID();
                must(RealtyBuild.start(p,offer,SITE,request,cells,speed,true,true,List.of(),quote.quote(),"ordinary").accepted(),"actual full order");
                level.setBlock(SITE,stone,flags);start=server.getTickCount();
            }else if(!learned){
                if(server.getTickCount()<start+30)return;
                var row=RealtyBuild.orders(p).stream().filter(o->o.id().equals(request)).findFirst().orElseThrow();
                must(row.placed()==0&&row.spent()==0&&level.getBlockState(SITE.east()).isAir()&&row.status().equals("waiting_materials"),"bad unreleased progress "+row);
                var mark=ShopResearch.class.getDeclaredMethod("mark",ServerPlayer.class,ItemStack.class);mark.setAccessible(true);mark.invoke(null,p,new ItemStack(Items.STONE));learned=true;
             }else if(caveOrder!=null){
                var pos=SITE.offset(3,0,5);
                var caveRow=RealtyBuild.orders(p).stream().filter(o->o.id().equals(caveOrder)).findFirst().orElseThrow();
                if(!caveRow.status().equals("completed")&&server.getTickCount()<start+260)return;
                must(caveRow.status().equals("completed")&&caveRow.placed()==1&&caveRow.spent()==caveCharge&&caveRow.refund()==0
                    &&level.getBlockState(pos).is(Blocks.STONE)&&caveBalance.subtract(BigInteger.valueOf(caveCharge)).equals(GameWallet.balance(server,p.getUUID())),"flow in native CAVE_AIR did not finish normally "+caveRow);
                result="PASS native 26.3: eager/packed Normal/Replace/Full protect technical terrain; locked research waits, one paid stone and one skipped with exact refund; a new paid order displaces moving water in frozen cave air with exact original quote.";
            }else{
                var row=RealtyBuild.orders(p).stream().filter(o->o.id().equals(request)).findFirst().orElseThrow();
                if(!row.status().equals("completed_partial")&&server.getTickCount()<start+200)return;
                must(row.status().equals("completed_partial")&&level.getBlockState(SITE).is(Blocks.STONE)&&level.getBlockState(SITE.east()).is(Blocks.STONE),"world/terminal "+row);
                must(row.placed()==1&&row.blocks()==2&&row.charged()==charged&&row.refund()==perCell&&row.spent()==charged-perCell&&balance.subtract(BigInteger.valueOf(row.spent())).equals(GameWallet.balance(server,p.getUUID())),"exact wallet/skip "+row);
                var pos=SITE.offset(3,0,5);level.setBlock(pos,stone,flags);level.setBlock(pos,Blocks.CAVE_AIR.defaultBlockState(),flags);
                must(level.getBlockState(pos).is(Blocks.CAVE_AIR),"vanilla cave air in loaded chunk");
                var bp=new LitematicReader.Blueprint("Cave",List.of(new LitematicReader.Cell(BlockPos.ZERO,stone)));
                var offer=RealtyBuild.bindOriginal(p,RealtyBuild.beginOffer(p,p.position()),bp);
                var transformed=RealtyPose.transform(bp,pos,0,false);var speed=RealtySpeed.INSTANT;
                var q=RealtyBuild.preflight(p,offer,pos,transformed,speed,false,false,List.of());
                must(!q.blocked(),"cave quote "+q);caveBalance=GameWallet.balance(server,p.getUUID());caveCharge=q.quote().total();caveOrder=UUID.randomUUID();
                must(RealtyBuild.start(p,offer,pos,caveOrder,transformed,speed,false,false,List.of(),q.quote(),"cave").accepted(),"cave admission");
                level.setBlock(pos,Blocks.WATER.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL,3),flags);
            }
        }catch(Throwable fail){fail.printStackTrace();result="FAIL "+fail;}
        if(result!=null){done=true;System.out.println(result);Files.writeString(dir.resolve("audit-result.txt"),result);server.halt(false);}
    }
}
