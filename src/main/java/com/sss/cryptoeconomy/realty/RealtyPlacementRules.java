package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.realty.RealtyBuild.Step;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Rules for matching quoted, observed, and paid placement states, without changing the world. */
final class RealtyPlacementRules {
    private RealtyPlacementRules() {}

    static boolean looseFluid(BlockState state){return state.is(Blocks.WATER) || state.is(Blocks.LAVA) || state.is(Blocks.BUBBLE_COLUMN);}
    static boolean waterSource(BlockState state){
        return (state.is(Blocks.WATER)||state.is(Blocks.BUBBLE_COLUMN))&&(state.getFluidState().isSource()&&state.getFluidState().getType()==net.minecraft.world.level.material.Fluids.WATER);
    }

    static boolean aquaticPlant(BlockState target){
        // Vanilla plants carrying an intrinsic water source, not a generic fluid-bearing mod block.
        return target.is(Blocks.KELP)||target.is(Blocks.KELP_PLANT)
                ||target.is(Blocks.SEAGRASS)||target.is(Blocks.TALL_SEAGRASS);
    }

    /** Water already exists inside these four native aquatic plants.
     * This is only a NO-OP satisfaction rule, never block identity, removal consent,
     * a paid placement proof, or permission to replace a waterlogged solid. */
    static boolean waterSatisfiedByPlant(BlockState target,BlockState observed,boolean hasBlockEntity){
        return !hasBlockEntity && !observed.hasBlockEntity() && target.is(Blocks.WATER) && waterSource(target)
                && aquaticPlant(observed) && observed.getFluidState().isSource()
                && observed.getFluidState().getType()==net.minecraft.world.level.material.Fluids.WATER;
    }

