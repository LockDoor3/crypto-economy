package com.sss.cryptoeconomy.realty;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

public final class RealtyPoseBoundsTest {
    public static void main(String[] args) throws Exception {
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        var bootstrapped = Bootstrap.class.getDeclaredField("isBootstrapped");
        bootstrapped.setAccessible(true);
        bootstrapped.setBoolean(null, true);
        BuiltInRegistries.bootStrap();
        if(!RealtyPose.insideHorizontalPreview(1475.5,-844.5,975.5,-844.5)
                || RealtyPose.insideHorizontalPreview(1475.51,-844.5,975.5,-844.5)
                || !RealtyPose.insideHorizontalPreview(1275.5,-444.5,975.5,-844.5)
                || RealtyPose.insideHorizontalPreview(1475.5,-344.5,975.5,-844.5))
            throw new AssertionError("Render radius is 500 horizontal blocks centered on the player");
        // A whole-section fast path must be exactly equivalent to testing every block center.
        int compared=0;
        for(int x=-512;x<=512;x+=16)for(int z=-512;z<=512;z+=16){
            var box=new AABB(x,0,z,x+16,16,z+16);
            boolean all=true;
            for(int bx=x;bx<x+16;bx++)for(int bz=z;bz<z+16;bz++)
                all &= RealtyPose.insideHorizontalPreview(bx+.5,bz+.5,.25,-.75);
            if(all!=RealtyPose.sectionInsideHorizontalPreview(box,.25,-.75))
                throw new AssertionError("Section fast path changes visible cells at "+x+","+z);
            compared++;
        }
        System.out.println("Exact section radius fast path checked in "+compared+" sections.");
        var laptop=new net.minecraft.world.phys.Vec3(10.5,64.5,-8.5);
        if(!RealtyPlacementRange.withinPreviewTravel(laptop,laptop.add(10,0,0))
                ||!RealtyPlacementRange.withinPreviewTravel(laptop,laptop.add(500,0,0))
                ||!RealtyPlacementRange.withinPreviewTravel(laptop,laptop.add(300,400,0))
                ||RealtyPlacementRange.withinPreviewTravel(laptop,laptop.add(500.01,0,0))
                ||RealtyPlacementRange.withinPreviewTravel(laptop,laptop.add(0,500.01,0)))
            throw new AssertionError("Travel limit is a fixed 500-block radius from the laptop");
        var seen=new RealtyPlacementRange.Seen();
        for(int x:new int[]{-500,-200,0,200,500})for(int y:new int[]{-500,0,500})for(int z:new int[]{-500,0,500}){
            var cell=new BlockPos(x,y,z);
            int key=RealtyPlacementRange.relativeKey(cell,BlockPos.ZERO);
            if(!RealtyPlacementRange.positionForKey(key,BlockPos.ZERO).equals(cell)||!seen.add(key)||seen.add(key))
                throw new AssertionError("Widened packed coordinates round-trip without aliasing");
        }
        for(var direction:net.minecraft.core.Direction.values())
            if(!RealtyPose.translationTarget(BlockPos.ZERO,direction,false).equals(BlockPos.ZERO.relative(direction))
                    ||!RealtyPose.translationTarget(BlockPos.ZERO,direction,true).equals(BlockPos.ZERO.relative(direction,10)))
                throw new AssertionError("Shift movement is exactly 10; ordinary is 1");
        var placementRange=new RealtyPlacementRange(BlockPos.ZERO,200);
        var nearEdge=new BlockPos(195,0,0);
        if(!placementRange.stayOrMove(nearEdge,RealtyPose.translationTarget(nearEdge,net.minecraft.core.Direction.EAST,true)).equals(nearEdge))
            throw new AssertionError("Shift movement cannot cross the placement boundary");
        var folder=java.nio.file.Files.createTempDirectory("realty-range-500-");
        var planFile=folder.resolve("plan.dat");
        try {
            var id=java.util.UUID.randomUUID();
            var center=new BlockPos(0,64,0);
            var position=new BlockPos(499,64,0);
            var packed=new RealtyPackedPlan(1);
            packed.setStep(0,position,Blocks.AIR.defaultBlockState(),Blocks.STONE.defaultBlockState(),10,0);
            packed.write(planFile,id);
            if(!RealtyPackedPlan.read(planFile,id,new RealtyPlacementRange(center,500),false,10).get(0).pos().equals(position))
                throw new AssertionError("Packed plan preserves placements beyond the previous limit");
        }finally{
            java.nio.file.Files.deleteIfExists(planFile);
            java.nio.file.Files.deleteIfExists(folder);
        }
        var p = new BlockPos(-61, -20, -35);
        var q = new BlockPos(130, 130, 63);
        var stone = Blocks.STONE.defaultBlockState();
        var source = new LitematicReader.Blueprint("Bounds",
                List.of(new LitematicReader.Cell(p, stone), new LitematicReader.Cell(q, stone)), List.of(p, q));
        var origin = new BlockPos(10_432, 64, -16_384);
        int[] limits = {-61, -20, -35, 130, 130, 63};
        for (int turns = 0; turns < 4; turns++) for (boolean mirror : List.of(false, true)) {
            var transformed = RealtyPose.transform(source, origin, turns, mirror);
            var expected = new AABB(transformed.get(0).pos()).minmax(new AABB(transformed.get(1).pos()));
            if (!expected.equals(RealtyPose.bounds(limits, origin, turns, mirror)))
                throw new AssertionError("Solid envelope differs for rotation=" + turns + ", mirrored=" + mirror);
            var air = RealtyPose.transformAir(source, origin, turns, mirror);
            if (!air.get(0).equals(transformed.get(0).pos()) || !air.get(1).equals(transformed.get(1).pos()))
                throw new AssertionError("Air and solid placement disagree");
        }
        System.out.println("Exact hologram envelope and lazy solid/air coordinate parity passed in all 8 poses.");
    }
}
