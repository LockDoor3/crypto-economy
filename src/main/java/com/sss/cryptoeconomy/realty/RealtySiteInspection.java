package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.realty.RealtyBuild.Blocker;
import com.sss.cryptoeconomy.realty.RealtyBuild.FullAction;
import com.sss.cryptoeconomy.realty.RealtyBuild.Offer;
import com.sss.cryptoeconomy.realty.RealtyBuild.Preflight;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Read-only site inspection shared by preview, obstacle checks, and order admission. */
final class RealtySiteInspection {
    private RealtySiteInspection() {}

    /** All positions are read on the integrated server, from chunks already loaded in range. */
    record Site(List<RealtyQuote.SiteCell> changes, List<LitematicReader.Cell> placements,
                        int clears, int replaced, String error, Blocker blocker) {
        static Site invalid(String error, String reason, BlockPos pos, Block block) {
            return new Site(List.of(), List.of(), 0, 0, error, new Blocker(reason, pos, block));
        }
        static Site blocked(String reason, BlockPos pos, Block block) {
            return invalid(RealtyChunkReadiness.terrainIssue(reason) ? reason : "blocked", reason, pos, block);
        }
    }

    static Site inspect(ServerPlayer player, Offer offer, BlockPos origin, List<LitematicReader.Cell> cells,
                                boolean replace, boolean full, List<BlockPos> clearPositions, boolean collect) {
        if (!RealtyBuild.currentOffer(player, offer) || cells == null || clearPositions == null)
            return Site.invalid("unavailable", "unavailable", null, null);
        if (!RealtyLimits.snapshot().permits(offer.limits))
            return Site.invalid("settings_changed", "settings_changed", null, null);
        if (!offer.range.contains(origin)) return Site.blocked("too_far", origin, null);
        var level = player.serverLevel();
        if (!level.isInWorldBounds(origin) || !level.getWorldBorder().isWithinBounds(origin))
            return Site.blocked("outside_world", origin, null);
        if (full && !player.getAbilities().mayBuild) return Site.blocked("no_permission", null, null);
        String sizeProblem = RealtyBuild.siteSizeProblem(cells.size(), clearPositions.size(), replace, full, offer.limits);
        if (sizeProblem != null) return Site.invalid(sizeProblem, sizeProblem, null, null);
        var seen = new LongOpenHashSet();
        var moves = collect ? new ArrayList<RealtyQuote.SiteCell>() : null;
        var solids = collect ? new ArrayList<LitematicReader.Cell>() : null;
        var bedFootprint=new RealtyBedFootprint();
        int operations = 0, clears = 0, replaced = 0;
        for (var cell : cells) {
            BlockPos pos = cell == null ? null : cell.pos();
            if (pos == null || cell.state() == null || cell.state().isAir()) return Site.blocked("invalid_cell", pos, null);
            String unreadable = RealtyBuild.unreadableReason(player, level, offer.range, pos);
            if (unreadable != null) return Site.blocked(unreadable, pos, null);
            if (!seen.add(pos.asLong())) return Site.blocked("duplicate_cell", pos, null);
            var chunk = RealtyChunkReadiness.loadedChunk(level, pos);
            if (chunk == null) return Site.blocked(RealtyChunkReadiness.missingReason(level, pos), pos, null);
            BlockState before = chunk.getBlockState(pos);
            // An existing native plant already contains the intended water. Even normal mode
            // leaves it undisturbed: no new work, study, clearance, material or labor fee.
            if((RealtyPlacementRules.waterSatisfiedByPlant(cell.state(),before,false)||RealtyFirePlacement.sameType(cell.state(),before))&&chunk.getBlockEntity(pos)==null)continue;
            boolean matches = RealtyPlacementRules.placementMatches(cell.state(), before);
            if (RealtyBuild.skipMatchingCell(replace, full, matches)) continue; // no work, research or payment
            if (matches) return Site.blocked("already_matches", pos, before.getBlock());
            if (RealtyTechnicalBlocks.omitImportedOutput(cell.state())) return Site.blocked("unsafe_output", pos, cell.state().getBlock());
            before=RealtyPlacementRules.quotedPlacementBefore(level,pos,before,cell.state());
            FullAction action = FullAction.at(before.isAir(), false, false);
            if (RealtyBuild.intersectsPlayer(player, pos))
                return Site.blocked("player_in_way", pos, before.isAir() ? null : before.getBlock());
            String obstacle = RealtyBuild.existingBlocker(level, pos, before, replace || full);
            if (obstacle != null) return Site.blocked(obstacle, pos, before.getBlock());
            if(!bedFootprint.accept(pos,before))return Site.blocked("bed_pair_required",pos,before.getBlock());
            if (++operations > offer.limits.changes()) return Site.invalid("too_large", "too_large", null, null);
            if (collect) {
                moves.add(new RealtyQuote.SiteCell(pos, before, cell.state()));
                solids.add(cell);
            }
            if (full && action.removesBlock()) replaced++;
        }
        if (full) for (var raw : clearPositions) {
            if (raw == null) return Site.blocked("invalid_cell", null, null);
            String unreadable = RealtyBuild.unreadableReason(player, level, offer.range, raw);
            if (unreadable != null) return Site.blocked(unreadable, raw, null);
            BlockPos pos = raw.immutable();
            if (!seen.add(pos.asLong())) return Site.blocked("duplicate_cell", pos, null);
            var chunk = RealtyChunkReadiness.loadedChunk(level, pos);
            if (chunk == null) return Site.blocked(RealtyChunkReadiness.missingReason(level, pos), pos, null);
            BlockState before = chunk.getBlockState(pos);
            if (FullAction.at(before.isAir(), true, false) == FullAction.NONE || RealtyPlacementRules.skipTransientFlowClear(level,pos,before)) continue;
            if (RealtyBuild.intersectsPlayer(player, pos)) return Site.blocked("player_in_way", pos, before.getBlock());
            String obstacle = RealtyBuild.existingBlocker(level, pos, before, true);
            if (obstacle != null) return Site.blocked(obstacle, pos, before.getBlock());
            if(!bedFootprint.accept(pos,before))return Site.blocked("bed_pair_required",pos,before.getBlock());
            if (++operations > offer.limits.changes()) return Site.invalid("too_large", "too_large", null, null);
            if (collect) moves.add(new RealtyQuote.SiteCell(pos, before, Blocks.AIR.defaultBlockState()));
            clears++;
            replaced++;
        }
        var unmatchedBed=bedFootprint.missing();
        if(unmatchedBed!=null)return Site.blocked("bed_pair_required",unmatchedBed,null);
        if (operations == 0) return Site.blocked("nothing_to_do", null, null);
        return new Site(collect ? moves : List.of(), collect ? solids : List.of(), clears, replaced, null, null);
    }

