package com.sss.cryptoeconomy.realty;

import java.math.BigInteger;
import java.nio.file.Files;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Use a real 5m-slot import, then run the very same filters and material pricing as the placement panel. */
public final class RealtyLargeMaterialsViewTest {
    public static void main(String[] args) throws Exception {
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var path=Files.createTempFile("eco-large-material-view-",".litematic");
        try {
            var root=new CompoundTag();root.putInt("Version",6);root.putInt("MinecraftDataVersion",SharedConstants.WORLD_VERSION);
            var regions=new CompoundTag();var a=new CompoundTag();a.put("Position",point(0,0,0));
            a.put("Size",point(250,100,200));var palette=new ListTag();
            for(String id:new String[]{"air","stone","lava","dirt"}){
                var s=new CompoundTag();s.putString("Name","minecraft:"+id);palette.add(s);
            }
            var data=new long[5_000_000/32];java.util.Arrays.fill(data,0xe4e4e4e4e4e4e4e4L);
            a.put("BlockStatePalette",palette);a.putLongArray("BlockStates",data);regions.put("main",a);root.put("Regions",regions);
            NbtIo.writeCompressed(root,path);
            var src=LitematicReader.read(path);
            var stone=ResourceLocation.parse("minecraft:stone");var lava=ResourceLocation.parse("minecraft:lava");var dirt=ResourceLocation.parse("minecraft:dirt");
            check(src.cells().size()==3_750_000&&src.airPositions().size()==1_250_000,"fixture");
            var snapshot=RealtyPaletteRows.summarize(src);
            check(snapshot.size()==3&&snapshot.get(stone).count==1_250_000,"original palette");
            check(snapshot.get(stone).price((item,n)->item==Items.STONE?BigInteger.valueOf(n*3L):null)==3_750_000L,"bundle cost by count");
            check(snapshot.get(dirt).price((i,n)->null)==null,"unknown price not free");
            check(snapshot.get(lava).price((i,n)->BigInteger.valueOf(i==Items.LAVA_BUCKET?832:768))==80_000_000L,
                    "1,250,000 real packed lava cells at current net bucket price");
            check(snapshot.get(lava).price((i,n)->i==Items.LAVA_BUCKET?null:BigInteger.TEN)==null,"missing bucket price not free");
            var trimmed=src.visibleSolids(Set.of(stone,dirt),()->true);
            check(trimmed!=src&&trimmed.cells().size()==1_250_000&&trimmed.airPositions().isEmpty(),"hidden solids do not become clear targets");
            check(trimmed.cells().get(0).pos().equals(new BlockPos(2,0,0))&&trimmed.cells().get(trimmed.cells().size()-1).pos().equals(new BlockPos(248,99,199)),"packed order survives filter");
            check(src.airPositions().get(0).equals(BlockPos.ZERO)&&src.cells().size()==3_750_000,"original explicit air and volume unchanged");
            check(RealtyPaletteRows.summarize(trimmed).get(lava).count==1_250_000,"filtered palette counts");
            check(src.visibleSolids(Set.of(),()->true)==src,"empty filter no allocation");
            check(src.visibleSolids(Set.of(stone,lava,dirt),()->true).cells().isEmpty(),"hide everything");
            try{src.visibleSolids(Set.of(stone),()->false);throw new AssertionError("stale worker completed");}
            catch(java.util.concurrent.CancellationException expected){}
        } finally {Files.deleteIfExists(path);}
        System.out.println("5,000,000-cell placement palette: exact counts, unit prices, hidden solids, cancellation, preserved original air passed.");
    }
    private static CompoundTag point(int x,int y,int z){var t=new CompoundTag();t.putInt("x",x);t.putInt("y",y);t.putInt("z",z);return t;}
    private static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);}
}
