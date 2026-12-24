package com.sss.cryptoeconomy.realty;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.Bootstrap;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

public final class RealtyCatalogueAuthorTest {
    static int checks;
    static void ok(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
    public static void main(String[] args)throws Exception{
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);BuiltInRegistries.bootStrap();
        var author="Creator_01";
        var litematic=new CompoundTag();litematic.putInt("Version",6);litematic.put("Metadata",metadata(author));
        var region=new CompoundTag();region.put("Position",coord(0,0,0));region.put("Size",coord(1,1,1));region.put("BlockStatePalette",palette());region.putLongArray("BlockStates",new long[]{0});var regions=new CompoundTag();regions.put("One",region);litematic.put("Regions",regions);
        verify(".litematic",litematic,author);
        litematic.getCompoundOrEmpty("Metadata").remove("Author");verify(".litematic",litematic,"");
        var nbt=new CompoundTag();nbt.putInt("DataVersion",SharedConstants.WORLD_VERSION);nbt.putString("author",author);nbt.put("size",vec(1,1,1));nbt.put("palette",palette());var bubbles=new ListTag();var cell=new CompoundTag();cell.put("pos",vec(0,0,0));cell.putInt("state",0);bubbles.add(cell);nbt.put("blocks",bubbles);
        verify(".nbt",nbt,author);nbt.putInt("author",53);verify(".nbt",nbt,"");
        for(int version=2;version<=3;version++){
            var sponge=new CompoundTag();sponge.putInt("Version",version);sponge.putInt("DataVersion",SharedConstants.WORLD_VERSION);dims(sponge);sponge.put("Metadata",metadata(author));
            var data=version==2?sponge:new CompoundTag();var p=new CompoundTag();p.putInt("minecraft:stone",0);data.put("Palette",p);data.putByteArray(version==2?"BlockData":"Data",new byte[]{0});if(version==3)sponge.put("Blocks",data);
            var container=new CompoundTag();if(version==3)container.put("Schematic",sponge);else container=sponge;
            verify(".schem",container,author);
            if(version==2){var wrapped=new CompoundTag();wrapped.put("Schematic",sponge);verify(".schem",wrapped,author);}
            sponge.getCompoundOrEmpty("Metadata").putString("Author"," ");verify(".schem",container,"");
        }
        var classic=new CompoundTag();dims(classic);classic.putString("Materials","Alpha");classic.putByteArray("Blocks",new byte[]{1});classic.putByteArray("Data",new byte[]{0});classic.putString("Author",author);
        verify(".schematic",classic,author);classic.putString("author","Other");verify(".schematic",classic,"");classic.remove("Author");classic.remove("author");verify(".schematic",classic,"");
        for(var bad:List.of(""," ","\u00a0","x\nspoof","x\u00a7c","x\u202eabc","x\u2028line","x".repeat(97))){ok(SchematicAuthor.sanitize(bad).isEmpty(),"reject bad metadata");ok(RealtyTooltip.catalogueAuthor(bad)==null,"no placeholder author row");}
        ok(SchematicAuthor.sanitize("  \u0410\u0432\u0442\u043e\u0440  ").equals("\u0410\u0432\u0442\u043e\u0440"),"Unicode literal trimmed");
        ok(SchematicAuthor.sanitize("x".repeat(96)).length()==96,"bounded valid maximum");
        ok(RealtyTooltip.catalogueAuthor(author)!=null,"valid literal author row");
        var c=new ClassNode();try(var in=RealtyCatalogueAuthorTest.class.getResourceAsStream("/com/sss/cryptoeconomy/realty/RealtyCatalogScreen.class")){new ClassReader(in).accept(c,0);}
        ok(c.methods.stream().filter(m->m.name.equals("drawCardTooltip")).anyMatch(m->{for(var i:m.instructions)if(i instanceof MethodInsnNode v&&v.name.equals("catalogueAuthor"))return true;return false;}),"actual catalog hover uses author row");
        System.out.println("Catalogue author metadata PASS: "+checks+" import/cache/summary/tooltip/sanitization checks.");
    }
    static void verify(String ext,CompoundTag root,String expected)throws Exception{
        Path file=Files.createTempFile("eco-author-",ext);
        try{
            NbtIo.writeCompressed(root,file);
            var catalog=RealtyImportCache.read(file,RealtyLimits.DEFAULT,false);
            var selected=RealtyImportCache.read(file,RealtyLimits.DEFAULT,true);
            ok(catalog.blueprint().author().equals(expected)&&selected.blueprint().author().equals(expected),ext+" cache + selected author");
            ok(catalog.blueprint().cells().size()==1&&selected.blueprint().cells().size()==1,ext+" same geometry");
            var summaryClass=Class.forName(RealtyCatalogScreen.class.getName()+"$Summary");
            var read=summaryClass.getDeclaredMethod("read",Path.class,summaryClass);read.setAccessible(true);
            var summary=read.invoke(null,file,null);var author=summaryClass.getDeclaredMethod("author");author.setAccessible(true);
            ok(expected.equals(author.invoke(summary)),ext+" actual catalogue summary");
        }finally{Files.deleteIfExists(file);}
    }
    static CompoundTag metadata(String author){var t=new CompoundTag();t.putString("Name","test schematic");t.putString("Author",author);return t;}
    static CompoundTag coord(int x,int y,int z){var t=new CompoundTag();t.putInt("x",x);t.putInt("y",y);t.putInt("z",z);return t;}
    static ListTag vec(int x,int y,int z){var list=new ListTag();list.add(IntTag.valueOf(x));list.add(IntTag.valueOf(y));list.add(IntTag.valueOf(z));return list;}
    static ListTag palette(){var list=new ListTag();for(var id:List.of("minecraft:stone","minecraft:air")){var t=new CompoundTag();t.putString("Name",id);list.add(t);}return list;}
    static void dims(CompoundTag t){t.putShort("Width",(short)1);t.putShort("Height",(short)1);t.putShort("Length",(short)1);}
}