    static Preflight preflight(ServerPlayer player, Offer offer, BlockPos origin, List<LitematicReader.Cell> cells, RealtySpeed speed,
                                      boolean replace, boolean full, List<BlockPos> clearPositions) {
        // Even normal placement can omit already-water-filled aquatic cells. Use only
        // actual admitted placements for the quote and research, never the unfiltered blueprint.
        Site site = inspect(player, offer, origin, cells, replace, full, clearPositions, true);
        boolean invalid = site.error() != null;
        if (!invalid) {
            var pricing = RealtyQuote.calculateForBuild(player, site.placements(), speed.cents(player));
            var q = RealtyQuote.withOrderFee(full
                    ? RealtyQuote.fullQuote(pricing, site.clears(), site.replaced(), site.changes())
                    : replace ? RealtyQuote.withConfirmedSite(pricing, site.changes()) : pricing);
            return RealtyBuild.researchAdmission(player, q, RealtyBuild.researchItems(site.placements()));
        }
        RealtyQuote.Quote q = !full && !(site.blocker() != null && "nothing_to_do".equals(site.blocker().reason()))
                && RealtyBuild.currentOffer(player, offer) && !"settings_changed".equals(site.error())
                && offer.range.contains(origin) && cells != null
                && RealtyBuild.siteSizeProblem(cells.size(), 0, replace, false, offer.limits) == null
                ? RealtyQuote.calculateForBuild(player, cells, speed.cents(player)) : new RealtyQuote.Quote(0, 0, 0, List.of());
        q = RealtyQuote.withOrderFee(q);
        return invalid ? new Preflight(q, true, site.error(), site.blocker())
                : RealtyBuild.researchAdmission(player, q, RealtyBuild.researchItems(cells));
    }
}
