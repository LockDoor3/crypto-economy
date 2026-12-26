package com.sss.cryptoeconomy.realty;

import java.io.DataOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.*;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Moving liquids are inert gaps for new imports, and still valid historical accounting states. */
public final class RealtyNaturalFlowImportTest {
    private static void must(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    private static final List<String> IDS=List.of("stone","water","water","lava","lava","barrier","air","oak_slab","bubble_column");
    private static CompoundTag point(int x,int y,int z){var t=new CompoundTag();t.putInt("x",x);t.putInt("y",y);t.putInt("z",z);return t;}
    private static ListTag vec(int x,int y,int z){var t=new ListTag();t.add(IntTag.valueOf(x));t.add(IntTag.valueOf(y));t.add(IntTag.valueOf(z));return t;}
    private static String id(int i){return IDS.get(i).contains(":")?IDS.get(i):"minecraft:"+IDS.get(i);}
    private static String stateString(int i){return id(i)+switch(i){case 1,3->"[level=0]";case 2->"[level=7]";case 4->"[level=12]";case 7->"[type=bottom,waterlogged=true]";case 8->"[drag=true]";default->"";};}
    private static CompoundTag state(int i){
        var t=new CompoundTag();t.putString("Name",id(i));var props=new CompoundTag();
        switch(i){case 1,3->props.putString("level","0");case 2->props.putString("level","7");case 4->props.putString("level","12");
            case 7->{props.putString("type","bottom");props.putString("waterlogged","true");}case 8->props.putString("drag","true");}
        if(!props.isEmpty())t.put("Properties",props);return t;
    }
    private static ListTag palette(){var p=new ListTag();for(int i=0;i<IDS.size();i++)p.add(state(i));return p;}
    private static CompoundTag litematic(){
        var t=new CompoundTag();t.putInt("Version",6);t.putInt("SubVersion",1);t.putInt("MinecraftDataVersion",SharedConstants.WORLD_VERSION);
        var r=new CompoundTag();r.put("Position",point(0,0,0));r.put("Size",point(IDS.size(),1,1));r.put("BlockStatePalette",palette());
        long words=0;for(int i=0;i<IDS.size();i++)words|=(long)i<<(4*i);r.putLongArray("BlockStates",new long[]{words});
        var regions=new CompoundTag();regions.put("main",r);
        // An overlapping explicit AIR cell must not turn omitted moving fluid into demolition work.
        var overlap=new CompoundTag();overlap.put("Position",point(2,0,0));overlap.put("Size",point(1,1,1));var air=new ListTag();air.add(state(6));overlap.put("BlockStatePalette",air);overlap.putLongArray("BlockStates",new long[]{0});regions.put("overlap",overlap);
        t.put("Regions",regions);return t;
    }
    private static CompoundTag nbt(){
        var t=new CompoundTag();t.putInt("DataVersion",SharedConstants.WORLD_VERSION);t.put("size",vec(IDS.size(),1,1));t.put("palette",palette());
        var blocks=new ListTag();for(int i=0;i<IDS.size();i++){var c=new CompoundTag();c.put("pos",vec(i,0,0));c.putInt("state",i);blocks.add(c);}t.put("blocks",blocks);return t;
    }
    private static void dims(CompoundTag t,int n){t.putShort("Width",(short)n);t.putShort("Height",(short)1);t.putShort("Length",(short)1);}
    private static CompoundTag sponge(){
        var t=new CompoundTag();t.putInt("Version",2);t.putInt("DataVersion",SharedConstants.WORLD_VERSION);dims(t,IDS.size());
        var p=new CompoundTag();byte[] data=new byte[IDS.size()];for(int i=0;i<data.length;i++){p.putInt(stateString(i),i);data[i]=(byte)i;}
        t.put("Palette",p);t.putInt("PaletteMax",data.length);t.putByteArray("BlockData",data);return t;
    }
    private static CompoundTag classic(){
        var t=new CompoundTag();t.putString("Materials","Alpha");dims(t,7);
        t.putByteArray("Blocks",new byte[]{1,9,8,11,10,(byte)166,0});t.putByteArray("Data",new byte[]{0,0,7,0,12,0,0});return t;
    }
    private static void write(Path file,CompoundTag tag,boolean raw)throws IOException{
        if(raw){try(var out=new DataOutputStream(Files.newOutputStream(file))){NbtIo.write(tag,out);}}
        else NbtIo.writeCompressed(tag,file);
    }
    private static void verify(Path p,boolean legacy)throws Exception{
        var bp=SchemeImports.read(p,RealtyLimits.DEFAULT);int count=legacy?3:5;
        must(bp.cells().size()==count,"only source/ordinary blocks remain: "+p+" "+bp.cells());
        must(bp.airPositions().equals(List.of(new BlockPos(6,0,0))),"only explicit air clears: "+p+" "+bp.airPositions());
        var map=new HashMap<Integer,net.minecraft.world.level.block.state.BlockState>();for(var c:bp.cells())map.put(c.pos().getX(),c.state());
        must(map.get(0).is(Blocks.STONE)&&map.get(1)==Blocks.WATER.defaultBlockState()&&map.get(3)==Blocks.LAVA.defaultBlockState(),"exact source identity");
        must(!map.containsKey(2)&&!map.containsKey(4)&&!map.containsKey(5),"flow and barrier not placed");
        if(!legacy)must(map.get(7).is(Blocks.OAK_SLAB)&&map.get(7).getValue(BlockStateProperties.WATERLOGGED)&&map.get(8)==Blocks.WATER.defaultBlockState(),"waterlogged intact and bubble converted to source");
        var catalog=SchemeImports.readForCatalog(p,RealtyLimits.DEFAULT);
        must(catalog.cells().equals(bp.cells())&&catalog.airPositions().isEmpty(),"catalog same solids");
        var anchored=SchemeImports.readAnchored(p,RealtyLimits.DEFAULT,true);
        var cached=RealtyImportCache.read(p,RealtyLimits.DEFAULT,false);var selected=RealtyImportCache.read(p,RealtyLimits.DEFAULT,true);
        must(anchored.cells().equals(selected.blueprint().cells())&&anchored.airPositions().equals(selected.blueprint().airPositions()),"cache selection matches direct");
        var bill=RealtyQuote.catalogMaterials(bp);
        must(bill.equals(cached.materials())&&bill.equals(selected.materials())&&bill.lavaCells()==1&&bill.items().get(Items.STONE)==1&&!bill.hasItemlessBlock(),"catalog prices: one lava source, no tech");
        must(bill.items().size()==(legacy?1:2),"only legitimate item rows");
        var groups=RealtyPaletteRows.summarize(bp);
        must(groups.size()==(legacy?3:4)&&!groups.containsKey(ResourceLocation.parse("minecraft:barrier")),"materials exclude technical and moving liquids");
        must(groups.get(ResourceLocation.parse("minecraft:water")).count==(legacy?1:2)&&groups.get(ResourceLocation.parse("minecraft:lava")).count==1,"only sources counted in materials");
        var q=RealtyQuote.calculateQuote(bp.cells(),10L,(item,n)->BigInteger.valueOf((item==Items.LAVA_BUCKET?832:item==Items.BUCKET?768:16)*n));
        must(q.blocks()==count&&q.labor()==10L*count&&q.materials()==(legacy?80:96),"only real placements charged, exact source price");
        var wire=RealtyGridTransfer.decode(RealtyGridTransfer.encode(bp,RealtyLimits.DEFAULT),bp.name(),RealtyLimits.DEFAULT);
        must(wire.cells().equals(bp.cells())&&wire.airPositions().equals(bp.airPositions()),"server grid keeps same placement and protected cells");
        System.out.println("PASS "+p.getFileName()+": "+count+" placements/1 air/"+0+" protected; materials and wire equal.");
    }
    public static void main(String[] args)throws Exception{
        PortRealtyBootstrap.prepare();SharedConstants.tryDetectVersion();var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);BuiltInRegistries.bootStrap();
        for(var block:List.of(Blocks.WATER,Blocks.LAVA,Blocks.BUBBLE_COLUMN,Blocks.OAK_SLAB,Blocks.STONE,Blocks.AIR,Blocks.KELP,Blocks.KELP_PLANT,Blocks.SEAGRASS,Blocks.TALL_SEAGRASS))
            for(var st:block.getStateDefinition().getPossibleStates())st.initCache();
        var dir=Files.createTempDirectory("eco-natural-flow-");
        try{
            for(var name:List.of("gzip.litematic","raw.litematic","gzip.nbt","raw.nbt","sponge.schem","classic.schematic")){
                var p=dir.resolve(name);boolean legacy=name.endsWith(".schematic");
                write(p,name.endsWith(".litematic")?litematic():name.endsWith(".nbt")?nbt():legacy?classic():sponge(),name.startsWith("raw"));
                verify(p,legacy);
            }
            var tooNew=litematic();tooNew.putInt("MinecraftDataVersion",SharedConstants.WORLD_VERSION+1);
            var rejected=dir.resolve("future.litematic");write(rejected,tooNew,true);
            boolean futureBlocked=false;try{SchemeImports.read(rejected,RealtyLimits.DEFAULT);}catch(IOException expected){futureBlocked=true;}
            must(futureBlocked,"newer litematic version must be rejected");
            var stone=Blocks.STONE.defaultBlockState();var w=Blocks.WATER.defaultBlockState();var l=Blocks.LAVA.defaultBlockState();
            // The common sorter and sliced large preflight use exactly these stages.
            for(var plant:List.of(Blocks.KELP,Blocks.KELP_PLANT,Blocks.SEAGRASS,Blocks.TALL_SEAGRASS)){
                var aquatic=plant.defaultBlockState();
                must(RealtyBuild.placementStage(stone)<RealtyBuild.placementStage(w)&&RealtyBuild.placementStage(w)<RealtyBuild.placementStage(aquatic),"dry then source then native aquatic plant");
                must(RealtyBuild.quotedPlacementBefore(w,aquatic,false).isAir(),"aquatic plant retains the established water");
                must(RealtyBuild.quotedPlacementBefore(w,aquatic,true)==w,"block entity at a source remains protected");
            }
            int railStates=0;
            for(var rail:List.of(Blocks.RAIL,Blocks.POWERED_RAIL,Blocks.DETECTOR_RAIL,Blocks.ACTIVATOR_RAIL)){
                for(var state:rail.getStateDefinition().getPossibleStates()){
                    var shape=((BaseRailBlock)rail).getShapeProperty();var target=RealtyRailPlacement.initialState(state);
                    must(RealtyRailPlacement.vanilla(state)&&target.getBlock()==rail&&target.getValue(shape)==state.getValue(shape),"exact rail shape/identity");
                    must(RealtyAttachmentSupport.direction(state)==net.minecraft.core.Direction.DOWN,"floor checked");
                    boolean ascent=state.getValue(shape).getName().startsWith("ascending_");
                    must((RealtyAttachmentSupport.secondDirection(state)!=null)==ascent,"ascending side support checked");
                    must(RealtyBuild.placementStage(stone)<RealtyBuild.placementStage(state)&&RealtyBuild.placementStage(state)<RealtyBuild.placementStage(w),"rails before source");
                    if(state.hasProperty(BlockStateProperties.POWERED))must(!target.getValue(BlockStateProperties.POWERED),"redstone recomputed from actual world");
                    railStates++;
                }
            }
            System.out.println("PASS "+railStates+" native rail shapes/signal/water combinations, four aquatic placement phases.");
            for(var bubble:Blocks.BUBBLE_COLUMN.getStateDefinition().getPossibleStates()){
                must(RealtyBuild.waterSource(bubble)&&!RealtyBuild.looseFlow(bubble),"both drag states are sources, not flowing water");
                must(RealtyBuild.placementMatches(w,bubble)&&RealtyBuild.placementMatches(bubble,w),"source and bubble match in both directions");
                must(!RealtyBuild.placementMatches(w.setValue(LiquidBlock.LEVEL,1),bubble),"not equivalent to moving water");
                must(RealtyBuild.quotedPlacementBefore(bubble,stone,false)==bubble,"source removal still requires consent");
                must(RealtyBuild.paidPlacementVisible(w,bubble,false),"vanilla bubble update retains paid water");
            }
            for(var liquid:List.of(w,l))for(int level=0;level<=15;level++){
                var state=liquid.setValue(LiquidBlock.LEVEL,level);
                must(RealtyTechnicalBlocks.omitImportedOutput(state)==(level>0),"all levels; only moving omitted");
                must(!RealtyTechnicalBlocks.unsupportedOutput(state),"old frozen flows remain valid");
                var older=new LitematicReader.Blueprint("old-client",List.of(new LitematicReader.Cell(BlockPos.ZERO,stone),new LitematicReader.Cell(new BlockPos(1,0,0),state)),List.of(new BlockPos(2,0,0)));
                var decoded=RealtyGridTransfer.decode(RealtyGridTransfer.encode(older,RealtyLimits.DEFAULT),"old-client",RealtyLimits.DEFAULT);
                must(decoded.cells().size()==(level==0?2:1)&&decoded.airPositions().equals(older.airPositions()),"older/malicious flow upload omitted, not clear");
            }
            var tech=new LitematicReader.Blueprint("tech",List.of(new LitematicReader.Cell(BlockPos.ZERO,stone),new LitematicReader.Cell(new BlockPos(1,0,0),Blocks.BARRIER.defaultBlockState())));
            try{RealtyGridTransfer.decode(RealtyGridTransfer.encode(tech,RealtyLimits.DEFAULT),"tech",RealtyLimits.DEFAULT);throw new AssertionError("technical injection accepted");}catch(IOException expected){}
            for(String arg:args){
                var p=Path.of(arg);var bp=SchemeImports.read(p,RealtyLimits.HARD);var catalog=RealtyImportCache.read(p,RealtyLimits.HARD,false);var selected=RealtyImportCache.read(p,RealtyLimits.HARD,true);
                int[] counts=new int[3];bp.visitMaterialCounts((state,n)->{must(!RealtyTechnicalBlocks.omitImportedOutput(state),"no moving/technical target in real file");if(state.is(Blocks.WATER))counts[0]+=n;else if(state.is(Blocks.LAVA))counts[1]+=n;else if(state.hasProperty(BlockStateProperties.WATERLOGGED)&&state.getValue(BlockStateProperties.WATERLOGGED))counts[2]+=n;});
                must(catalog.blueprint().cells().equals(selected.blueprint().cells())&&catalog.materials().equals(selected.materials()),"actual cache parity");
                System.out.printf("PASS actual %s: %d placements, %d air, %d water sources, %d lava sources, %d waterlogged; no moving/technical.%n",p.getFileName(),bp.cells().size(),bp.airPositions().size(),counts[0],counts[1],counts[2]);
            }
        }finally{try(var files=Files.list(dir)){for(Path p:files.toList())Files.deleteIfExists(p);}Files.delete(dir);}
        System.out.println("PASS all formats, cache, overlap, wire, pricing, 32 fluid levels; old checkpoint output validity untouched.");
    }
}
