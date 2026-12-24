package com.sss.cryptoeconomy.realty;
import java.nio.file.*;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.item.Items;
public final class RealtyImportCacheTest {
 static void check(boolean yes,String why){if(!yes)throw new AssertionError(why);}
 static double elapsed(long t){return(System.nanoTime()-t)/1e6;}
 static void write(Path file,int w,int h,int l)throws Exception{
    var nbt=new CompoundTag();nbt.putInt("Version",2);nbt.putInt("DataVersion",SharedConstants.WORLD_VERSION);
    nbt.putShort("Width",(short)w);nbt.putShort("Height",(short)h);nbt.putShort("Length",(short)l);
    var palette=new CompoundTag();palette.putInt("minecraft:air",0);palette.putInt("minecraft:stone",1);
    nbt.put("Palette",palette);nbt.putInt("PaletteMax",2);
    byte[] data=new byte[w*h*l];data[0]=1;data[data.length-1]=1;nbt.putByteArray("BlockData",data);
    NbtIo.writeCompressed(nbt,file);
 }
 static void run(Path p)throws Exception {
   var limits=RealtyLimits.HARD;
   long t=System.nanoTime();var base=SchemeImports.readAnchored(p,limits,true);double baseline=elapsed(t);
   t=System.nanoTime();var card=RealtyImportCache.read(p,limits,false);double first=elapsed(t);
   t=System.nanoTime();var selected=RealtyImportCache.read(p,limits,true);double hit=elapsed(t);
   check(card.complete(),"small import retains complete explicit air");
   check(card.blueprint()==selected.blueprint(),"selection reuses immutable card blueprint");
   check(base.cells().equals(selected.blueprint().cells())&&base.airPositions().equals(selected.blueprint().airPositions()),"cached geometry matches full direct import");
   check(RealtyQuote.catalogMaterials(base).equals(card.materials())&&card.materials().equals(selected.materials()),"exact bill unchanged");
   var strict=new RealtyLimits(limits.changes(),limits.scanCells(),1,limits.compressedBytes(),limits.decodedBytes(),limits.radius());
   try{RealtyImportCache.read(p,strict,true);throw new AssertionError("Tighter limit reused old entry");}catch(LitematicReader.TooLarge expected){}
   // Same size, timestamp and path, but different content: never serve stale geometry.
   var bytes=Files.readAllBytes(p);var modified=Files.getLastModifiedTime(p);var bad=bytes.clone();bad[bad.length-1]^=1;
   Files.write(p,bad);Files.setLastModifiedTime(p,modified);
   try{RealtyImportCache.read(p,limits,true);throw new AssertionError("stale import hit");}catch(java.io.IOException expected){}
   Files.write(p,bytes);Files.setLastModifiedTime(p,modified);
   check(RealtyImportCache.read(p,limits,true).blueprint().cells().equals(base.cells()),"restoring file returns original");
   System.out.printf(Locale.ROOT,"%s full=%.3f ms catalogue=%.3f ms hit=%.3f ms (%d/%d cells)%n",p.getFileName(),baseline,first,hit,base.cells().size(),base.airPositions().size());
 }
 public static void main(String[] args)throws Exception {
   PortRealtyBootstrap.prepare();
   SharedConstants.tryDetectVersion();var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);BuiltInRegistries.bootStrap();
   int[] calls={0};
   var survey=new RealtyChunkReadiness.SurveyChunks<Integer>(pos->{calls[0]++;return (pos.getX()>>4)*100+(pos.getZ()>>4);});
   for(int y=0;y<43;y++)for(int z=-23;z<25;z++)for(int x=-22;x<23;x++){
      var pos=new net.minecraft.core.BlockPos(x,y,z);
      check(survey.read(pos)==(x>>4)*100+(z>>4),"positive chunk handles match uncached formula");
   }
   check(calls[0]==16,"92,880 checks only resolve 16 known chunks during one uninterrupted slice");
   var misses=new RealtyChunkReadiness.SurveyChunks<Integer>(pos->{calls[0]++;return null;});
   var zero=net.minecraft.core.BlockPos.ZERO;int before=calls[0];check(misses.read(zero)==null&&misses.read(zero)==null&&calls[0]==before+2,"missing chunks are never memoized");
   var fresh=new RealtyChunkReadiness.SurveyChunks<Integer>(pos->999);check(fresh.read(zero)==999,"next slice uses fresh chunk source");
   var dir=Files.createTempDirectory("realty-cache-check-");var small=dir.resolve("small.schem");var large=dir.resolve("large.schem");
   try{
    write(small,100,50,100);run(small);
    write(large,100,60,100);var card=RealtyImportCache.read(large,RealtyLimits.HARD,false);
    check(!card.complete()&&card.blueprint().airPositions().isEmpty(),"large catalogue avoids allocating explicit air");
    var selected=RealtyImportCache.read(large,RealtyLimits.HARD,true);
    check(selected.blueprint().airPositions().size()==599998&&selected.blueprint().cells().size()==2,"large selection preserves explicit air");
    check(selected.blueprint()!=RealtyImportCache.read(large,RealtyLimits.HARD,true).blueprint(),"oversized blueprint not retained");
    check(RealtyQuote.catalogMaterials(selected.blueprint()).equals(card.materials()),"large card and selection bill match");
    if(args.length>0){var actual=dir.resolve("actual.schem");Files.copy(Path.of(args[0]),actual);try{run(actual);}finally{Files.deleteIfExists(actual);}}
    System.out.println("Cache checks passed: same source, stricter limits, same-metadata replacement, large fallback and exact material counts.");
   }finally{Files.deleteIfExists(small);Files.deleteIfExists(large);Files.deleteIfExists(dir);}
 }
}
