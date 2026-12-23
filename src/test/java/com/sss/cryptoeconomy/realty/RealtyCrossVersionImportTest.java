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

/** Cross-version tests against the native 1.21.1 block registry. Optional paths are read-only real fixtures. */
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
    public static void main(String[] args)throws Exception {
        PortRealtyBootstrap.prepare(); SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);BuiltInRegistries.bootStrap();
        var palette=new ListTag();palette.add(state("minecraft:grass"));var stair=state("minecraft:oak_stairs");var props=new CompoundTag();props.putString("facing","west");stair.put("Properties",props);palette.add(stair);
        Path l=Files.createTempFile("eco-1201-",".litematic"), n=Files.createTempFile("eco-1201-",".nbt"), s=Files.createTempFile("eco-1201-",".schem");
        try {
            var region=new CompoundTag();region.put("Position",point(0,0,0));region.put("Size",point(2,1,1));region.put("BlockStatePalette",palette);region.putLongArray("BlockStates",new long[]{4L});
            var regions=new CompoundTag();regions.put("Test",region);var lite=new CompoundTag();lite.putInt("Version",6);lite.putInt("MinecraftDataVersion",V1201);lite.put("Regions",regions);testFile(l,lite);
            var root=new CompoundTag();root.putInt("DataVersion",V1201);root.put("size",vec(2,1,1));root.put("palette",palette);var blocks=new ListTag();for(int i=0;i<2;i++){var cell=new CompoundTag();cell.putInt("state",i);cell.put("pos",vec(i,0,0));blocks.add(cell);}root.put("blocks",blocks);testFile(n,root);
            var sponge=new CompoundTag();sponge.putInt("Version",2);sponge.putInt("DataVersion",V1201);sponge.putShort("Width",(short)2);sponge.putShort("Height",(short)1);sponge.putShort("Length",(short)1);var sp=new CompoundTag();sp.putInt("minecraft:grass",0);sp.putInt("minecraft:oak_stairs[facing=west]",1);sponge.put("Palette",sp);sponge.putInt("PaletteMax",2);sponge.putByteArray("BlockData",new byte[]{0,1});testFile(s,sponge);
            // Such files are not treated as air or as another vanilla block.
            try{LitematicReader.blockState(state("unknown:missing"),V1201);throw new AssertionError("Unknown mod id imported");}catch(SchemeImports.ImportIssue expected){must(expected.getMessage().contains("Unknown schematic block"),"Unknown remains explicit");}
        } finally {Files.deleteIfExists(l);Files.deleteIfExists(n);Files.deleteIfExists(s);}
        for(String arg:args){var file=Path.of(arg);if(arg.endsWith(".litematic")){var root=LitematicReader.readNbt(file,RealtyLimits.HARD,false);var regions=root.getCompound("Regions");long volume=0;for(String key:regions.getAllKeys()){var size=regions.getCompound(key).getCompound("Size");volume+=Math.abs((long)size.getInt("x")*size.getInt("y")*size.getInt("z"));}System.out.println("Actual data version="+root.getInt("MinecraftDataVersion")+", version="+root.getInt("Version")+", grid volume="+volume); } try {SchemeImports.readForCatalog(file,RealtyLimits.DEFAULT);}catch(LitematicReader.TooLarge limited){System.out.println("Default policy rejects actual file: "+limited.getMessage());} var full=SchemeImports.read(file,RealtyLimits.HARD);var cat=SchemeImports.readForCatalog(file,RealtyLimits.HARD);var anchored=SchemeImports.readAnchored(file,RealtyLimits.HARD,true);must(full.cells().size()>0&&full.cells().equals(cat.cells())&&anchored.cells().size()==full.cells().size(),"Actual schematic catalog/build agreement");System.out.println("Actual "+file.getFileName()+": "+full.cells().size()+" solids; "+full.airPositions().size()+" explicit air.");}
        System.out.println("Cross-version vanilla palette and real file checks passed.");
    }
}
