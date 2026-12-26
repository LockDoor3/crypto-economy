package com.sss.cryptoeconomy.realty;

import java.io.*;
import java.util.*;
import java.nio.file.*;
import java.util.zip.GZIPInputStream;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.nbt.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.network.FriendlyByteBuf;
import io.netty.buffer.Unpooled;

/** Missing registry entries remain distinct from explicit demolition air in every import and transport. */
public final class RealtyProtectedImportTest {
    private static int checks;
    private static final String UNKNOWN="fixture:removed_panel";
    private static void must(boolean yes,String why){checks++;if(!yes)throw new AssertionError(why);}
    private static CompoundTag point(int x,int y,int z){var t=new CompoundTag();t.putInt("x",x);t.putInt("y",y);t.putInt("z",z);return t;}
    private static CompoundTag state(String id){var s=new CompoundTag();s.putString("Name",id);return s;}
    private static ListTag palette(String... ids){var p=new ListTag();for(String id:ids)p.add(state(id));return p;}
    private static ListTag vec(int x,int y,int z){var p=new ListTag();p.add(IntTag.valueOf(x));p.add(IntTag.valueOf(y));p.add(IntTag.valueOf(z));return p;}
    private static CompoundTag region(int x,String[] ids,int size,long bits){
        var r=new CompoundTag();r.put("Position",point(x,0,0));r.put("Size",point(size,1,1));r.put("BlockStatePalette",palette(ids));r.putLongArray("BlockStates",new long[]{bits});return r;
    }
    private static void write(CompoundTag root,Path path)throws IOException{NbtIo.writeCompressed(root,path);}
    @FunctionalInterface interface Read{void run()throws IOException;}
    private static void reject(Read r,String why)throws IOException{try{r.run();throw new AssertionError(why);}catch(IOException expected){checks++;}}
    private static CompoundTag litematic(){
        var t=new CompoundTag();t.putInt("Version",6);t.putInt("MinecraftDataVersion",SharedConstants.WORLD_VERSION);
        var regions=new CompoundTag();
        regions.put("a",region(0,new String[]{"minecraft:stone",UNKNOWN,"minecraft:air"},3,0|(1L<<2)|(2L<<4)));
        // Air and a known solid from other regions cannot override the protected target.
        regions.put("b",region(1,new String[]{"minecraft:oak_planks"},1,0));
        regions.put("c",region(1,new String[]{"minecraft:air"},1,0));
        t.put("Regions",regions);return t;
    }
    private static CompoundTag structure(){
        var t=new CompoundTag();t.putInt("DataVersion",SharedConstants.WORLD_VERSION);t.put("size",vec(3,1,1));
        t.put("palette",palette("minecraft:stone",UNKNOWN,"minecraft:air"));var entries=new ListTag();
        for(int i=0;i<3;i++){var e=new CompoundTag();e.put("pos",vec(i,0,0));e.putInt("state",i);entries.add(e);}
        t.put("blocks",entries);return t;
    }
    private static CompoundTag sponge(int version){
        var t=new CompoundTag();t.putInt("Version",version);t.putInt("DataVersion",SharedConstants.WORLD_VERSION);
        t.putShort("Width",(short)3);t.putShort("Height",(short)1);t.putShort("Length",(short)1);
        var p=new CompoundTag();p.putInt("minecraft:stone",0);p.putInt(UNKNOWN,7);p.putInt("minecraft:air",9);
        var b=version==2?t:new CompoundTag();b.put("Palette",p);b.putByteArray(version==2?"BlockData":"Data",new byte[]{0,7,9});
        if(version==2)t.putInt("PaletteMax",12);else t.put("Blocks",b);return t;
    }
    private static void inspect(Path p)throws Exception{
        var full=SchemeImports.readAnchored(p,RealtyLimits.HARD,true);
        var catalog=SchemeImports.readAnchored(p,RealtyLimits.HARD,false);
        must(full.cells().size()==1&&full.cells().get(0).state().is(Blocks.STONE),"solid");
        must(full.protectedCells().size()==1&&full.protectedCells().get(0).state().toString().equals(UNKNOWN),"protected identity");
        must(full.airPositions().equals(List.of(new BlockPos(1,0,0))),"only explicit air");
        must(full.protectedCells().get(0).pos().equals(BlockPos.ZERO),"protected coordinate");
        must(catalog.airPositions().isEmpty()&&catalog.cells().equals(full.cells())&&catalog.protectedCells().equals(full.protectedCells()),"catalog filters air only");
        var cached=RealtyImportCache.read(p,RealtyLimits.HARD,false);
        must(cached.complete()&&cached.blueprint().protectedCells().equals(full.protectedCells()),"cache keeps protected geometry");
        var normal=RealtyImportCache.read(p,RealtyLimits.HARD,true).blueprint();
        must(normal.protectedCells().equals(full.protectedCells()),"selection");
        var knownOnly=new LitematicReader.Blueprint(full.name(),full.cells(),full.airPositions());
        must(RealtyQuote.catalogMaterials(knownOnly).equals(RealtyQuote.catalogMaterials(full)),"unknown never priced as a material");
        var hidden=full.visibleSolids(Set.of(RealtyMaterialIdentity.groupId(full.cells().get(0).state())),()->true);
        must(hidden.cells().isEmpty()&&hidden.protectedCells().equals(full.protectedCells()),"material filtering cannot reinstate or remove protected cells");
        var payload=RealtyGridTransfer.encode(full,RealtyLimits.HARD);
        var decoded=RealtyGridTransfer.decode(payload,full.name(),RealtyLimits.HARD);
        must(decoded.cells().equals(full.cells())&&decoded.airPositions().equals(full.airPositions())&&decoded.protectedCells().equals(full.protectedCells()),"server receives protected grid");
        var legacy=RealtyGridTransfer.decode(RealtyGridTransfer.encode(knownOnly,RealtyLimits.HARD),knownOnly.name(),RealtyLimits.HARD);
        must(legacy.cells().equals(knownOnly.cells())&&legacy.airPositions().equals(knownOnly.airPositions())&&legacy.protectedCells().isEmpty(),"wire for pure vanilla");
        var anchor=new BlockPos(-90,64,100);
        for(var source:List.of(full,decoded))for(int turns=0;turns<4;turns++)for(boolean mirror:new boolean[]{false,true}){
            var solids=RealtyPose.transform(source,anchor,turns,mirror);
            var air=RealtyPose.transformAir(source,anchor,turns,mirror);
            must(solids.size()==1&&!solids.get(0).pos().equals(anchor),"Normal/Replace never place protected position");
            must(air.size()==1&&!air.get(0).equals(anchor),"Full never clears protected position");
        }
        var rows=RealtyPlacementData.withUnknownRows(List.of(),decoded);
        must(rows.size()==1,"protected row visible");
        var row=rows.get(0);
        must(row.name().getString().equals(UNKNOWN)&&row.icon().isEmpty()&&row.total()==1&&row.missing()==0
                &&row.cents()==null&&row.hidden()&&!row.includesLabor()&&row.part()==RealtyPlacementData.MaterialPart.UNKNOWN,
                "protected row is explicitly non-billable");
        must(!RealtyMaterialsScreen.selectableMaterial(row.key())&&row.withHidden(false)==row,"unknown cannot be selected, restored or purchased");
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try{RealtyPlacementData.write(buf,row);var other=RealtyPlacementData.read(buf);
          must(other.part()==row.part()&&other.name().getString().equals(UNKNOWN)&&other.icon().isEmpty()&&other.cents()==null&&other.hidden()
                &&other.total()==1&&!other.includesLabor()&&buf.readableBytes()==0,"remote materials row identical");
        }finally{buf.release();}
    }
    private static void wireBad()throws Exception{
        var good=new LitematicReader.Cell(new BlockPos(-1,0,0),Blocks.STONE.defaultBlockState());
        var protectedCell=new LitematicReader.GridCell<>(BlockPos.ZERO,Identifier.tryParse(UNKNOWN));
        var duplicate=new LitematicReader.Blueprint("duplicates",List.of(good),List.of(BlockPos.ZERO),"",List.of(protectedCell));
        reject(()->RealtyGridTransfer.decode(RealtyGridTransfer.encode(duplicate,RealtyLimits.HARD),"x",RealtyLimits.HARD),"wire overlapping protected/air accepted");
        var sameSolid=new LitematicReader.Blueprint("duplicates",List.of(good),List.of(),"",List.of(new LitematicReader.GridCell<>(good.pos(),protectedCell.state())));
        reject(()->RealtyGridTransfer.decode(RealtyGridTransfer.encode(sameSolid,RealtyLimits.HARD),"x",RealtyLimits.HARD),"wire overlapping protected/solid accepted");
        // Valid but absent registry ID supplied as a concrete wire state. Server sanitizes it to protected, not to air.
        var raw=new ByteArrayOutputStream();
        try(var out=new DataOutputStream(new java.util.zip.GZIPOutputStream(raw))){
            out.writeInt(0x52475932);out.writeInt(2);out.writeInt(2);
            for(String id:List.of("minecraft:stone",UNKNOWN)){out.writeBoolean(false);out.writeByte(id.length());out.writeBytes(id);out.writeByte(0);}
            out.writeLong(LitematicReader.wirePosition(good.pos())<<16|1L);out.writeLong(LitematicReader.wirePosition(BlockPos.ZERO)<<16|2L);
        }
        var decoded=RealtyGridTransfer.decode(raw.toByteArray(),"wire",RealtyLimits.HARD);
        must(decoded.cells().equals(List.of(good))&&decoded.protectedCells().equals(List.of(protectedCell))&&decoded.airPositions().isEmpty(),"server registry mismatch is protected");
    }
    public static void main(String[] args)throws Exception{
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);BuiltInRegistries.bootStrap();
        var dir=Files.createTempDirectory("eco-protected-import-");var l=dir.resolve("protected.litematic");var n=dir.resolve("protected.nbt");var s=dir.resolve("protected.schem");
        try{
            write(litematic(),l);inspect(l);write(structure(),n);inspect(n);for(int v:new int[]{2,3}){write(sponge(v),s);inspect(s);}
            var newer=litematic();newer.putInt("MinecraftDataVersion",SharedConstants.WORLD_VERSION+1);write(newer,l);
            reject(()->SchemeImports.read(l,RealtyLimits.HARD),"newer DataVersion admitted");
            newer.putString("MinecraftDataVersion","999999");write(newer,l);reject(()->SchemeImports.read(l,RealtyLimits.HARD),"malformed DataVersion admitted");
            newer.putInt("MinecraftDataVersion",-1);write(newer,l);reject(()->SchemeImports.read(l,RealtyLimits.HARD),"negative DataVersion admitted");
            var invalid=structure();invalid.put("palette",palette("minecraft:stone","bad name:invalid","minecraft:air"));write(invalid,n);
            reject(()->SchemeImports.read(n,RealtyLimits.HARD),"malformed ID silently accepted");
            var onlyUnknown=structure();onlyUnknown.put("palette",palette(UNKNOWN,UNKNOWN,"minecraft:air"));write(onlyUnknown,n);
            reject(()->SchemeImports.read(n,RealtyLimits.HARD),"empty placeable grid accepted");
            wireBad();
            System.out.println("PASS: "+checks+" checks; Litematic/Sponge v2/v3/structure, catalogue, normal/replace/full, server wire, materials and strict bounds.");
        }finally{Files.deleteIfExists(l);Files.deleteIfExists(n);Files.deleteIfExists(s);Files.deleteIfExists(dir);}
    }
}