package com.sss.cryptoeconomy.realty;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;

public final class RealtyLocalAnchorEcoTest {
    public static void main(String[] args) throws Exception {
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        var bootstrapped = Bootstrap.class.getDeclaredField("isBootstrapped");
        bootstrapped.setAccessible(true);
        bootstrapped.setBoolean(null, true);
        BuiltInRegistries.bootStrap();
        var base=Path.of(args[0]);
        for (String file : List.of("kleines-jugendstil-haus-01.schem","snow-house-pack-demo.schem")) {
            var path=base.resolve(file);
            byte[] original=Files.readAllBytes(path);
            var full=SchemeImports.readAnchored(path,RealtyLimits.HARD,true);
            var catalogue=SchemeImports.readAnchored(path,RealtyLimits.HARD,false);
            check(!full.cells().isEmpty() && full.cells().equals(catalogue.cells()) && catalogue.airPositions().isEmpty());
            var target=new BlockPos(90,65,123);
            var world=RealtyPose.transform(full,target,1,false);
            var air=RealtyPose.transformAir(full,target,1,false);
            int minY=Integer.MAX_VALUE,minX=Integer.MAX_VALUE,maxX=Integer.MIN_VALUE,minZ=Integer.MAX_VALUE,maxZ=Integer.MIN_VALUE;
            for (var cell:world) {
                var p=cell.pos();
                minY=Math.min(minY,p.getY());minX=Math.min(minX,p.getX());maxX=Math.max(maxX,p.getX());
                minZ=Math.min(minZ,p.getZ());maxZ=Math.max(maxZ,p.getZ());
            }
            for (var p:air) {
                minY=Math.min(minY,p.getY());minX=Math.min(minX,p.getX());maxX=Math.max(maxX,p.getX());
                minZ=Math.min(minZ,p.getZ());maxZ=Math.max(maxZ,p.getZ());
            }
            check(minY==target.getY() && Math.abs(minX+maxX-2*target.getX())<=1 && Math.abs(minZ+maxZ-2*target.getZ())<=1);
            check(Arrays.equals(original,Files.readAllBytes(path)));
            System.out.printf("%s: %,d solids, %,d air, rotates about the anchor.%n",file,world.size(),air.size());
        }
    }

    private static void check(boolean ok) { if (!ok) throw new AssertionError("Unexpected actual schematic placement"); }
}
