package com.sss.cryptoeconomy.realty;

import java.math.BigInteger;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;

/** Large-tariff integration: a real .litematic, the same counted cells and quote functions as Buy. */
public final class RealtyLargePaceQuoteTest {
    public static void main(String[] args) throws Exception {
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        var bootstrapped=Bootstrap.class.getDeclaredField("isBootstrapped");
        bootstrapped.setAccessible(true); bootstrapped.setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var file=Files.createTempFile("realty-million-tariff-", ".litematic");
        try {
            for(int occupied : new int[]{999_999,1_000_000}) {
                var root=new CompoundTag(); root.putInt("Version",6);
                root.putInt("MinecraftDataVersion",SharedConstants.WORLD_VERSION);
                var metadata=new CompoundTag(); metadata.putString("Name","Tariff");
                metadata.putInt("TotalBlocks",1); root.put("Metadata",metadata);
                var region=new CompoundTag(); var size=new CompoundTag();
                size.putInt("x",100); size.putInt("y",100); size.putInt("z",100);
                var pos=new CompoundTag(); pos.putInt("x",0); pos.putInt("y",0); pos.putInt("z",0);
                region.put("Size",size); region.put("Position",pos);
                var palette=new ListTag();
                for(var id:List.of("minecraft:air","minecraft:stone")){
                    var state=new CompoundTag(); state.putString("Name",id); palette.add(state);
                }
                region.put("BlockStatePalette",palette);
                long[] packed=new long[31_250];
                Arrays.fill(packed,0x5555555555555555L);
                if(occupied<1_000_000)packed[packed.length-1]&=0x3fffffffffffffffL;
                region.putLongArray("BlockStates",packed); var regions=new CompoundTag();
                regions.put("Test",region); root.put("Regions",regions);
                NbtIo.writeCompressed(root,file);
                var original=LitematicReader.read(file);
                check(original.cells().size()==occupied,"real solid count");
                var labor=RealtyLabor.forOriginalBlocks(original.cells().size());
                var toPlace=original.cells().subList(17,19); // matching/hidden cells did not change the rate.
                for(boolean fast:new boolean[]{false,true}){
                    long rate=occupied<1_000_000?(fast?750:150):(fast?5000:900);
                    int speed=occupied<1_000_000?(fast?50:2):(fast?750:250);
                    long frozen=labor.centsPerBlock(fast);
                    check(frozen==rate && RealtyLabor.speedForFrozenRate(frozen,fast)==speed,"tier and frozen speed");
                    var quote=RealtyQuote.calculateQuote(toPlace,frozen,
                            (item,n)->item==Items.STONE?BigInteger.valueOf(n*3L):null);
                    var allocation=RealtyQuote.calculateDetailed(toPlace,frozen,
                            (item,n)->item==Items.STONE?BigInteger.valueOf(n*3L):null);
                    var confirmed=RealtyQuote.withOrderFee(quote);
                    check(quote.equals(allocation.quote()) && quote.labor()==2*rate && quote.materials()==6
                            && confirmed.orderFee()==10_000 && confirmed.total()==quote.total()+10_000,"review and start");
                    var one=allocation.cellCents().get(toPlace.get(0).pos());
                    check(one==rate+3 && quote.total()-one==rate+3,"refund one unused cell, work and material");
                }
            }
        }finally {Files.deleteIfExists(file);}
        System.out.println("Million-tier production importer / exact quotes / frozen speeds / refund checks passed.");
    }
    private static void check(boolean pass,String description){if(!pass)throw new AssertionError(description);}
}
