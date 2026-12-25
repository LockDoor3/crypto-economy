package com.sss.cryptoeconomy.realty;

import com.sss.cryptoexchange.economy.GameWallet;
import com.sss.cryptoexchange.economy.RealtyAccess;
import java.math.BigInteger;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A real server order must place supported wire, skip dangling wire and refund only that step. */
@GameTestHolder("crypto_economy")
@PrefixGameTestTemplate(false)
public class RealtyAttachmentGameTest {
    @GameTest(template="empty",batch="realty_native_attachment",timeoutTicks=300)
    public static void unsupportedWire(GameTestHelper h)throws Exception{
        var player=RealtyServerGameTest.peer(h,"AttachmentOwner");
        var home=h.absolutePos(new BlockPos(1,1,1));
        var origin=h.absolutePos(new BlockPos(5,2,4));
        player.setPos(home.getX()+.5,home.getY(),home.getZ()+.5);
        var level=h.getLevel();var owner=player.getUUID();
        h.assertTrue(GameWallet.change(player.server,owner,UUID.randomUUID(),BigInteger.ZERO,BigInteger.valueOf(5000000L)),"Funding");
        var access=RealtyAccess.status(player);
        h.assertTrue(access.unlocked()||RealtyAccess.confirm(player,access.priceCents()).status().unlocked(),"Access");
        var forge=player.getPersistentData();var data=forge.getCompound(Player.PERSISTED_NBT_TAG);
        var learned=data.getCompound("crypto_economy_studied_items");
        learned.putBoolean("minecraft:stone",true);learned.putBoolean("minecraft:redstone",true);
        data.put("crypto_economy_studied_items",learned);forge.put(Player.PERSISTED_NBT_TAG,data);
        var supported=origin.above();var dangling=origin.east(2).above();
        var air=Blocks.AIR.defaultBlockState();var wire=Blocks.REDSTONE_WIRE.defaultBlockState();
        for(var pos:List.of(origin,supported,dangling,dangling.below()))level.setBlockAndUpdate(pos,air);
        // Declare the attachment first on purpose: the scheduler must place its support first.
        var bp=new LitematicReader.Blueprint("Wire fixture",List.of(
                new LitematicReader.Cell(new BlockPos(0,1,0),wire),
                new LitematicReader.Cell(new BlockPos(2,1,0),wire),
                new LitematicReader.Cell(BlockPos.ZERO,Blocks.STONE.defaultBlockState())));
        var offer=RealtyBuild.bindOriginal(player,RealtyBuild.beginOffer(player,player.position()),bp);
        var cells=RealtyPose.transform(bp,origin,0,false);
        var speed=RealtySpeed.NORMAL;
        var q=RealtyBuild.preflight(player,offer,origin,cells,speed,false,false,List.of());
        h.assertTrue(!q.blocked(),"Preflight "+q.error());
        var id=UUID.randomUUID();
        var result=RealtyBuild.start(player,offer,origin,id,cells,speed,false,false,List.of(),q.quote(),"Wire fixture");
        h.assertTrue(result.accepted(),"Start "+result.code());
        h.succeedWhen(()->{
            var order=RealtyBuild.orders(player).stream().filter(o->o.id().equals(id)&&o.status().equals("completed_partial")).findFirst().orElse(null);
            h.assertTrue(order!=null,"Order must reach partial completion");
            h.assertTrue(level.getBlockState(origin).is(Blocks.STONE),"Support placed");
            h.assertTrue(level.getBlockState(supported).is(Blocks.REDSTONE_WIRE),"Supported wire survives");
            h.assertTrue(level.getBlockState(dangling).isAir(),"Unsupported wire never placed");
            h.assertTrue(level.getEntitiesOfClass(ItemEntity.class,new AABB(origin).inflate(5)).isEmpty(),"No dropped or duplicated items");
            h.assertTrue(order.placed()==2&&order.blocks()==3&&order.refund()>0&&order.charged()==order.spent()+order.refund(),"Only two actual placements charged");
        });
    }
}
