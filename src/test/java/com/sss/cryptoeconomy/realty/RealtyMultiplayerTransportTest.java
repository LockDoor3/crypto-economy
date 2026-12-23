package com.sss.cryptoeconomy.realty;

import java.util.*;
import java.util.zip.*;
import java.io.*;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Offline transport fixture: real block grids, real estimate DTOs, no game window or user's save. */
public final class RealtyMultiplayerTransportTest {
    public static void main(String[] args)throws Exception {
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var stone=Blocks.STONE.defaultBlockState();var wire=Blocks.REDSTONE_WIRE.defaultBlockState().setValue(BlockStateProperties.POWER,13);
        var source=new LitematicReader.Blueprint("House",List.of(new LitematicReader.Cell(new BlockPos(0,0,0),stone),
                new LitematicReader.Cell(new BlockPos(-1,1,2),wire)),List.of(new BlockPos(-2,1,2)));
        var bytes=RealtyGridTransfer.encode(source,RealtyLimits.DEFAULT);var decoded=RealtyGridTransfer.decode(bytes,source.name(),RealtyLimits.DEFAULT);
        check(decoded.cells().size()==2&&decoded.airPositions().equals(source.airPositions()),"explicit air and both solids preserved");
        check(decoded.cells().stream().anyMatch(c->c.pos().equals(BlockPos.ZERO)&&c.state()==stone),"origin");
        check(decoded.cells().stream().anyMatch(c->c.pos().equals(new BlockPos(-1,1,2))&&c.state().getValue(BlockStateProperties.POWER)==0),"derived power sanitized");
        rejected(()->RealtyGridTransfer.decode(Arrays.copyOf(bytes,bytes.length-5),source.name(),RealtyLimits.DEFAULT));
        var dup=new LitematicReader.Blueprint("dup",List.of(new LitematicReader.Cell(BlockPos.ZERO,stone)),List.of(BlockPos.ZERO));
        rejected(()->RealtyGridTransfer.decode(RealtyGridTransfer.encode(dup,RealtyLimits.DEFAULT),"dup",RealtyLimits.DEFAULT));
        var tech=new LitematicReader.Blueprint("excluded",List.of(new LitematicReader.Cell(BlockPos.ZERO,Blocks.BARRIER.defaultBlockState())));
        rejected(()->RealtyGridTransfer.decode(RealtyGridTransfer.encode(tech,RealtyLimits.DEFAULT),"excluded",RealtyLimits.DEFAULT));
        var q=new RealtyQuote.Quote(123,456,3,List.of(),10,1,List.of(new RealtyQuote.SiteCell(BlockPos.ZERO,stone,Blocks.DIRT.defaultBlockState())),5,Set.of("minecraft:stone"));
        for(var blocked:new boolean[]{false,true}){
            var reason=blocked?new RealtyBuild.Blocker("occupied",BlockPos.ZERO,Blocks.STONE):null;
            var b=new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());try{
                RealtyWireView.quote(b,q);RealtyWireView.blocker(b,reason);var display=RealtyWireView.quote(b);
                check(display.total()==q.total()&&display.stockBlocks().equals(q.stockBlocks())&&display.confirmedSite().isEmpty(),"quote only discloses display values");
                check(b.readInt()==1,"replacement count");check(Objects.equals(RealtyWireView.blocker(b),reason)&&b.readableBytes()==0,"exact blocker wire order");
            }finally{b.release();}
        }
        var selected=new RealtyMultiplayer.Placement(new BlockPos(3,60,8),2,true,RealtySpeed.VERY_FAST,true,false,Set.of(BuiltInRegistries.BLOCK.getKey(Blocks.STONE)));
        var b=new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());try{selected.write(b);check(selected.equals(RealtyMultiplayer.Placement.read(b))&&b.readableBytes()==0,"same coordinates and settings");}finally{b.release();}
        System.out.println("PASS: real grid upload, explicit air, palette normalization, bounds/integrity, technical blocks, pose/filter, estimate/blocker round trips.");
    }
    private static void rejected(Throwing t)throws Exception{try{t.run();}catch(IOException|IllegalArgumentException expected){return;}throw new AssertionError("Invalid input accepted");}
    interface Throwing{void run()throws Exception;}
    static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
}