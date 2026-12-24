package com.sss.cryptoeconomy.realty;

import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiFunction;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;

/** Read an explicitly supplied schematic against an actual exported default/native store table. */
public final class RealtyLocalSchematicPriceAudit {
    public static void main(String[] args)throws Exception{
        if(args.length!=3)throw new IllegalArgumentException("schematic, catalogue TSV, output TSV");
        PortRealtyBootstrap.prepare();SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var rates=new HashMap<String,BigInteger>();
        for(String row:Files.readAllLines(Path.of(args[1]))){
            String[] c=row.split("\t",-1);
            if(c.length>=3&&!c[0].equals("id")&&!c[2].isBlank())rates.put(c[0],new BigInteger(c[2]));
        }
        BiFunction<Item,Integer,BigInteger> price=(i,n)->{
            var cents=rates.get(BuiltInRegistries.ITEM.getKey(i).toString());
            return cents==null?null:cents.multiply(BigInteger.valueOf(n));
        };
        var blueprint=RealtyImportCache.read(Path.of(args[0]),RealtyLimits.HARD,true).blueprint();
        var groups=RealtyPaletteRows.summarize(blueprint);
        var sorted=new TreeMap<String,String>();
        int known=0,unpriced=0,free=0,pricedCells=0,unpricedCells=0,freeCells=0;
        long total=0;
        for(var e:groups.entrySet()){
            var group=e.getValue();var cents=group.price(price);
            var material=RealtyBlockMaterial.of(group.state);
            var item=RealtyPlacementData.materialItem(group.state);
            String mat=BuiltInRegistries.ITEM.getKey(item).toString();
            var id=e.getKey().toString();
            String status=cents==null?"UNPRICED":cents==0?"FREE":"PRICED";
            if(cents==null){unpriced++;unpricedCells+=group.count;}
            else if(cents==0){free++;freeCells+=group.count;}
            else{known++;pricedCells+=group.count;total=Math.addExact(total,cents);}
            sorted.put(id, String.join("\t",id,mat,Integer.toString(group.count),Integer.toString(group.units),cents==null?"":cents.toString(),status));
        }
        final int[] unknown={0,0};
        blueprint.visitUnknownCounts((id,count)->{unknown[0]++;unknown[1]+=count;sorted.put(id.toString(),id+"\t\t"+count+"\t0\t\tUNKNOWN");});
        var result=RealtyQuote.catalogMaterials(blueprint).estimate(price);
        if(result.knownCents().longValueExact()!=total)throw new AssertionError("card and palette price disagree "+result.knownCents()+" / "+total);
        var lines=new java.util.ArrayList<String>();lines.add("block\titem\tplacements\titems\ttotal_cents\tstatus");lines.addAll(sorted.values());
        Files.write(Path.of(args[2]),lines);
        System.out.println("schematic cells="+blueprint.cells().size()+" air="+blueprint.airPositions().size()+" rows="+groups.size()+" priced="+known+"("+pricedCells+") free="+free+"("+freeCells+") unpriced="+unpriced+"("+unpricedCells+") unknown="+unknown[0]+"("+unknown[1]+") knownCents="+total+" full="+result.complete());
    }
}
