package com.sss.cryptoeconomy.realty;

import java.math.BigInteger;
import java.util.*;
import com.mojang.authlib.GameProfile;
import com.sss.cryptoeconomy.ShopResearch;
import com.sss.cryptoexchange.economy.GameWallet;
import com.sss.cryptoexchange.economy.RealtyAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.common.util.FakePlayerFactory;

@GameTestHolder("crypto_economy")
@PrefixGameTestTemplate(false)
public final class RealtyAttachmentNativeGameTest {
    private static void must(boolean yes,String description){if(!yes)throw new AssertionError(description);}
    @GameTest(template="empty",batch="attachment",timeoutTicks=300)
    @SuppressWarnings("unchecked")
    public static void verify(GameTestHelper h) throws Exception {
        var level=h.getLevel(); var server=level.getServer(); var site=new BlockPos(8,150,8);
        level.setChunkForced(0,0,true);level.getChunkAt(site);
        ServerPlayer player=FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"SupportFixture"));
        player.setPos(2.5,150,2.5);
        var f=PlayerList.class.getDeclaredField("playersByUUID");f.setAccessible(true);
        var players=(Map<UUID,ServerPlayer>)f.get(server.getPlayerList());
        players.put(player.getUUID(),player);
        must(GameWallet.change(server,player.getUUID(),UUID.randomUUID(),BigInteger.ZERO,BigInteger.valueOf(5000000L)),"isolated player funds");
        var gate=RealtyAccess.status(player);
        if(!gate.unlocked())must(RealtyAccess.confirm(player,gate.priceCents()).status().unlocked(),"real access");
        var mark=ShopResearch.class.getDeclaredMethod("mark",ServerPlayer.class,ItemStack.class);mark.setAccessible(true);
        mark.invoke(null,player,new ItemStack(Items.STONE));mark.invoke(null,player,new ItemStack(Items.REDSTONE));
        var balanceBefore=GameWallet.balance(server,player.getUUID());
        var wire=Blocks.REDSTONE_WIRE.defaultBlockState();var stone=Blocks.STONE.defaultBlockState();
        for(var pos:List.of(site,site.above(),site.east(3),site.offset(3,1,0)))level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
        var src=new LitematicReader.Blueprint("Attachment fixture",List.of(new LitematicReader.Cell(new BlockPos(3,1,0),wire),
                new LitematicReader.Cell(new BlockPos(0,1,0),wire),new LitematicReader.Cell(BlockPos.ZERO,stone)));
        var bp=RealtyGridTransfer.decode(RealtyGridTransfer.encode(src,RealtyLimits.snapshot()),"Attachment fixture",RealtyLimits.snapshot());
        var offer=RealtyBuild.bindOriginal(player,RealtyBuild.beginOffer(player,player.position()),bp);
        must(offer!=null,"real offer");
        var cells=RealtyPose.transform(bp,site,0,false);var speed=RealtySpeed.NORMAL;
        var one=RealtyBuild.preflight(player,offer,site,List.of(new LitematicReader.Cell(site.offset(3,1,0),wire)),speed,false,false,List.of());
        must(!one.blocked(),"single wire quote: "+one);long unpaid=one.quote().baseTotal();
        var all=RealtyBuild.preflight(player,offer,site,cells,speed,false,false,List.of());
        must(!all.blocked()&&all.quote().blocks()==3,"all cells quoted: "+all);
        long charged=all.quote().total();UUID order=UUID.randomUUID();
        var start=RealtyBuild.start(player,offer,site,order,cells,speed,false,false,List.of(),all.quote(),"Attachment fixture");
        must(start.accepted(),"real quote/start: "+start);
        h.onEachTick(()->{
            var match=RealtyBuild.orders(player).stream().filter(o->o.id().equals(order)).findFirst();
            if(match.isEmpty()||!match.get().status().equals("completed_partial"))return;
            var last=match.get();
            must(last.blocks()==3&&last.placed()==2,"true paid count: "+last);
            must(level.getBlockState(site).is(Blocks.STONE)&&level.getBlockState(site.above()).is(Blocks.REDSTONE_WIRE),"supported structure built");
            must(level.getBlockState(site.offset(3,1,0)).isAir()&&level.getBlockState(site.east(3)).isAir(),"dangling wire and floor stayed AIR");
            must(last.refund()==unpaid&&last.charged()==charged&&last.spent()==charged-unpaid,"price, prefix, refund: "+last);
            must(GameWallet.balance(server,player.getUUID()).equals(balanceBefore.subtract(BigInteger.valueOf(last.spent()))),"wallet excludes skipped material and labor");
            must(level.getEntitiesOfClass(ItemEntity.class,new AABB(site).inflate(6)).isEmpty(),"no item drops");
            String result="PASS native quote/start/server ticks: 3 requested, 2 built, 1 unsupported wire skipped; charge "+last.charged()+" cents, spent "+last.spent()+", refunded "+last.refund()+"; wallet reconciled; no item entities.";
            System.out.println(result);
            players.remove(player.getUUID());
            h.succeed();
        });
    }
}