    static boolean retainsWaterSource(BlockState observed,BlockState target){
        if(!waterSource(observed)||target.hasBlockEntity()||target.getFluidState()!=observed.getFluidState())return false;
        return aquaticPlant(target)
                || (target.getBlock() instanceof net.minecraft.world.level.block.SimpleWaterloggedBlock
                && "minecraft".equals(BuiltInRegistries.BLOCK.getKey(target.getBlock()).getNamespace())
                && target.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED)
                && target.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED));
    }

    /** Site consent for a paid placement. A transient flow can change or naturally vanish before
     * mutation without adding a removal fee. Only a retained water source is not destroyed. Every other
     * observed state stays exact, especially an ordinary source in front of a dry target. */
    static BlockState quotedPlacementBefore(BlockState observed,BlockState target,boolean hasBlockEntity){
        return !hasBlockEntity&&!target.isAir()&&!RealtyTechnicalBlocks.unsupportedOutput(target)
                &&(looseFlow(observed)||retainsWaterSource(observed,target))?Blocks.AIR.defaultBlockState():observed;
    }
    static BlockState quotedPlacementBefore(ServerLevel level,BlockPos pos,BlockState observed,BlockState target){
        return looseFluid(observed)?quotedPlacementBefore(observed,target,level.getBlockEntity(pos)!=null):observed;
    }
    /** No paid clear of ephemeral standalone flow, whether water or lava. Keep sources,
     * waterlogged solids, entities, and hidden/protected unknown cells distinct. */
    static boolean skipTransientFlowClear(ServerLevel level,BlockPos pos,BlockState observed){
        return looseFlow(observed)&&level.getBlockEntity(pos)==null;
    }

    static boolean looseFlow(BlockState state){
        // Vanilla source = 0, including neither horizontal nor falling flow (levels 1..15).
        return (state.is(Blocks.WATER)||state.is(Blocks.LAVA)) && state.getValue(net.minecraft.world.level.block.LiquidBlock.LEVEL)>0;
    }

    // Confirmed replacement covers the same block and wiring, not a transient signal.
    // Legacy orders can still use exact matching; recovery of already applied steps is separate.
    static boolean frozenBeforeMatches(BlockState before, BlockState actual, boolean confirmed) {
        // A live piston extension occupies another cell. Its geometry must remain exactly what was confirmed.
        return confirmed && !(before.getBlock() instanceof net.minecraft.world.level.block.piston.PistonBaseBlock)
                ? placementMatches(before, actual) : before == actual;
    }

    // Narrow full-replacement tolerance. No unquoted solid removal, no new container/paired-block
    // consent, no technical, fluid or modded block exception, and no fabricated payment.
    static boolean ordinaryDriftBlock(BlockState state) {
        Block block=state.getBlock();
        return !state.isAir() && !state.hasBlockEntity() && !RealtyTechnicalBlocks.unsupportedOutput(state) && !RealtyFirePlacement.fire(state)
                && state.getFluidState().isEmpty()
                && "minecraft".equals(BuiltInRegistries.BLOCK.getKey(block).getNamespace())
                && !(block instanceof net.minecraft.world.level.block.piston.PistonBaseBlock)
                && !state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.DOUBLE_BLOCK_HALF)
                && !state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.BED_PART);
    }

    private static boolean grassOrDirt(BlockState state) {
        return state.is(Blocks.DIRT) || state.is(Blocks.GRASS_BLOCK);
    }

    static boolean eligibleSatisfiedExisting(Step step) {
        return (step.before().isAir() || ordinaryDriftBlock(step.before()))
                && (step.after().isAir() || ordinaryDriftBlock(step.after()));
    }

    static boolean eligibleMissingReplacement(Step step) {
        return ordinaryDriftBlock(step.before()) && !step.after().isAir()
                && step.breakFee()>0 && !RealtyTechnicalBlocks.unsupportedOutput(step.after());
    }

    static boolean safeTerrainBeforeMatches(Step step, BlockState observed, boolean hasEntity, boolean fullExact) {
        if (!fullExact || hasEntity) return false;
        BlockState before=step.before();
        // Dirt and grass can change (including the snowy bit) while earlier cells are being built.
        // Air variants are equivalent for placement. A different new solid is never authorized.
        return before.isAir() && observed.isAir()
                || grassOrDirt(before) && grassOrDirt(observed);
    }

    // Vanilla recalculates live redstone fields synchronously. Do not accept a different block,
    // a different connection shape or changed user settings such as repeater delay.
    static boolean placementMatches(BlockState desired, BlockState observed) {
        return desired == observed || (waterSource(desired)&&waterSource(observed)) || (desired.getBlock() == observed.getBlock()
                && placementIdentity(desired) == placementIdentity(observed));
    }

    private static BlockState placementIdentity(BlockState state){
        Block block=state.getBlock();
        // Only same-type native flames: age and directional render shape change with vanilla ticks.
        if(RealtyFirePlacement.fire(state))return block.defaultBlockState();
        // Sugar cane's hidden tick counter is not crop maturity or a selectable growth/shape setting.
        // Keep the schematic's age on import; comparisons never erase it from a world block.
        if(block==Blocks.SUGAR_CANE)return state.setValue(net.minecraft.world.level.block.SugarCaneBlock.AGE,0);
        if((block instanceof net.minecraft.world.level.block.DoorBlock || block instanceof net.minecraft.world.level.block.TrapDoorBlock
                || block instanceof net.minecraft.world.level.block.FenceGateBlock)
                &&"minecraft".equals(BuiltInRegistries.BLOCK.getKey(block).getNamespace()))
            return state.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED,false);
        // OPEN, HALF, HINGE, IN_WALL/shape, facing, fluid level and waterlogging still compare exactly.
        return LitematicReader.inactiveRedstoneState(state);
    }

    /** Recovery verifies what is already present; a paid receipt never grants another placement. */
    static boolean paidPlacementVisible(BlockState desired, BlockState observed, boolean hasBlockEntity) {
        return !hasBlockEntity && !desired.isAir() && placementMatches(desired,observed);
    }
}
