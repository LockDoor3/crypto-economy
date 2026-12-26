package com.sss.cryptoeconomy.realty;

import java.nio.file.*;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Native piston type/facing identity and durable admission/release safety, without a world. */
public final class RealtyPistonDeferralTest {
    private static int checks;
    private static void must(boolean yes,String reason){checks++;if(!yes)throw new AssertionError(reason);}
    private static final String WAL="crypto_economy-realty-pistons.wal",SNAPSHOT="crypto_economy-realty-pistons.dat";
    public static void main(String[] args)throws Exception{
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);BuiltInRegistries.bootStrap();
        var codes=new HashSet<Byte>();
        for(var block:List.of(Blocks.PISTON,Blocks.STICKY_PISTON))for(var dir:Direction.values()){
            var base=block.defaultBlockState().setValue(BlockStateProperties.FACING,dir);
            byte code=RealtyPistonDeferral.code(base);
            must(code>=1&&code<=12&&codes.add(code),"exact physical piston type and direction");
            must(code==RealtyPistonDeferral.code(base.setValue(BlockStateProperties.EXTENDED,true)),"extension is native dynamic state, not ownership");
            must(RealtyPistonDeferral.newPiston(Blocks.AIR.defaultBlockState(),base),"fresh piston");
            must(RealtyPistonDeferral.newPiston(Blocks.MAGMA_BLOCK.defaultBlockState(),base),"confirmed ordinary replacement");
            must(!RealtyPistonDeferral.newPiston(Blocks.PISTON.defaultBlockState(),base)
                    &&!RealtyPistonDeferral.newPiston(Blocks.STICKY_PISTON.defaultBlockState(),base),"never seize existing piston");
        }
        must(codes.size()==12&&RealtyPistonDeferral.code(Blocks.PISTON_HEAD.defaultBlockState())==0
                &&RealtyPistonDeferral.code(Blocks.MOVING_PISTON.defaultBlockState())==0,"only real piston bases");
        must(!RealtyPistonDeferral.newPiston(Blocks.AIR.defaultBlockState(),Blocks.MAGMA_BLOCK.defaultBlockState()),"no other block owned");
        Path dir=Files.createTempDirectory("eco-piston-proof-");
        try{
            var manifest=dir.resolve("job.dat");var a=UUID.randomUUID();var b=UUID.randomUUID();
            var fresh=new RealtyPistonDeferral(manifest);
            must(!fresh.canContinue(a)&&!fresh.canContinue(a,true),"missing journal cannot authorise marked order");
            must(fresh.beginOrder(a)&&Files.isRegularFile(dir.resolve(WAL)),"force empty order header before funding");
            var recovered=new RealtyPistonDeferral(manifest);must(recovered.canContinue(a)&&!recovered.canContinue(b),"matching header only");
            // No placed piston or mutation: an empty, unpaid orphan can be safely superseded.
            must(recovered.beginOrder(b),"empty orphan header superseded without ownership or payment");
            var active=new RealtyPistonDeferral(manifest);must(active.canContinue(b)&&!active.canContinue(a),"new request only");
            must(active.discardUnfunded(b),"empty unpaid admission discarded");
            var closed=new RealtyPistonDeferral(manifest);
            must(!closed.canContinue(b)&&closed.canContinue(b,true)&&!closed.beginOrder(b),"terminal release idempotent, not reopened");
            var c=UUID.randomUUID();must(closed.beginOrder(c),"next order after orphan and terminal release");
            Files.delete(dir.resolve(WAL));var missing=new RealtyPistonDeferral(manifest);
            must(!missing.canContinue(c)&&!missing.canContinue(c,true),"deleted active WAL stops marked construction");
            var d=UUID.randomUUID();must(missing.beginOrder(d),"fresh unrelated admission still permitted");
            Path wal=dir.resolve(WAL);Files.write(wal,new byte[]{0,0,0,9,1},StandardOpenOption.APPEND);
            var damaged=new RealtyPistonDeferral(manifest);
            must(!damaged.canContinue(d)&&!damaged.beginOrder(UUID.randomUUID()),"partial journal fails closed");
            must(Files.exists(wal),"damaged journal retained, not destroyed");
            // A corrupted terminal snapshot cannot be read as a valid release receipt.
            Files.delete(wal);Path snap=dir.resolve(SNAPSHOT);byte[] bytes=Files.readAllBytes(snap);bytes[bytes.length-1]^=1;Files.write(snap,bytes);
            var corrupt=new RealtyPistonDeferral(manifest);
            must(!corrupt.canContinue(b,true)&&!corrupt.beginOrder(UUID.randomUUID()),"snapshot checksum required");
            must(Files.exists(snap),"corrupt snapshot retained");
        }finally{
            try(var children=Files.list(dir)){for(var child:children.toList())Files.deleteIfExists(child);}
            Files.deleteIfExists(dir);
        }
        System.out.println("PASS: "+checks+" native piston type/facing, nonownership, empty admission, missing/partial WAL, terminal release and damaged snapshot checks.");
    }
}
