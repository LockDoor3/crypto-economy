package com.sss.cryptoeconomy.realty;

import com.mojang.authlib.GameProfile;
import java.math.BigInteger;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import io.netty.buffer.Unpooled;

/** Actual packaged house, authoritative quote, inventory counts, both material paths and packet row. */
public final class RealtyMaterialGroupingTest {
    private static void must(boolean yes,String reason){if(!yes)throw new AssertionError(reason);}
    public static void nativeRun(MinecraftServer server,Path file)throws Exception{
        var bp=SchemeImports.readAnchored(file,RealtyLimits.DEFAULT,true);
        var id=Identifier.parse("minecraft:torch");var wall=Identifier.parse("minecraft:wall_torch");
        var torches=bp.cells().stream().filter(c->c.state().is(Blocks.TORCH)||c.state().is(Blocks.WALL_TORCH)).toList();
        must(torches.size()==4&&torches.stream().filter(c->c.state().is(Blocks.TORCH)).count()==2,"Actual Average house contains two floor and two wall torches");
        var group=RealtyPaletteRows.summarize(bp).get(id);must(group.count==4&&group.units==4&&group.concreteBlockIds.equals(Set.of(id.toString(),wall.toString())),"One packed palette material, both physical IDs");
        must(!RealtyPaletteRows.summarize(bp).containsKey(wall),"No second wall torch row");
        var hidden=bp.visibleSolids(Set.of(id),()->true);must(hidden.cells().size()==bp.cells().size()-4&&hidden.cells().stream().noneMatch(c->c.state().is(Blocks.TORCH)||c.state().is(Blocks.WALL_TORCH)),"Hide removes both exact physical placements");
        must(bp.visibleSolids(Set.of(),()->true).cells().size()==bp.cells().size(),"Restore returns original exact cells");
        var level=server.overworld();var origin=new BlockPos(0,80,0);var all=RealtyPose.transform(bp,origin,0,false);
        for(var c:all)level.getChunkAt(c.pos());
        var player=net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"MaterialFixture"));
        player.getInventory().setItem(0,new ItemStack(Items.TORCH,2));
        var offer=RealtyBuild.displayOffer(origin,level.dimension(),RealtyLimits.DEFAULT,Vec3.atCenterOf(origin));
        var eager=RealtyPlacementData.calculateMaterials(player,offer,all,Set.of());
        var palette=RealtyPlacementData.palette(player,bp,Set.of(),null);
        long expected=com.sss.cryptoeconomy.ShopMaterialPrice.realtyCents(server,Items.TORCH,4).longValueExact();
        for(var rows:List.of(eager,palette)){
            var matching=rows.stream().filter(row->row.icon().is(Items.TORCH)).toList();must(matching.size()==1,"One Torch material row on both eager and palette paths");
            var row=matching.getFirst();must(row.id().equals(id)&&row.total()==4&&row.available()==2&&row.cents()==expected&&row.placementCount()==4,"Merged exact material count, availability, cost, labor count");
            var buf=new FriendlyByteBuf(Unpooled.buffer());try{RealtyPlacementData.write(buf,row);var loaded=RealtyPlacementData.read(buf);must(loaded.id().equals(id)&&loaded.total()==4&&loaded.available()==2&&loaded.cents()==expected&&loaded.part()==row.part()&&buf.readableBytes()==0,"Material row wire roundtrip");}finally{buf.release();}
        }
        var physical=all.stream().filter(c->c.state().is(Blocks.TORCH)||c.state().is(Blocks.WALL_TORCH)).toList();
        var detailed=RealtyQuote.calculateDetailed(player,physical,0);must(detailed.quote().materials()==expected&&detailed.cellCents().values().stream().mapToLong(Long::longValue).sum()==expected,"Authoritative quote and all four frozen cell costs agree with single row");
        must(player.getInventory().getItem(0).getCount()==2,"Preview/quote never debits stock");
        var unpriced=RealtyQuote.calculateInventoryDetailed(physical,1,(i,n)->null).quote();must(unpriced.stockBlocks().isEmpty()&&unpriced.unavailable().containsAll(Set.of(id.toString(),wall.toString())),"Unpriced mixed wall/floor stock permission is unchanged; no implicit new inventory credit");
        var floorOnly=physical.stream().filter(c->c.state().is(Blocks.TORCH)).toList();var floorStock=RealtyQuote.calculateInventoryDetailed(floorOnly,1,(i,n)->null).quote();must(floorStock.stockBlocks().equals(Set.of(id.toString())),"Existing exact floor stock eligibility preserved");
        // Bundle rounding is evaluated once per actual material, not per block variant.
        var fractional=RealtyQuote.calculateDetailed(physical,0,(i,n)->BigInteger.valueOf((n+1)/2));must(fractional.quote().materials()==2&&fractional.cellCents().values().stream().mapToLong(Long::longValue).sum()==2&&group.price((i,n)->BigInteger.valueOf((n+1)/2))==2,"One whole material bundle / exact frozen cents with fractional rate");
        must(!RealtyMaterialIdentity.groupId(Blocks.CAULDRON.defaultBlockState()).equals(RealtyMaterialIdentity.groupId(Blocks.WATER_CAULDRON.defaultBlockState())),"Distinct alternate cauldron semantics preserved");
        must(!RealtyMaterialIdentity.groupId(Blocks.FLOWER_POT.defaultBlockState()).equals(RealtyMaterialIdentity.groupId(Blocks.POTTED_BLUE_ORCHID.defaultBlockState())),"Potted pair separate");
        must(!RealtyMaterialIdentity.groupId(Blocks.WATER.defaultBlockState()).equals(RealtyMaterialIdentity.groupId(Blocks.LAVA.defaultBlockState())),"Water/lava distinct");
        System.out.println("PASS: actual Average house Torch 4 (2 floor + 2 wall), inventory available 2, missing on site "+eager.stream().filter(row->row.icon().is(Items.TORCH)).findFirst().orElseThrow().missing()+", exact price "+expected+" cents, palette/eager/quote/wire/Hide/Restore and preserved stock constraints");
    }
}
