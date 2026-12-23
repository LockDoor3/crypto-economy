package com.sss.cryptoeconomy.realty;

import java.util.List;
import java.util.ArrayList;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class RealtyMaterialResearchTest {
    public static void main(String[] args) throws Exception {
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        var ready=Bootstrap.class.getDeclaredField("isBootstrapped"); ready.setAccessible(true); ready.setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var slab=Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.WATERLOGGED,true);
        var required=RealtyBuild.researchItems(List.of(
                cell(1,Blocks.STONE.defaultBlockState()), cell(2,Blocks.STONE.defaultBlockState()), cell(3,slab),
                cell(4,Blocks.WATER.defaultBlockState()), cell(5,Blocks.LAVA.defaultBlockState()),
                cell(6,Blocks.AIR.defaultBlockState()), cell(7,Blocks.CAVE_AIR.defaultBlockState()),
                cell(8,Blocks.NETHER_PORTAL.defaultBlockState())));
        if (!required.equals(Set.of(Items.STONE,Items.OAK_SLAB)))
            throw new AssertionError("Only distinct shop items are required; waterlogging still requires the base slab");
        var unavailable = new RealtyQuote.Quote(0,100,1,List.of("minecraft:stone"));
        var price = RealtyBuild.researchAdmission(null,unavailable,required);
        if (price.blocked() || price.blocker()!=null || price.quote().unavailable().isEmpty())
            throw new AssertionError("A no-price diagnostic must not turn into a study error");
        var waterOnly = new RealtyQuote.Quote(1,100,1,List.of());
        if(RealtyBuild.researchAdmission(null,waterOnly,Set.of()).blocked())
            throw new AssertionError("Fluid-only orders must not query shop research");
        var names=new ArrayList<>(List.of(ResourceLocation.parse("minecraft:stone")));
        var locked=new RealtyBuild.Blocker("materials_unstudied", null, null, names, 1);
        names.clear();
        var rejected=RealtyBuild.rejectResearch(locked);
        if (rejected.accepted() || rejected.purchase()!=null || rejected.blocker().unstudied().size()!=1
                || !rejected.code().equals("materials_unstudied"))
            throw new AssertionError("Rejection must carry an immutable missing summary, not a purchase");
        System.out.println("Research filters placed shop items only; no-price and fluid-only construction are distinct.");
    }
    private static LitematicReader.Cell cell(int x, BlockState state) {
        return new LitematicReader.Cell(new BlockPos(x,64,0),state);
    }
}
