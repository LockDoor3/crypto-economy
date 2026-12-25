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
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/** Test-only subscriber. Inject into a private copy of the JAR in a fresh loopback test world. */
@EventBusSubscriber(modid="crypto_economy")
public final class RealtyAttachmentNativeFixture {
    private static ServerPlayer player;private static UUID order;
    private static long unpaid,charged;private static BigInteger balanceBefore;
    private static boolean done;
    private static final BlockPos SITE=new BlockPos(8,150,8);
    private static void must(boolean v,String s){if(!v)throw new AssertionError(s);}

    @SubscribeEvent(priority=EventPriority.LOWEST) public static void onTick(ServerTickEvent.Post e) throws Exception {
        if(done||!Boolean.getBoolean("crypto.economy.attachmentFixture"))return;
        Path dir=Path.of(".").toAbsolutePath().normalize();
        if(!dir.getParent().getFileName().toString().equals("support-fixture-120")||!dir.getFileName().toString().startsWith("server-"))
            throw new IllegalStateException("Only a dedicated support fixture directory is allowed.");
        var server=e.getServer();var level=server.overworld();String result=null;
        try{
            if(server.getTickCount()<5)return;
            if(player==null)prepare(server);
            else {
                var history=RealtyBuild.orders(player).stream().filter(o->o.id().equals(order)).findFirst();
                if(history.isEmpty()||!history.get().status().equals("completed_partial")){
                    if(server.getTickCount()<230)return;
                    throw new AssertionError("Order did not finish: "+history);
                }
                var last=history.get();
                must(last.blocks()==3&&last.placed()==2,"true paid count: "+last);
                must(level.getBlockState(SITE).is(Blocks.STONE)&&level.getBlockState(SITE.above()).is(Blocks.REDSTONE_WIRE),"supported structure built");
                must(level.getBlockState(SITE.offset(3,1,0)).isAir()&&level.getBlockState(SITE.east(3)).isAir(),"dangling wire and floor stayed AIR");
                must(last.refund()==unpaid&&last.charged()==charged&&last.spent()==charged-unpaid,"price, prefix, refund: "+last);
                must(GameWallet.balance(server,player.getUUID()).equals(balanceBefore.subtract(BigInteger.valueOf(last.spent()))),"wallet excludes skipped material and labor");
                must(level.getEntitiesOfClass(ItemEntity.class,new AABB(SITE).inflate(6)).isEmpty(),"no item drops");
                result="PASS native quote/start/server ticks: 3 requested, 2 built, 1 unsupported wire skipped; charge "+last.charged()+" cents, spent "+last.spent()+", refunded "+last.refund()+"; wallet reconciled; no item entities.";
            }
        }catch(Throwable failure){failure.printStackTrace();result="FAIL "+failure;}
        if(result!=null){done=true;System.out.println(result);Files.writeString(dir.resolve("support-result.txt"),result);server.halt(false);}
    }

    @SuppressWarnings("unchecked") private static void prepare(MinecraftServer server)throws Exception{
        var level=server.overworld();level.setChunkForced(0,0,true);level.getChunkAt(SITE);
        player=FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"SupportFixture"));player.setPos(2.5,150,2.5);
        var f=PlayerList.class.getDeclaredField("playersByUUID");f.setAccessible(true);
        ((Map<UUID,ServerPlayer>)f.get(server.getPlayerList())).put(player.getUUID(),player);
        must(GameWallet.change(server,player.getUUID(),UUID.randomUUID(),BigInteger.ZERO,BigInteger.valueOf(5000000L)),"isolated player funds");
        var gate=RealtyAccess.status(player);if(!gate.unlocked())must(RealtyAccess.confirm(player,gate.priceCents()).status().unlocked(),"real access");
        var mark=ShopResearch.class.getDeclaredMethod("mark",ServerPlayer.class,ItemStack.class);mark.setAccessible(true);
        mark.invoke(null,player,new ItemStack(Items.STONE));mark.invoke(null,player,new ItemStack(Items.REDSTONE));
        balanceBefore=GameWallet.balance(server,player.getUUID());
        var wire=Blocks.REDSTONE_WIRE.defaultBlockState();var stone=Blocks.STONE.defaultBlockState();
        for(var pos:List.of(SITE,SITE.above(),SITE.east(3),SITE.offset(3,1,0)))level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
        var src=new LitematicReader.Blueprint("Attachment fixture",List.of(new LitematicReader.Cell(new BlockPos(3,1,0),wire),
                new LitematicReader.Cell(new BlockPos(0,1,0),wire),new LitematicReader.Cell(BlockPos.ZERO,stone)));
        var bp=RealtyGridTransfer.decode(RealtyGridTransfer.encode(src,RealtyLimits.snapshot()),"Attachment fixture",RealtyLimits.snapshot());
        var offer=RealtyBuild.bindOriginal(player,RealtyBuild.beginOffer(player,player.position()),bp);
        must(offer!=null,"real offer");
        var cells=RealtyPose.transform(bp,SITE,0,false);var speed=RealtySpeed.NORMAL;
        var one=RealtyBuild.preflight(player,offer,SITE,List.of(new LitematicReader.Cell(SITE.offset(3,1,0),wire)),speed,false,false,List.of());
        must(!one.blocked(),"single wire quote: "+one);unpaid=one.quote().baseTotal();
        var all=RealtyBuild.preflight(player,offer,SITE,cells,speed,false,false,List.of());must(!all.blocked()&&all.quote().blocks()==3,"all cells quoted: "+all);
        charged=all.quote().total();order=UUID.randomUUID();
        var start=RealtyBuild.start(player,offer,SITE,order,cells,speed,false,false,List.of(),all.quote(),"Attachment fixture");
        must(start.accepted(),"real quote/start: "+start);System.out.println("Support fixture order accepted: "+order);
    }
}
