package com.sss.cryptoeconomy.realty;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

public final class RealtyCatalogQuoteTest {
    public static void main(String[] args) throws Exception {
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        // Vanilla state tables only, as in the other stand-alone pricing tests; no GUI/server boot.
        var initialized = Bootstrap.class.getDeclaredField("isBootstrapped");
        initialized.setAccessible(true);
        initialized.setBoolean(null, true);
        BuiltInRegistries.bootStrap();
        // Vanilla tags would normally be bound when the world's datapacks finish loading.
        ((net.minecraft.core.MappedRegistry<net.minecraft.world.level.material.Fluid>)BuiltInRegistries.FLUID).bindTags(Map.of(FluidTags.WATER, List.of(
                Fluids.WATER.builtInRegistryHolder(), Fluids.FLOWING_WATER.builtInRegistryHolder())));

        var waterlogged = Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.WATERLOGGED, true);
        waterlogged.initCache(); // Forge normally initializes the state caches when registries freeze.
        check(waterlogged.getFluidState().is(FluidTags.WATER), "test contains a waterlogged state");
        var cells = List.of(cell(0, Blocks.STONE.defaultBlockState()), cell(1, Blocks.STONE.defaultBlockState()),
                cell(2, waterlogged),
                cell(3, Blocks.WATER.defaultBlockState()), cell(4, Blocks.LAVA.defaultBlockState()),
                cell(5, Blocks.AIR.defaultBlockState()));
        var schematic = new LitematicReader.Blueprint("Example", cells, List.of(new BlockPos(6,64,0)));
        var bill = RealtyQuote.catalogMaterials(schematic);
        BiFunction<Item, Integer, BigInteger> priced = (item, count) -> {
            // A 3-cent bundle of 2 stone is priceable only when counted together.
            if (item == Items.STONE && count == 2) return BigInteger.valueOf(3);
            if (item == Items.OAK_SLAB && count == 1) return BigInteger.valueOf(8);
            if (item == Items.LAVA_BUCKET && count == 1) return BigInteger.valueOf(832);
            if (item == Items.BUCKET && count == 1) return BigInteger.valueOf(768);
            throw new AssertionError("Unexpected material/quantity: " + item + " x " + count);
        };
        var estimate = bill.estimate(priced);
        check(estimate.complete() && estimate.knownCents().longValueExact() == 75,
                "grouped bundle + slab + 64-cent lava; loose/embedded water and air not billed: " + estimate);
        for (boolean fast : new boolean[]{false,true}) {
            var quote = RealtyQuote.calculateDetailed(cells, RealtyLabor.forOriginalBlocks(5).centsPerBlock(fast), priced).quote();
            check(quote.materials() == estimate.knownCents().longValueExact() && quote.labor() > 0
                    && quote.total() > quote.materials(), "catalogue price agrees with site quote materials only");
        }
        var partial = bill.estimate((item, count) -> item == Items.OAK_SLAB ? null : priced.apply(item, count));
        check(!partial.complete() && partial.knownCents().longValueExact() == 67,
                "missing price leaves clearly partial known subtotal");
        var revised = bill.estimate((item, count) -> priced.apply(item, count).multiply(BigInteger.TWO));
        check(revised.knownCents().longValueExact() == 150, "same file counts can be repriced after prices change");
        ((net.minecraft.core.MappedRegistry<net.minecraft.world.level.material.Fluid>)BuiltInRegistries.FLUID).bindTags(Map.of(FluidTags.WATER, List.of()));
        var retagged = bill.estimate(priced);
        check(retagged.knownCents().longValueExact() == 75, "water remains free without a data-pack tag");
        // Source, flowing and falling levels use exactly one placement charge; water never queries either bucket.
        var fluids = new java.util.ArrayList<LitematicReader.Cell>();
        for(int level=0;level<16;level++){
            var w=cell(level,Blocks.WATER.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL,level));
            var l=cell(16+level,Blocks.LAVA.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL,level));
            fluids.add(w);fluids.add(l);
        }
        var fluidData=new LitematicReader.Blueprint("All levels",fluids);
        var all=RealtyQuote.catalogMaterials(fluidData);
        check(all.lavaCells()==1 && all.estimate(priced).knownCents().longValueExact()==64,"per-cell lava count");
        var wire=new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {RealtyRemoteCards.encode(wire,all);
            check(wire.readVarInt()==0 && wire.readVarInt()==1 && !wire.readBoolean() && wire.readVarInt()==0
                    && !wire.isReadable(),"remote catalogue carries counts rather than client prices");} finally {wire.release();}
        var duplicate=new java.util.ArrayList<>(fluids);duplicate.add(fluids.get(1));
        var detailed=RealtyQuote.calculateInventoryDetailed(duplicate,5,priced);
        check(detailed.quote().unavailable().isEmpty() && detailed.quote().materials()==64
                && detailed.quote().labor()==32*5 && detailed.cellCents().size()==32,"no duplicate billing; labor unchanged");
        for(var f:fluids) check(detailed.cellCents().get(f.pos())==(RealtyQuote.lavaSource(f.state())?69L:5L),"frozen refund amounts");
        var rows=RealtyPaletteRows.summarize(fluidData);
        check(rows.get(BuiltInRegistries.BLOCK.getKey(Blocks.WATER)).price((item,n)->{throw new AssertionError();})==0L,
                "water is a real materials row even with no prices");
        check(rows.get(BuiltInRegistries.BLOCK.getKey(Blocks.WATER)).count==1
                && rows.get(BuiltInRegistries.BLOCK.getKey(Blocks.LAVA)).count==1,"only the two sources appear as material units");
        var flows=fluids.stream().filter(f->RealtyQuote.flowingLooseFluid(f.state())).toList();
        var flowBill=RealtyQuote.calculateInventoryDetailed(flows,5,(item,n)->{throw new AssertionError("no price lookup for a flow");});
        check(flowBill.quote().materials()==0&&flowBill.quote().labor()==150&&flowBill.quote().unavailable().isEmpty(),
                "all 30 flowing/falling cells are labour only");
        var history=new RealtyOrderMaterials.Accumulator();
        for(var f:fluids)history.plan(f.state(),detailed.cellCents().get(f.pos()),5,0);
        for(var f:fluids)history.advance(f.state(),detailed.cellCents().get(f.pos()),5,0);
        var h=history.snapshot();
        check(h.rows().size()==2&&h.rows().stream().allMatch(row->row.planned()==1&&row.placed()==1)
                &&h.flowPlaced()==30&&h.flowPlanned()==30&&h.rows().stream().mapToLong(row->row.spentCents()).sum()==64,
                "history counts source buckets only and tracks non-material labour separately");
        var file=java.nio.file.Files.createTempFile("eco-fluid-history-",".rmat");
        var owner=java.util.UUID.randomUUID();var order=java.util.UUID.randomUUID();
        try {RealtyOrderMaterials.write(file,owner,order,h);check(RealtyOrderMaterials.read(file,owner,order).equals(h),
                "separate flow counts survive archive reload");
            var remote=new RealtyOrdersCodec.Reply();remote.materials=h;
            check(RealtyOrdersCodec.decode(RealtyOrdersCodec.encode(remote)).materials.equals(h),"remote details conserve labour-only counts");
            // A real v1 material sidecar had only rows; its historically charged flows stay as written.
            try(var out=new java.io.DataOutputStream(new java.util.zip.GZIPOutputStream(java.nio.file.Files.newOutputStream(file)))){
                out.writeInt(0x524D4154);out.writeInt(1);
                for(var id:List.of(owner,order)){out.writeLong(id.getMostSignificantBits());out.writeLong(id.getLeastSignificantBits());}
                out.writeInt(1);var id="minecraft:lava".getBytes(java.nio.charset.StandardCharsets.UTF_8);out.writeInt(id.length);out.write(id);
                out.writeInt(3);out.writeInt(2);out.writeLong(96);out.writeLong(64);
            }
            var legacy=RealtyOrderMaterials.read(file,owner,order);
            check(legacy.flowPlanned()==0&&legacy.rows().get(0).planned()==3&&legacy.rows().get(0).spentCents()==64,
                    "legacy v1 quantities and paid values unchanged");
        }finally{java.nio.file.Files.deleteIfExists(file);}
        var old=new RealtyOrderMaterials.Accumulator();
        old.plan(flows.get(1).state(),37,5,0);old.advance(flows.get(1).state(),37,5,0);
        check(old.snapshot().rows().get(0).spentCents()==32,"historically charged flow retains its frozen value");
        for(int mode=0;mode<5;mode++){
            int kind=mode;
            BiFunction<Item,Integer,BigInteger> invalid=(item,n)->{
                if(item==Items.LAVA_BUCKET) return kind==0?null:kind==2?BigInteger.ONE:
                        kind==3?BigInteger.TEN:kind==4?BigInteger.valueOf(Long.MAX_VALUE):BigInteger.valueOf(64);
                return kind==1?null:BigInteger.TEN;
            };
            var quote=RealtyQuote.calculateInventoryDetailed(fluids,5,invalid);
            if(mode==3)check(quote.quote().materials()==0 && quote.quote().unavailable().isEmpty(),"equal known prices: zero net");
            else check(!quote.quote().unavailable().isEmpty() && quote.cellCents().isEmpty(),"missing/inverted/overflow cannot be purchased");
        }
        var noItem = RealtyQuote.catalogMaterials(new LitematicReader.Blueprint("Itemless",
                List.of(cell(0, Blocks.NETHER_PORTAL.defaultBlockState())))).estimate(priced);
        check(!noItem.complete() && noItem.knownCents().signum() == 0, "an itemless block has no complete estimate");
        System.out.println("Catalogue material estimate matches construction pricing; no labor or clearing included.");
    }

    private static LitematicReader.Cell cell(int x, BlockState state) {
        return new LitematicReader.Cell(new BlockPos(x, 64, 0), state);
    }

    private static void check(boolean pass, String detail) {
        if (!pass) throw new AssertionError(detail);
    }
}
