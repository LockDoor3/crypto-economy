package com.sss.cryptoeconomy.realty;

import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import com.sss.cryptoeconomy.RealtyAccessSettings;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.Bootstrap;

/** Tests every production Litematic route with raw and compressed NBT; optional real inputs stay read-only. */
public final class RealtyRawLitematicImportTest {
    private static void must(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    private static CompoundTag point(int x,int y,int z){var t=new CompoundTag();t.putInt("x",x);t.putInt("y",y);t.putInt("z",z);return t;}
    private static CompoundTag root(){
        var t=new CompoundTag();t.putInt("Version",6);t.putInt("SubVersion",1);t.putInt("MinecraftDataVersion",3955);
        var metadata=new CompoundTag();metadata.putString("Name","Raw import fixture");metadata.putString("Author","Fixture");t.put("Metadata",metadata);
        var palette=new ListTag();
        for(String id:List.of("minecraft:air","minecraft:stone","minecraft:barrier","fixture:unknown")){var b=new CompoundTag();b.putString("Name",id);palette.add(b);}
        var region=new CompoundTag();region.put("Position",point(0,0,0));region.put("Size",point(4,1,1));region.put("BlockStatePalette",palette);
        // stone, air, excluded technical barrier, protected unknown
        region.putLongArray("BlockStates",new long[]{225L});var regions=new CompoundTag();regions.put("Fixture",region);t.put("Regions",regions);return t;
    }
    private static void raw(CompoundTag root,Path file)throws IOException{
        try(var stream=new DataOutputStream(Files.newOutputStream(file))){NbtIo.write(root,stream);}
    }
    private static void same(LitematicReader.Blueprint a,LitematicReader.Blueprint b,String label){
        must(a.name().equals(b.name())&&a.author().equals(b.author())&&a.cells().equals(b.cells())
                &&a.airPositions().equals(b.airPositions())&&a.protectedCells().equals(b.protectedCells()),label);
    }
    @FunctionalInterface interface Read { void run() throws IOException; }
    private static void fails(Read r,String label)throws IOException{
        try{r.run();throw new AssertionError("Invalid input accepted: "+label);}catch(IOException expected){}
    }
    private static void limit(Read r,LitematicReader.Limit expected,String label)throws IOException{
        try{r.run();throw new AssertionError("Limit not enforced: "+label);}catch(LitematicReader.TooLarge e){
            must(e.limit.kind()==expected,"Incorrect limit "+e.limit+" for "+label);
        }
    }
    public static void main(String[] args)throws Exception{
        PortRealtyBootstrap.prepare();SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);BuiltInRegistries.bootStrap();
        var dir=Files.createTempDirectory("eco-raw-litematic-");
        Path raw=dir.resolve("raw.litematic"),gzip=dir.resolve("gzip.litematic"),broken=dir.resolve("broken.litematic"),schem=dir.resolve("raw.schem");
        try{
            var root=root();raw(root,raw);NbtIo.writeCompressed(root,gzip);
            var expected=SchemeImports.read(gzip,RealtyLimits.DEFAULT);
            must(expected.cells().size()==1&&expected.airPositions().size()==1&&expected.protectedCells().size()==1,"Excluded and protected cells are not air");
            same(expected,SchemeImports.read(raw,RealtyLimits.DEFAULT),"full read equality");
            same(SchemeImports.readForCatalog(gzip,RealtyLimits.DEFAULT),SchemeImports.readForCatalog(raw,RealtyLimits.DEFAULT),"catalogue equality");
            same(SchemeImports.readAnchored(gzip,RealtyLimits.DEFAULT,true),SchemeImports.readAnchored(raw,RealtyLimits.DEFAULT,true),"anchored equality");
            var a=SchemeImports.readCacheableSummary(gzip,RealtyLimits.DEFAULT);var b=SchemeImports.readCacheableSummary(raw,RealtyLimits.DEFAULT);
            must(a.complete()&&b.complete()&&a.materials().equals(b.materials()),"Cacheable summary equality");same(a.blueprint(),b.blueprint(),"cacheable blueprint equality");
            same(RealtyImportCache.read(gzip,RealtyLimits.DEFAULT,false).blueprint(),RealtyImportCache.read(raw,RealtyLimits.DEFAULT,false).blueprint(),"Actual cache read equality");
            same(RealtyImportCache.read(gzip,RealtyLimits.DEFAULT,true).blueprint(),RealtyImportCache.read(raw,RealtyLimits.DEFAULT,true).blueprint(),"Actual selection equality");
            must(LitematicReader.readGrid(gzip,t->t.getStringOr("Name",""),"minecraft:air"::equals)
                    .equals(LitematicReader.readGrid(raw,t->t.getStringOr("Name",""),"minecraft:air"::equals)),"Generic grid equality");
            byte[] rawBytes=Files.readAllBytes(raw),gzBytes=Files.readAllBytes(gzip);
            Files.write(broken,Arrays.copyOf(rawBytes,rawBytes.length-1));fails(()->SchemeImports.read(broken,RealtyLimits.DEFAULT),"Truncated raw");
            Files.write(broken,Arrays.copyOf(rawBytes,rawBytes.length+1));fails(()->SchemeImports.readCacheableSummary(broken,RealtyLimits.DEFAULT),"Trailing raw byte");
            Files.write(broken,Arrays.copyOf(gzBytes,gzBytes.length-3));fails(()->SchemeImports.read(broken,RealtyLimits.DEFAULT),"Truncated gzip footer");
            Files.write(broken,new byte[]{0x01,0x02,0x03});fails(()->SchemeImports.read(broken,RealtyLimits.DEFAULT),"Invalid raw root");
            Files.write(schem,rawBytes);fails(()->SchemeImports.read(schem,RealtyLimits.DEFAULT),"Raw sponge remains rejected");
            fails(()->SchemeImports.readCacheableSummary(schem,RealtyLimits.DEFAULT),"Raw sponge summary remains rejected");
            var small=new RealtyLimits(1,1,3,16L<<20,256L<<20,500);
            for(Path path:List.of(raw,gzip)){
                limit(()->SchemeImports.read(path,small),LitematicReader.Limit.CELLS,"Cell cap");
                limit(()->SchemeImports.readCacheableSummary(path,small),LitematicReader.Limit.CELLS,"Catalogue cell cap");
            }
            root.putByteArray("Padding",new byte[(1<<20)+1024]);raw(root,raw);NbtIo.writeCompressed(root,gzip);
            var compressedCap=new RealtyLimits(1,1,4,1L<<20,2L<<20,500);
            limit(()->SchemeImports.read(raw,compressedCap),LitematicReader.Limit.COMPRESSED,"Raw input cap");
            var decodedCap=new RealtyLimits(1,1,4,2L<<20,1L<<20,500);
            limit(()->SchemeImports.read(raw,decodedCap),LitematicReader.Limit.NBT,"Raw decoded cap");
            limit(()->SchemeImports.read(gzip,decodedCap),LitematicReader.Limit.NBT,"Gzip decoded cap");
            must(RealtyLimits.DEFAULT.schemeCells()==5_000_000&&RealtyLimits.HARD.schemeCells()==50_000_000,"Default/hard caps unchanged");
            System.out.println("PASS: raw/gzip catalogue, cached summary, selection, grid, technical protections, corrupt/trailing data and separate size limits.");
        }finally{
            Files.deleteIfExists(raw);Files.deleteIfExists(gzip);Files.deleteIfExists(broken);Files.deleteIfExists(schem);Files.deleteIfExists(dir);
        }
        // Real test user's configured limits, clamped to a 4 GiB Java heap exactly as production does.
        var productionSettings=new RealtyAccessSettings.Settings(true,500_000L,50_000_000,100_000_000,50_000_000,16L<<20,256L<<20,500);
        var effective=RealtyLimits.from(productionSettings,4L<<30);
        for(String arg:args){
            Path file=Path.of(arg);String name=file.getFileName().toString();var start=System.nanoTime();
            var metadata=LitematicReader.readNbt(file,effective,true);
            long slots=0;var regions=metadata.getCompoundOrEmpty("Regions");
            for(String key:regions.keySet()){var size=regions.getCompoundOrEmpty(key).getCompoundOrEmpty("Size");
                slots+=Math.abs((long)size.getIntOr("x",0)*size.getIntOr("y",0)*size.getIntOr("z",0));}
            if(slots>RealtyLimits.DEFAULT.schemeCells()){
                limit(()->SchemeImports.readForCatalog(file,RealtyLimits.DEFAULT),LitematicReader.Limit.CELLS,"Default actual "+name);
                limit(()->SchemeImports.readCacheableSummary(file,RealtyLimits.DEFAULT),LitematicReader.Limit.CELLS,"Default cached actual "+name);
            }else must(SchemeImports.readForCatalog(file,RealtyLimits.DEFAULT).cells().size()>0,"Default actual "+name);
            var summary=RealtyImportCache.read(file,effective,false);
            var full=RealtyImportCache.read(file,effective,true);
            must(full.blueprint().cells().equals(summary.blueprint().cells())&&full.materials().equals(summary.materials()),"Actual catalogue/build parity "+name);
            must(full.blueprint().cells().size()>0&&full.blueprint().cells().size()+full.blueprint().airPositions().size()+full.blueprint().protectedCells().size()<=slots,"Actual grid bounds "+name);
            var hard=SchemeImports.readForCatalog(file,RealtyLimits.HARD);
            must(hard.cells().size()==full.blueprint().cells().size(),"Hard limit actual "+name);
            System.out.printf("PASS: %s : %d slots, %d solids, %d explicit air, %d protected, %.2fs.%n",
                    name,slots,full.blueprint().cells().size(),full.blueprint().airPositions().size(),full.blueprint().protectedCells().size(),(System.nanoTime()-start)/1e9);
        }
    }
}
