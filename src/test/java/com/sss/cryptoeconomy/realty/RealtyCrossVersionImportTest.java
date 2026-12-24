package com.sss.cryptoeconomy.realty;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.core.Direction;

/** Cross-version tests against the native 26.3 block registry. Optional paths are read-only real fixtures. */
public final class RealtyCrossVersionImportTest {
    private static final int V1201 = 3465;
    private static void must(boolean condition, String reason) { if (!condition) throw new AssertionError(reason); }
    private static CompoundTag point(int x,int y,int z){ var tag=new CompoundTag();tag.putInt("x",x);tag.putInt("y",y);tag.putInt("z",z);return tag; }
    private static ListTag vec(int x,int y,int z){ var tag=new ListTag();tag.add(IntTag.valueOf(x));tag.add(IntTag.valueOf(y));tag.add(IntTag.valueOf(z));return tag; }
    private static CompoundTag state(String id){ var tag=new CompoundTag();tag.putString("Name",id);return tag; }
    private static void testFile(Path path, CompoundTag root)throws Exception {
        NbtIo.writeCompressed(root,path);
        var full=SchemeImports.read(path,RealtyLimits.DEFAULT);
        must(full.cells().size()==2,"Two blocks retained in "+path.getFileName());
        must(full.cells().get(0).state().is(Blocks.SHORT_GRASS),"Old grass becomes short grass");
        var stair=full.cells().get(1).state();
        must(stair.is(Blocks.OAK_STAIRS) && stair.getValue(BlockStateProperties.HORIZONTAL_FACING)==Direction.WEST,"Original stair facing preserved");
        must(SchemeImports.readForCatalog(path,RealtyLimits.DEFAULT).cells().equals(full.cells()),"Catalog matches actual build");
    }
    private static void mixedAndVersionMatrix(Path l,Path n,Path s)throws Exception {
        var ids=List.of("minecraft:stone","absent_test:removed_block","minecraft:air");
        var palette=new ListTag();ids.forEach(id->palette.add(state(id)));
        var region=new CompoundTag();region.put("Position",point(0,0,0));region.put("Size",point(3,1,1));region.put("BlockStatePalette",palette);region.putLongArray("BlockStates",new long[]{36L});
        var regions=new CompoundTag();regions.put("Test",region);
        var overlap=new CompoundTag();overlap.put("Position",point(1,0,0));overlap.put("Size",point(1,1,1));overlap.put("BlockStatePalette",palette);overlap.putLongArray("BlockStates",new long[]{2L});regions.put("Overlap",overlap);
        var lite=new CompoundTag();lite.putInt("Version",7);lite.putInt("SubVersion",1);lite.put("Regions",regions);
        var structure=new CompoundTag();structure.put("size",vec(3,1,1));structure.put("palette",palette);var blocks=new ListTag();for(int i=0;i<3;i++){var cell=new CompoundTag();cell.putInt("state",i);cell.put("pos",vec(i,0,0));blocks.add(cell);}structure.put("blocks",blocks);
        var sponge=new CompoundTag();sponge.putInt("Version",3);sponge.putShort("Width",(short)3);sponge.putShort("Height",(short)1);sponge.putShort("Length",(short)1);var sp=new CompoundTag();for(int i=0;i<3;i++)sp.putInt(ids.get(i),i);var data=new CompoundTag();data.put("Palette",sp);data.putByteArray("Data",new byte[]{0,1,2});sponge.put("Blocks",data);
        int[] versions={3465,3578,3698,3700,3837,3839,3953,3955,4080,4082,4189,4325,4435,4438,4440,4554,4556,4671,4786,4790,4903,5023};
        for(int version:versions){
            if(version==5023){
                // Current vanilla and Litematica write lower-case id/properties, not historical Name/Properties.
                var modern=new ListTag();modern.add(net.minecraft.nbt.NbtUtils.writeBlockState(Blocks.STONE.defaultBlockState()));
                var unavailable=new CompoundTag();unavailable.putString("id",ids.get(1));modern.add(unavailable);
                modern.add(net.minecraft.nbt.NbtUtils.writeBlockState(Blocks.AIR.defaultBlockState()));
                region.put("BlockStatePalette",modern);overlap.put("BlockStatePalette",modern);structure.put("palette",modern);
                var stairs=Blocks.OAK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.WEST);
                must(LitematicReader.blockState(net.minecraft.nbt.NbtUtils.writeBlockState(stairs),version)==stairs,"Current lowercase properties survive");
                must(LitematicReader.frozenBlockState(net.minecraft.nbt.NbtUtils.writeBlockState(stairs))==stairs,"Exact new saved plan state");
                try{LitematicReader.frozenBlockState(unavailable);throw new AssertionError("Unknown paid plan state became air");}catch(java.io.IOException expected){}
            }
            lite.putInt("MinecraftDataVersion",version);structure.putInt("DataVersion",version);sponge.putInt("DataVersion",version);
            NbtIo.writeCompressed(lite,l);NbtIo.writeCompressed(structure,n);NbtIo.writeCompressed(sponge,s);
            for(Path file:List.of(l,n,s)){
                var bp=SchemeImports.read(file,RealtyLimits.DEFAULT);
                must(bp.cells().size()==1&&bp.cells().get(0).state().is(Blocks.STONE),"Known block: "+version+"/"+file);
                must(bp.protectedCells().size()==1&&bp.protectedCells().get(0).pos().getX()==1,"Protected missing cell");
                must(bp.airPositions().size()==1&&bp.airPositions().get(0).getX()==2,"Only true air is clearable");
                var wire=RealtyGridTransfer.decode(RealtyGridTransfer.encode(bp,RealtyLimits.DEFAULT),"Test",RealtyLimits.DEFAULT);
                must(wire.cells().equals(bp.cells())&&wire.airPositions().equals(bp.airPositions())&&wire.protectedCells().equals(bp.protectedCells()),"Protected grid survives native wire");
                var rows=RealtyPlacementData.withUnknownRows(List.of(),wire);must(rows.size()==1&&rows.get(0).part()==RealtyPlacementData.MaterialPart.UNKNOWN&&rows.get(0).cents()==null&&rows.get(0).hidden()&&rows.get(0).withHidden(false).hidden()&&rows.get(0).total()==1,"Unpriced protected material row");
            }
        }
        lite.putInt("MinecraftDataVersion",5024);structure.putInt("DataVersion",5024);sponge.putInt("DataVersion",5024);
        NbtIo.writeCompressed(lite,l);NbtIo.writeCompressed(structure,n);NbtIo.writeCompressed(sponge,s);
        for(Path file:List.of(l,n,s))try{SchemeImports.read(file,RealtyLimits.DEFAULT);throw new AssertionError("Future format accepted");}catch(SchemeImports.ImportIssue e){must(e.diagnosticCode.equals("newer_data_version"),"Future version rejected explicitly");}
        System.out.println("22 data versions x 3 formats; unavailable cells, full-replace air, wire and material rows checked.");
    }
    public static void main(String[] args)throws Exception {
        if(net.neoforged.fml.loading.FMLLoader.getCurrentOrNull()==null){
            PortRealtyBootstrap.prepare();SharedConstants.tryDetectVersion();
            var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);BuiltInRegistries.bootStrap();
        }
        var palette=new ListTag();palette.add(state("minecraft:grass"));var stair=state("minecraft:oak_stairs");var props=new CompoundTag();props.putString("facing","west");stair.put("Properties",props);palette.add(stair);
        Path l=Files.createTempFile("eco-1201-",".litematic"), n=Files.createTempFile("eco-1201-",".nbt"), s=Files.createTempFile("eco-1201-",".schem");
        try {
            var region=new CompoundTag();region.put("Position",point(0,0,0));region.put("Size",point(2,1,1));region.put("BlockStatePalette",palette);region.putLongArray("BlockStates",new long[]{4L});
            var regions=new CompoundTag();regions.put("Test",region);var lite=new CompoundTag();lite.putInt("Version",6);lite.putInt("MinecraftDataVersion",V1201);lite.put("Regions",regions);testFile(l,lite);
            var root=new CompoundTag();root.putInt("DataVersion",V1201);root.put("size",vec(2,1,1));root.put("palette",palette);var blocks=new ListTag();for(int i=0;i<2;i++){var cell=new CompoundTag();cell.putInt("state",i);cell.put("pos",vec(i,0,0));blocks.add(cell);}root.put("blocks",blocks);testFile(n,root);
            var sponge=new CompoundTag();sponge.putInt("Version",2);sponge.putInt("DataVersion",V1201);sponge.putShort("Width",(short)2);sponge.putShort("Height",(short)1);sponge.putShort("Length",(short)1);var sp=new CompoundTag();sp.putInt("minecraft:grass",0);sp.putInt("minecraft:oak_stairs[facing=west]",1);sponge.put("Palette",sp);sponge.putInt("PaletteMax",2);sponge.putByteArray("BlockData",new byte[]{0,1});testFile(s,sponge);
            // Such files are not treated as air or as another vanilla block.
            try{LitematicReader.blockState(state("unknown:missing"),V1201);throw new AssertionError("Unknown mod id imported");}catch(SchemeImports.ImportIssue expected){must(expected.getMessage().contains("Unknown schematic block"),"Unknown remains explicit");}
            mixedAndVersionMatrix(l,n,s);
        } finally {Files.deleteIfExists(l);Files.deleteIfExists(n);Files.deleteIfExists(s);}
        for(String arg:args){var file=Path.of(arg);if(arg.endsWith(".litematic")){var root=LitematicReader.readNbt(file,RealtyLimits.HARD,false);var regions=root.getCompoundOrEmpty("Regions");long volume=0;for(String key:regions.keySet()){var size=regions.getCompoundOrEmpty(key).getCompoundOrEmpty("Size");volume+=Math.abs((long)size.getIntOr("x",0)*size.getIntOr("y",0)*size.getIntOr("z",0));}System.out.println("Actual data version="+root.getIntOr("MinecraftDataVersion",0)+", version="+root.getIntOr("Version",0)+", grid volume="+volume); } try {SchemeImports.readForCatalog(file,RealtyLimits.DEFAULT);}catch(LitematicReader.TooLarge limited){System.out.println("Default policy rejects actual file: "+limited.getMessage());} var full=SchemeImports.read(file,RealtyLimits.HARD);var cat=SchemeImports.readForCatalog(file,RealtyLimits.HARD);var anchored=SchemeImports.readAnchored(file,RealtyLimits.HARD,true);must(full.cells().size()>0&&full.cells().equals(cat.cells())&&anchored.cells().size()==full.cells().size(),"Actual schematic catalog/build agreement");System.out.println("Actual "+file.getFileName()+": "+full.cells().size()+" solids; "+full.airPositions().size()+" explicit air.");}
        System.out.println("Cross-version vanilla palette and real file checks passed.");
    }
}
