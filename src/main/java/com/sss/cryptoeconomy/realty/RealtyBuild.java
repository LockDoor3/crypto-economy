package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.PortNbt;

import com.sss.cryptoeconomy.DiagnosticProbe;

import com.mojang.logging.LogUtils;
import com.sss.cryptoeconomy.CryptoEconomy;
import com.sss.cryptoeconomy.RealtyAccessSettings;
import com.sss.cryptoeconomy.ShopResearch;
import com.sss.cryptoexchange.economy.GameWallet;
import com.sss.cryptoexchange.economy.RealtyAccess;
import com.sss.cryptoexchange.economy.RealtyWallet;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.slf4j.Logger;

/** Integrated-world queue. No packets, custom prices or dimensions are accepted from the client. */
@EventBusSubscriber(modid = CryptoEconomy.ID)
public final class RealtyBuild {
    /** Technical ceiling for accepted job recovery/history, not the current world's admission policy. */
    public static final int MAX_BLOCKS = RealtyAccessSettings.MAX_CHANGES;
    static final int MAX_SCAN_CELLS = RealtyAccessSettings.MAX_SCAN_CELLS;
    static final int PREVIEW_BATCH_CELLS = 25_000;
    static final long MAX_CHECKPOINT_BYTES = 24L * 1024 * 1024;
    // Large plans live in a separate packed file; the manifest is small. Leave a legacy migration budget.
    private static final long MAX_CHECKPOINT_NBT_BYTES = 256L * 1024 * 1024;
    // Checkpoints created by older releases have no anchored origin. Preserve their original pause rule.
    private static final int LEGACY_JOB_DISTANCE = 128;
    private static final Map<ServerPlayer, Offer> OFFERS = java.util.Collections.synchronizedMap(new WeakHashMap<>());

    /** Server capability; the anchor is captured at Buy, before the original grid loads. */
    static final class Offer {
        final RealtyPlacementRange range;
        final ResourceKey<Level> dimension;
        final RealtyLimits limits;
        final net.minecraft.world.phys.Vec3 previewCenter;
        com.sss.cryptoeconomy.LaptopOrigin remoteOrigin;
        private final RealtyLabor labor;
        private Offer(RealtyPlacementRange range, ResourceKey<Level> dimension, RealtyLimits limits, RealtyLabor labor,
                      net.minecraft.world.phys.Vec3 previewCenter) {
            this.range = range;
            this.dimension = dimension;
            this.limits = limits;
            this.labor = labor;
            this.previewCenter = previewCenter;
        }
        long laborRate(boolean fast) { return labor.centsPerBlock(fast); }
    }

    /** Display descriptor only: never registered in OFFERS or accepted by currentOffer. */
    static Offer displayOffer(BlockPos center,ResourceKey<Level> dimension,RealtyLimits limits,net.minecraft.world.phys.Vec3 previewCenter){
        return new Offer(new RealtyPlacementRange(center,limits.radius()),dimension,limits,null,previewCenter);
    }
    static Offer beginOffer(ServerPlayer player,net.minecraft.world.phys.Vec3 previewCenter) {
        if (!eligible(player) || !RealtyAccess.unlocked(player)
                ||!RealtyPlacementRange.withinPreviewTravel(previewCenter,player.position())) return null;
        RealtyLimits limits = RealtyLimits.snapshot();
        Offer offer = new Offer(new RealtyPlacementRange(player.blockPosition(), limits.radius()),
                player.level().dimension(), limits, null,previewCenter);
        OFFERS.put(player, offer); // a new Buy selection supersedes the older preview, even in the same place
        return offer;
    }

    static Offer bindOriginal(ServerPlayer player, Offer pending, LitematicReader.Blueprint original) {
        if (!ownsOffer(player, pending) || pending.labor != null || !RealtyLimits.snapshot().permits(pending.limits)) return null;
        // The importer has already removed air/structure-void and deduplicated equal overlapping regions.
        // Do not use Metadata.TotalBlocks, the bounding volume, filtered cells or current world state.
        var labor = RealtyLabor.forOriginalBlocks(original.cells().size());
        Offer bound = new Offer(pending.range, pending.dimension, pending.limits, labor,pending.previewCenter);
        bound.remoteOrigin=pending.remoteOrigin;
        OFFERS.put(player, bound);
        return bound;
    }

    static void endOffer(ServerPlayer player, Offer offer) {
        if (eligible(player)) OFFERS.remove(player, offer);
    }

    static boolean currentOffer(ServerPlayer player, Offer offer) {
        return ownsOffer(player, offer) && offer.labor != null;
    }

    private static boolean ownsOffer(ServerPlayer player, Offer offer) {
        return eligible(player) && RealtyAccessSettings.appEnabled() && offer != null && OFFERS.get(player) == offer
                && (offer.remoteOrigin==null || (offer.remoteOrigin.previewValid(player) && (player.containerMenu==player.inventoryMenu || com.sss.cryptoeconomy.LaptopOrigin.captureRealty(player)==offer.remoteOrigin)))
                && player.level().dimension().equals(offer.dimension)
                && RealtyPlacementRange.withinPreviewTravel(offer.previewCenter,player.position());
    }
    private static final int FAST_SOUND_INTERVAL = 2;
    private static final int PACKED_SAVE_INTERVAL = 2_400; // 2 min at 20 TPS; no flush when there was no progress
    private static final int SAVE_FAILURE_RETRY = 100;
    private static final Logger LOG = LogUtils.getLogger();
    private static final WeakHashMap<MinecraftServer, Store> STORES = new WeakHashMap<>();
    private static final String DEFAULT_NAME = "Р СџР С•РЎРѓРЎвЂљРЎР‚Р С•Р в„–Р С”Р В°";
    private static final int NAME_UNITS = 96; // BEGIN uses FriendlyByteBuf.writeUtf(..., 96).
    // Only the exact broken fallback from early 26.3 orders, including its on-load truncated form.
    private static final String OLD_DEFAULT_NAME = oldDefaultName();
    private static String oldDefaultName() {
        if (!java.nio.charset.Charset.isSupported("windows-1251")) return ""; // minimized Java runtime
        var charset = java.nio.charset.Charset.forName("windows-1251");
        String text = DEFAULT_NAME;
        for (int i = 0; i < 4; i++) text = new String(text.getBytes(StandardCharsets.UTF_8), charset);
        return text;
    }

    public record Order(UUID id, String name, String status, int placed, int blocks,
                        long charged, long spent, long refund, long timeMs, long laborRate,
                        int clears, int clearsDone, long plannedReplacement, long spentReplacement,
                        long orderFee, long orderFeeSpent, long speedExtra, long speedSpent,
                        boolean fast, boolean canAccelerate) {
        public Order(UUID id, String name, String status, int placed, int blocks,
                     long charged, long spent, long refund, long timeMs, long laborRate,
                     int clears, int clearsDone, long plannedReplacement, long spentReplacement,
                     long orderFee, long orderFeeSpent) {
            this(id, name, status, placed, blocks, charged, spent, refund, timeMs, laborRate, clears, clearsDone,
                    plannedReplacement, spentReplacement, orderFee, orderFeeSpent, 0, 0, false, false);
        }
        public Order(UUID id, String name, String status, int placed, int blocks,
                     long charged, long spent, long refund, long timeMs, long laborRate,
                     int clears, int clearsDone, long plannedReplacement, long spentReplacement) {
            this(id, name, status, placed, blocks, charged, spent, refund, timeMs, laborRate, clears, clearsDone,
                    plannedReplacement, spentReplacement, 0, 0);
        }
        long plannedLabor() { return laborRate < 0 ? -1 : laborRate * (blocks - clears) + speedExtra; }
        long spentLabor() { return laborRate < 0 ? -1 : laborRate * (placed - clearsDone) + speedSpent; }
        long effectiveLaborRate() {
            if (speedExtra <= 0) return laborRate;
            // Only NORMAL can upgrade under the new tariff; its price differs from every former ordinary tariff.
            return laborRate==RealtySpeed.NORMAL.cents(true)?RealtySpeed.FAST.cents(true):laborRate == RealtySpeed.NORMAL.cents() ? RealtySpeed.PREVIOUS_FAST_CENTS
                    : RealtyLabor.fastRateForOrdinary(laborRate);
        }
    }
    public record PurchaseNotice(UUID request, String name, long cents) {}
    public record Result(boolean accepted, String code, int placed, int blocks, PurchaseNotice purchase, Blocker blocker) {
        public Result(boolean accepted, String code, int placed, int blocks, PurchaseNotice purchase) {
            this(accepted, code, placed, blocks, purchase, null);
        }
        public Result(boolean accepted, String code, int placed, int blocks) {
            this(accepted, code, placed, blocks, null, null);
        }
    }
    static record Step(BlockPos pos, BlockState before, BlockState after, long cost, long breakFee) {}
    private record SpeedUpgrade(int at, int solidsBefore, boolean applied) {}
    private record Retune(UUID token,RealtySpeed speed,int at,int placedSolids,int remaining,long from,long to,boolean applied){
        long delta(){return Math.multiplyExact((long)remaining,to-from);}
        long spentDelta(int placed){return Math.multiplyExact((long)placed-placedSolids,to-from);}
        Retune appliedChange(){return new Retune(token,speed,at,placedSolids,remaining,from,to,true);}
    }
    private static final int MAX_RETUNES=128;
    private static final class Job {
        long nextSoundTick;
        SpeedUpgrade upgrade;
        boolean speedValidated;
        final List<Retune> retunes=new ArrayList<>();
        int validatedRetunes;
        boolean manualPause;
        boolean waitingMaterials;
        int obstructedCursor=-1;
        boolean waitForObstacle(int tick){
            waitingSite="waiting_obstacle";waitingMaterials=false;retryTick=tick+20;
            if(obstructedCursor==cursor)return false;obstructedCursor=cursor;return true;
        }
        String waitingSite; // transient, rechecked each time the next placement can run
        Map<Block,Item> stockItems = Map.of();
        Set<String> stockIds = Set.of();
        final java.util.BitSet skipped = new java.util.BitSet(); // all unbilled steps
        final java.util.BitSet satisfiedWater = new java.util.BitSet(); // not an inventory skip or proof of placement
        final java.util.BitSet satisfiedFlow = new java.util.BitSet(); // v16; older frozen flows can carry a material cost
        final java.util.BitSet satisfiedExisting = new java.util.BitSet(); // v17; already finished, no charge
        final java.util.BitSet skippedUnsupported = new java.util.BitSet(); // v18: no mutation, material or labor
        final java.util.BitSet waivedBreak = new java.util.BitSet(); // v17; approved block disappeared before placement
        boolean deferPistons; // only new orders may inhibit their own verified piston placements
        boolean restoredManifest; // Never infer an unpaid placement from an ambiguous restored world
        final Map<Block,Integer> skippedUnits = new HashMap<>();
        Map<Block,Integer> skipBudget = new HashMap<>();
        int skippedCount, skippedSinceUpgrade, skippedClears, skippedClearsSinceUpgrade;

        RealtyResearchQueue research=RealtyResearchQueue.EMPTY;
        RealtyDependencyOrder dependencies=new RealtyDependencyOrder();
        private int physicalIndex(int index){return research.physicalIndex(dependencies.slot(index));}
        private Step stepAt(int index){return steps.get(physicalIndex(index));}
        private BlockState afterAt(int index){return physicalAfter(physicalIndex(index));}
        private BlockState physicalAfter(int index) {
            return steps instanceof RealtyPackedPlan packed ? packed.afterAt(index) : steps.get(index).after();
        }

        // A planned support is never discarded as a malformed schematic just because its study/run
        // is not available yet. Also keep a missing or externally removed planned support repairable.
        boolean eligibleUnsupported(Step step) {
            return exactAccounting && (intoConfirmedAir(step) || wallNoWorkCandidate(step)) && !RealtyFirePlacement.fire(step.after()) && RealtyAttachmentSupport.direction(step.after())!=null
                    && (!attachmentSupports.planned(step.pos(),step.after())
                        || RealtyAttachmentSupport.secondDirection(step.after())!=null
                        && !attachmentSupports.planned(step.pos().relative(RealtyAttachmentSupport.secondDirection(step.after()))));
        }
        private boolean wallNoWorkCandidate(Step step){
            return RealtyAttachmentSupport.wallAttachment(step.after()) && laborRate>0
                    && (step.before().is(Blocks.CAVE_AIR) || ordinaryDriftBlock(step.before()))
                    && step.cost()>=laborRate && !RealtyTechnicalBlocks.unsupportedOutput(step.after());
        }
        boolean skipUnsupported(Step step, BlockState actual, boolean device, boolean supportIsAir,
                                RealtyInventoryMaterials.PlacementReceipt receipt) {
            var direction=RealtyAttachmentSupport.direction(step.after());
            return direction!=null&&skipUnsupportedAt(step,actual,device,step.pos().relative(direction),supportIsAir,receipt);
        }
        boolean skipUnsupportedAt(Step step, BlockState actual, boolean device, BlockPos support, boolean supportIsAir,
                                  RealtyInventoryMaterials.PlacementReceipt receipt) {
            var first=RealtyAttachmentSupport.direction(step.after());
            var second=RealtyAttachmentSupport.secondDirection(step.after());
            if(first==null || !(support.equals(step.pos().relative(first))||second!=null&&support.equals(step.pos().relative(second))))return false;
            boolean wall=RealtyAttachmentSupport.wallAttachment(step.after());
            if (restoredManifest || receipt!=RealtyInventoryMaterials.PlacementReceipt.NONE || device
                    || !(actual.isAir() || wall && actual==step.before()) || (!supportIsAir && !wall)
                    || attachmentSupports.planned(support)||cursor>=steps.size() || !step.equals(stepAt(cursor)) || !eligibleUnsupported(step)) return false;
            skippedUnsupported.set(cursor);advanceSkipped();waitingSite=null;waitingMaterials=false;
            return true;
        }

        void advanceSkipped() {
            var state = afterAt(cursor);
            skipped.set(cursor++);
            skippedCount++;
            if (upgrade != null) skippedSinceUpgrade++;
            if (state.isAir()) {
                skippedClears++;
                if (upgrade != null) skippedClearsSinceUpgrade++;
            } else skippedUnits.merge(state.getBlock(),RealtyBlockMaterial.units(state),Math::addExact);
        }

        boolean eligibleExisting(Step step) {
            return exactAccounting && (RealtyFirePlacement.fire(step.after()) ? freeFireStep(step) : full && eligibleSatisfiedExisting(step));
        }

        boolean freeFireStep(Step step){
            return intoConfirmedAir(step) && RealtyFirePlacement.fire(step.after()) && step.cost()-laborRate==1
                    && !stockItems.containsKey(step.after().getBlock());
        }

        boolean trySatisfyExisting(Step step, BlockState observed, boolean hasBlockEntity,
                                   RealtyInventoryMaterials.PlacementReceipt receipt) {
            if (cursor>=steps.size() || !step.equals(stepAt(cursor)) || restoredManifest || receipt != RealtyInventoryMaterials.PlacementReceipt.NONE
                    || !eligibleExisting(step) || hasBlockEntity
                    || research.unreleased(cursor)
                    || !((observed.isAir() || looseFlow(observed)) && step.after().isAir() || placementMatches(step.after(), observed))) return false;
            satisfiedExisting.set(cursor);
            advanceSkipped();
            waitingSite=null; waitingMaterials=false;
            return true;
        }

        boolean eligibleWaivedBreak(Step step) {
            return full && exactAccounting && eligibleMissingReplacement(step)
                    && !stockItems.containsKey(step.after().getBlock());
        }

        boolean mayWaiveBreak(Step step, BlockState observed, boolean hasEntity,
                              RealtyInventoryMaterials.PlacementReceipt receipt) {
            return receipt==RealtyInventoryMaterials.PlacementReceipt.NONE && !restoredManifest && !hasEntity
                    && (observed.isAir() || looseFlow(observed)) && eligibleWaivedBreak(step);
        }

        boolean freeWaterStep(Step step) {
            return exactAccounting && laborRate>0 && step.before().is(Blocks.AIR) && step.after().is(Blocks.WATER)
                    && step.cost()==laborRate && step.breakFee()==0 && !stockItems.containsKey(Blocks.WATER);
        }

        boolean mayPlaceIntoFlow(Step step, BlockState observed, boolean hasBlockEntity,
                                 RealtyInventoryMaterials.PlacementReceipt receipt) {
            // A flowing vanilla liquid is not a new solid, source or device. Existing stock/research/protection
            // checks still cover the frozen target, including an intended source that must actually be placed.
            return receipt==RealtyInventoryMaterials.PlacementReceipt.NONE && !hasBlockEntity && intoConfirmedAir(step,true)
                    && (looseFlow(observed) || step.before().is(Blocks.CAVE_AIR) && observed.is(Blocks.AIR)) && observed!=step.after();
        }

        boolean mayEmbedWaterSource(Step step, BlockState observed, boolean hasBlockEntity,
                                    RealtyInventoryMaterials.PlacementReceipt receipt) {
            // Waterlogged blocks, or the water phase before aquatic plants, can generate a new
            // source in a later frozen AIR cell. The quoted wet vanilla target retains that exact
            // source fluid. This is not permission to remove it; dry targets, lava, devices and
            // recovery receipts stay strict.
            return receipt==RealtyInventoryMaterials.PlacementReceipt.NONE && !hasBlockEntity && intoConfirmedAir(step)
                    && retainsWaterSource(observed,step.after());
        }

        boolean intoConfirmedAir(Step step){return intoConfirmedAir(step,false);}

        // Only the live transient-flow placement gate can accept native cave air. Saved no-work,
        // support skips, retained sources and all receipt inference still require ordinary AIR.
        private boolean intoConfirmedAir(Step step,boolean allowCave){
            return exactAccounting && laborRate>0 && (step.before().is(Blocks.AIR) || allowCave && step.before().is(Blocks.CAVE_AIR)) && step.breakFee()==0
                    && step.cost()>=laborRate && !step.after().isAir() && !RealtyTechnicalBlocks.unsupportedOutput(step.after());
        }

        boolean frozenFlowStep(Step step){
            // No re-quote while a frozen order is in progress. A skipped flow may include a nonzero old material price.
            return intoConfirmedAir(step) && looseFlow(step.after()) && !stockItems.containsKey(step.after().getBlock());
        }

        boolean trySatisfyFluid(BlockState observed, boolean hasBlockEntity,
                                RealtyInventoryMaterials.PlacementReceipt receipt) {
            if (receipt!=RealtyInventoryMaterials.PlacementReceipt.NONE || hasBlockEntity || cursor>=steps.size()) return false;
            Step step=stepAt(cursor);
            boolean plantWater=waterSatisfiedByPlant(step.after(),observed,hasBlockEntity);
            if (plantWater && !freeWaterStep(step)) return false;
            if (step.after()!=observed && !(waterSource(step.after())&&waterSource(observed)) && !plantWater) return false;
            if(freeWaterStep(step))satisfiedWater.set(cursor); // preserve v15 identity, including free water sources
            else if(frozenFlowStep(step))satisfiedFlow.set(cursor);
            else return false; // an exact lava source has value; never claim it as our placement
            advanceSkipped(); // no setBlock, first-placement fee proof, inventory consumption or labor
            waitingMaterials=false; waitingSite=null;
            return true;
        }

        int stockRemaining(Block block) {
            return Math.max(0, materials.remainingUnits(BuiltInRegistries.BLOCK.getKey(block))-skippedUnits.getOrDefault(block,0));
        }

        int awaitingStock(Block block, int available) {
            return Math.max(0,stockRemaining(block)-skipBudget.getOrDefault(block,0)-available);
        }

        boolean trySkip(Block block, int reserved) {
            if (!stockItems.containsKey(block) || cursor>=steps.size()) return false;
            var state=afterAt(cursor);
            if(state.getBlock()!=block || reserved<0)return false;
            int shortage=RealtyBlockMaterial.units(state)-reserved;
            int remaining=skipBudget.getOrDefault(block,0);
            if(shortage<=0 || remaining<shortage)return false;
            // Do not debit a partial stack or place a partial state. Retain all reserved items.
            if (remaining == shortage) skipBudget.remove(block); else skipBudget.put(block,remaining-shortage);
            advanceSkipped();
            waitingMaterials=false;
            return true;
        }

        boolean multiUnitStock() {
            return materials!=null && stockItems.keySet().stream()
                    .anyMatch(block->materials.multiUnit(BuiltInRegistries.BLOCK.getKey(block)));
        }

        void useStock(Set<String> ids) {
            stockItems = RealtyInventoryMaterials.resolve(ids);
            stockIds = Set.copyOf(ids);
        }
        final RealtyAttachmentSupport.Index attachmentSupports;
        final UUID request, owner;
        final RealtyPlacementRange range;
        final ResourceKey<Level> dimension;
        final boolean fast, full, breakdownKnown, exactAccounting;
        final RealtySpeed placementSpeed; // null for orders frozen before the five-speed menu
        final long total, timeMs, laborRate, totalBreakFee, orderFee;
        final RealtyOrderMaterials.Accumulator materials;
        final int clears;
        final String name;
        final List<Step> steps;
        final it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap bedIndices=new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap(0);
        Step mateStep(Step step){
            int index=bedIndices.get(RealtyContainerRemoval.mate(step.pos(),step.before()).asLong());return index<0?null:steps.get(index);
        }
        int mateIndex(Step mate){return dependencies.logical(research.logicalIndex(bedIndices.get(mate.pos().asLong())));}
        boolean mateDone(Step mate){int i=mateIndex(mate);return i<cursor && !skipped.get(i);}
        RealtyBuildPace pace;
        long spent, spentBreakFee;
        int cursor, cleared, retryTick;
        int worldSavedCursor, checkpointClock;
        // Only a loaded ACTIVE stock order can enter this quarantine. A new job keeps normal obstruction semantics.
        boolean restoredStock, holdPublished;
        int holdStep = -1;
        int railHoldStep = -1; // v19: a mismatching new rail could not be safely rolled back
        boolean railHoldDurable;
        final RealtyConstructionNotice.Gate notices = new RealtyConstructionNotice.Gate();
        long retryHoldAt;
        boolean checkpointClockStarted;
        int verifiedFeeStep = -1;
        boolean abort, checkpoint, funded, feeProofDurable, feeCaptured;
        Job(UUID request, UUID owner, ResourceKey<Level> dimension, boolean fast, long total, List<Step> steps,
            String name, long timeMs, long laborRate, boolean full, boolean breakdownKnown, RealtyPlacementRange range) {
            this(request, owner, dimension, fast, total, steps, name, timeMs, laborRate, full, breakdownKnown, range,
                    0, false);
        }
        Job(UUID request, UUID owner, ResourceKey<Level> dimension, boolean fast, long total, List<Step> steps,
            String name, long timeMs, long laborRate, boolean full, boolean breakdownKnown, RealtyPlacementRange range,
            long orderFee, boolean exactAccounting) {
            this(request, owner, dimension, fast, total, steps, name, timeMs, laborRate, full, breakdownKnown, range,
                    orderFee, exactAccounting, null);
        }
        Job(UUID request, UUID owner, ResourceKey<Level> dimension, boolean fast, long total, List<Step> steps,
            String name, long timeMs, long laborRate, boolean full, boolean breakdownKnown, RealtyPlacementRange range,
            long orderFee, boolean exactAccounting, RealtySpeed placementSpeed) {
            if (placementSpeed != null && (!exactAccounting || !placementSpeed.matchesFrozenRate(laborRate)
                    || fast != initialFastFlag(placementSpeed)))
                throw new IllegalArgumentException("Invalid realty placement speed terms");
            this.placementSpeed = placementSpeed;
            this.range = range;
            this.request = request; this.owner = owner; this.dimension = dimension; this.fast = fast; this.full = full;
            this.pace = placementSpeed == null ? new RealtyBuildPace(RealtyLabor.speedForFrozenRate(laborRate, fast))
                    : new RealtyBuildPace(placementSpeed);
            this.laborRate = laborRate; this.breakdownKnown = breakdownKnown;
            this.total = total;
            this.steps = range!=null && steps.size()>=RealtyPackedPlan.THRESHOLD
                    ? RealtyPackedPlan.fromSorted(steps) : List.copyOf(steps);
            attachmentSupports=RealtyAttachmentSupport.Index.build(this.steps);
            bedIndices.defaultReturnValue(-1);
            if(this.steps instanceof RealtyPackedPlan packed)packed.indexRemovedBeds(bedIndices);
            else for(int i=0;i<this.steps.size();i++){var s=this.steps.get(i);if(RealtyContainerRemoval.bed(s.before()))bedIndices.put(s.pos().asLong(),i);}
            // On restore reconstruct approval from the immutable verified plan, never from current terrain.
            for(var i=bedIndices.values().iterator();i.hasNext();){var s=this.steps.get(i.nextInt());var mate=mateStep(s);
                if(mate==null || mate.before()!=RealtyContainerRemoval.mateState(s.before()))throw new IllegalArgumentException("Unpaired frozen bed");}
            this.name = name; this.timeMs = timeMs;
            this.materials = exactAccounting ? new RealtyOrderMaterials.Accumulator() : null;
            if (this.steps instanceof RealtyPackedPlan packed) {
                var totals=packed.aggregate(packed.size(),materials,laborRate,false);
                if(totals.costs()!=total) throw new IllegalArgumentException("Inconsistent realty plan total");
                this.clears=totals.clears(); this.totalBreakFee=totals.fees();
            } else {
                this.clears = (int)steps.stream().filter(step -> step.after().isAir()).count();
                this.totalBreakFee = steps.stream().mapToLong(Step::breakFee).sum();
                if (materials != null) for (Step step : steps)
                    materials.plan(step.after(), step.cost(), laborRate, step.breakFee());
            }
            this.orderFee = orderFee;
            this.exactAccounting = exactAccounting;
            if (exactAccounting && (range == null || !breakdownKnown || laborRate <= 0))
                throw new IllegalArgumentException("Invalid exact realty accounting");
            if (orderFee != 0 && (!exactAccounting || orderFee != RealtyWallet.ORDER_FEE_CENTS || clears == steps.size()))
                throw new IllegalArgumentException("Invalid realty order fee");
            Math.addExact(total, orderFee);

        }
        void advance() { advance(false); }
        void advance(boolean waive) {
            Step step = stepAt(cursor);
            if (waive) {
                if (!eligibleWaivedBreak(step)) throw new IllegalStateException("Invalid realty replacement waiver");
                waivedBreak.set(cursor);
            }
            cursor++;
            spent = Math.addExact(spent, waive ? step.cost()-step.breakFee() : step.cost());
            spentBreakFee = Math.addExact(spentBreakFee, waive ? 0 : step.breakFee());
            if (step.after().isAir()) cleared++;
            if (materials != null) materials.advance(step.after(), step.cost(), laborRate, step.breakFee());
        }
        boolean proveFirstPlacement(int stepIndex, BlockState observed) {
            if (orderFee == 0 || verifiedFeeStep >= 0 || stepIndex < 0 || stepIndex != cursor - 1 || skipped.get(stepIndex)) return false;
            BlockState desired = afterAt(stepIndex);
            if (desired.isAir() || !placementMatches(desired, observed)) return false;
            verifiedFeeStep = stepIndex;
            return true;
        }
        boolean legacySpeedPending(){return upgrade != null && (!upgrade.applied() || !speedValidated);}
        boolean speedPending() { return legacySpeedPending() || validatedRetunes<retunes.size(); }
        boolean canRetune(){return funded&&manualPause&&exactAccounting&&!abort&&!checkpoint&&!speedPending()
                &&remainingSolids()>0&&retunes.size()<MAX_RETUNES;}
        int placedSolids(){return cursor-cleared-skippedCount;}
        long currentRate(){
            if(validatedRetunes>0)return retunes.get(validatedRetunes-1).to();
            return upgrade!=null&&upgrade.applied()&&speedValidated?acceleratedRate():laborRate;
        }
        RealtySpeed currentMode(){
            if(validatedRetunes>0)return retunes.get(validatedRetunes-1).speed();
            return upgrade!=null&&upgrade.applied()&&speedValidated?(placementSpeed==null?null:RealtySpeed.FAST):placementSpeed;
        }
        long plannedRetune(){long amount=0;for(int i=0;i<validatedRetunes;i++)amount=Math.addExact(amount,retunes.get(i).delta());return amount;}
        long spentRetune(){long amount=0;for(int i=0;i<validatedRetunes;i++)amount=Math.addExact(amount,retunes.get(i).spentDelta(placedSolids()));return amount;}
        boolean canAccelerate() {
            return funded && manualPause && !abort && !checkpoint && !fast && upgrade == null && retunes.isEmpty()
                    && acceleratedRate() > laborRate && laborRate > 0 && remainingSolids() > 0;
        }
        int processedSolids() { return cursor - cleared - skippedClears; }
        int remainingSolids() { return steps.size() - clears - processedSolids(); }
        long acceleratedRate() {
            if (placementSpeed == null) return RealtyLabor.fastRateForOrdinary(laborRate);
            // This is the retired one-way acceleration receipt, not the current five-speed retune.
            return placementSpeed == RealtySpeed.NORMAL ? (laborRate==RealtySpeed.NORMAL.cents(true)?RealtySpeed.FAST.cents(true):RealtySpeed.PREVIOUS_FAST_CENTS) : 0L;
        }
        long speedDelta() { return acceleratedRate() - laborRate; }
        long speedTotal() { return (long)(steps.size() - clears - upgrade.solidsBefore()) * speedDelta(); }
        boolean effectiveFast() {
            if(validatedRetunes>0)return initialFastFlag(currentMode());
            return fast || (upgrade != null && upgrade.applied() && speedValidated);
        }
        boolean strictPlacement() { return exactAccounting || upgrade != null; }
        void installUpgradedPace() {
            pace = placementSpeed == null ? new RealtyBuildPace(RealtyLabor.speedForFrozenRate(acceleratedRate(), true))
                    : new RealtyBuildPace(20); // old acceleration receipts retain their original terms
        }
        String activeStatus() {
            if (abort) return "refund_pending";
            if (speedPending()) return "speed_pending";
            if (manualPause) return "paused_by_player";
            if (waitingSite != null) return waitingSite;
            if (waitingMaterials) return "waiting_materials";
            if (cursor == 0) return "waiting";
            return cursor == cleared ? "clearing" : "in_progress";
        }
        Order order(String status) {
            long captured = feeCaptured ? orderFee : 0;
            boolean upgraded = upgrade != null && upgrade.applied() && speedValidated;
            long surcharge = upgraded ? speedTotal() : 0;
            long usedSurcharge = upgraded ? (long)(processedSolids() - upgrade.solidsBefore() - (skippedSinceUpgrade-skippedClearsSinceUpgrade)) * speedDelta() : 0;
            surcharge=Math.addExact(surcharge,plannedRetune());
            usedSurcharge=Math.addExact(usedSurcharge,spentRetune());
            return new Order(request, name, status, cursor-skippedCount, steps.size(), total + captured + surcharge,
                    spent + captured + usedSurcharge, total + surcharge - spent - usedSurcharge, timeMs, laborRate,
                    clears, cleared, breakdownKnown ? totalBreakFee : -1,
                    breakdownKnown ? spentBreakFee : -1, orderFee, captured, surcharge, usedSurcharge,
                    effectiveFast(), canRetune());
        }
    }

    enum FullAction {
        NONE, PLACE, OVERWRITE, CLEAR;
        static FullAction at(boolean beforeAir, boolean afterAir, boolean same) {
            if (same || (beforeAir && afterAir)) return NONE;
            return afterAir ? CLEAR : beforeAir ? PLACE : OVERWRITE;
        }
        boolean removesBlock() { return this == OVERWRITE || this == CLEAR; }
    }

    /** A read-only diagnosis; block is the known existing block, or the invalid output for unsafe_output. */
    public record Blocker(String reason, BlockPos pos, Block block, List<Identifier> unstudied, int unstudiedCount) {
        public Blocker(String reason, BlockPos pos, Block block) {
            this(reason, pos, block, List.of(), 0);
        }
        public Blocker {
            if (pos != null) pos = pos.immutable();
            unstudied = List.copyOf(unstudied);
        }
    }

    static Set<Item> researchItems(List<LitematicReader.Cell> placements) {
        Set<Item> items = new HashSet<>();
        for (var cell : placements) {
            var material = RealtyBlockMaterial.of(cell.state());
            if (material != null) material.addResearchItems(items);
        }
        return items;
    }

    private static Set<Item> purchasedMaterials(RealtyQuote.Quote quote, Set<Item> materials) {
        if (quote.stockBlocks().isEmpty()) return materials;
        var purchased = new HashSet<>(materials);
        purchased.removeAll(RealtyInventoryMaterials.resolve(quote.stockBlocks()).values());
        return purchased;
    }

    static Blocker researchBlocker(ServerPlayer player, Set<Item> materials) {
        if (materials.isEmpty()) return null;
        // The construction-only bell value must not require learning a non-existent shop offer.
        if (materials.contains(Items.BELL) && com.sss.cryptoeconomy.ShopMaterialPrice.realtyCents(player.level().getServer(),Items.BELL,1)==null) {
            materials = new HashSet<>(materials);
            materials.remove(Items.BELL);
            if (materials.isEmpty()) return null;
        }
        var missing = ShopResearch.missingMaterials(player, materials);
        return missing.count() == 0 ? null
                : new Blocker("materials_unstudied", null, null, missing.sample(), missing.count());
    }

    // Inventory-supplied blocks never require paid research. Potted plants require both shop ingredients.
    static List<Item> missingResearch(ServerPlayer player, Block block, boolean inventory){
        if(inventory)return List.of();
        var material=RealtyBlockMaterial.of(block.defaultBlockState());
        if(material==null||material.bucketContents())return List.of();
        if(material.fixedCents()!=null&&material.first()==Items.BELL&&com.sss.cryptoeconomy.ShopMaterialPrice.realtyCents(player.level().getServer(),material.first(),1)==null)
            return List.of(); // construction-only fallback (bell)
        var missing=new ArrayList<Item>(2);
        if(!ShopResearch.knowsMaterial(player,material.first()))missing.add(material.first());
        if(material.second()!=null&&!ShopResearch.knowsMaterial(player,material.second()))missing.add(material.second());
        return missing;
    }

    static Result rejectResearch(Blocker blocker) {
        DiagnosticProbe.reject("realty","server_action",RealtyPlacementFeedback.diagnosticCode(blocker.reason()));
        return new Result(false, blocker.reason(), 0, 0, null, blocker);
    }

    static Preflight researchAdmission(ServerPlayer player, RealtyQuote.Quote quote, Set<Item> materials) {
        // Preserve the more fundamental "no price" / overflow diagnostic for an unpurchasable quote.
        var blocker = quote.unavailable().isEmpty() ? researchBlocker(player, purchasedMaterials(quote,materials)) : null;
        return new Preflight(quote, false, null, blocker); // an advisory, never permission to place an unstudied block
    }

    /** All positions are read on the integrated server, from chunks already loaded in range. */
    private record Site(List<RealtyQuote.SiteCell> changes, List<LitematicReader.Cell> placements,
                        int clears, int replaced, String error, Blocker blocker) {
        static Site invalid(String error, String reason, BlockPos pos, Block block) {
            return new Site(List.of(), List.of(), 0, 0, error, new Blocker(reason, pos, block));
        }
        static Site blocked(String reason, BlockPos pos, Block block) {
            return invalid(RealtyChunkReadiness.terrainIssue(reason) ? reason : "blocked", reason, pos, block);
        }
    }

    private RealtyBuild() {}

    private static boolean initialFastFlag(RealtySpeed speed) {
        return speed == RealtySpeed.FAST || speed == RealtySpeed.VERY_FAST || speed == RealtySpeed.INSTANT;
    }

    /**
     * Called on the integrated server thread with the absolute positions seen in the preview.
     * Each new confirmation owns a UUID, and retries must reuse that UUID.
     */
    static Result start(ServerPlayer player, Offer offer, BlockPos origin, UUID request, List<LitematicReader.Cell> cells,
                        RealtySpeed speed, boolean replace, boolean full, List<BlockPos> clearPositions,
                        RealtyQuote.Quote expected, String name) {
        var prior = startGate(player,request,expected);
        if (prior != null) return prior;
        Site site = inspect(player, offer, origin, cells, replace, full, clearPositions, true);
        if (site.error() != null) return reject(site.error());
        long laborRate = speed.cents(player);
        RealtyQuote.PricedQuote pricing = RealtyQuote.calculateDetailed(player, site.placements(), laborRate);
        if ((replace || full) && !sameConfirmedSite(expected.confirmedSite(), site.changes())) return reject("quote_changed");
        RealtyQuote.Quote actual = RealtyQuote.withOrderFee(full
                ? RealtyQuote.fullQuote(pricing.quote(), site.clears(), site.replaced(), expected.confirmedSite())
                : replace ? RealtyQuote.withConfirmedSite(pricing.quote(), expected.confirmedSite()) : pricing.quote());
        if (!actual.equals(expected)) return reject("quote_changed");
        if (!actual.unavailable().isEmpty() || actual.blocks() != site.changes().size() || actual.total() <= 0)
            return reject("unavailable");

        var lockedCounts=new HashMap<Block,Integer>();
        var locked=new HashMap<Block,Boolean>();
        var stock=RealtyInventoryMaterials.resolve(actual.stockBlocks());

        var plan = new ArrayList<Step>(site.changes().size());
        long sum = 0;
        for (var target : site.changes()) {
            Long base = target.after().isAir() ? Long.valueOf(0) : pricing.cellCents().get(target.pos());
            if (base == null) return reject("unavailable");
            var action = FullAction.at(target.before().isAir(), target.after().isAir(), target.before() == target.after());
            long fee = full && action.removesBlock() ? RealtyQuote.REPLACEMENT_CENTS : 0;
            long cost = Math.addExact(base, fee);
            if (cost <= 0) return reject("unavailable");
            sum = Math.addExact(sum, cost);
            var block=target.after().getBlock();
            if(locked.computeIfAbsent(block,b->!missingResearch(player,b,stock.containsKey(b)).isEmpty()))
                lockedCounts.merge(block,1,Math::addExact);
            plan.add(new Step(target.pos(), target.before(), target.after(), cost, fee));
        }
        if (sum != actual.baseTotal()) return reject("unavailable");
        if (!RealtyLimits.snapshot().permits(offer.limits)) return reject("settings_changed");
        // Clear first, then supports and attachments, then source liquids, then aquatic plants.
        plan.sort(Comparator.comparingInt((Step s)->lockedCounts.containsKey(s.after().getBlock())?1:0)
                .thenComparingInt(step -> placementStage(step.after()))
                .thenComparingInt(s->lockedCounts.containsKey(s.after().getBlock())?BuiltInRegistries.BLOCK.getId(s.after().getBlock()):-1)
                .thenComparingInt(step -> step.pos().getY()).thenComparingLong(step -> step.pos().asLong()));
        return commitPlan(player, offer, request, speed, full, name, actual,
                RealtyDependencyOrder.orderNew(plan,RealtyResearchQueue.grouped(plan.size(),lockedCounts)), lockedCounts);
    }

    /** Re-check admission after a long survey; never start a second order or fund an abandoned quote. */
    static Result startGate(ServerPlayer player, UUID request, RealtyQuote.Quote expected) {
        if (!eligible(player) || request == null || expected == null) return reject("unavailable");
        MinecraftServer server = player.level().getServer();
        Store store = store(server);
        if (!store.healthy) return reject("unavailable");
        try {
            Order prior = store.history(player.getUUID()).find(request);
            if (prior != null) return new Result(true, prior.status(), prior.placed(), prior.blocks());
        } catch (IOException historyUnavailable) {
            LOG.warn("Realty order history is unavailable; new purchase not started", historyUnavailable);
            return reject("unavailable");
        }
        if (store.job != null) {
            Job current = store.job;
            if (request.equals(current.request) && player.getUUID().equals(current.owner)) {
                if (recoveryBlocked(current,player))return reject("waiting_recovery");
                return current.funded ? result(current, current.abort ? "refund_pending" : "started")
                        : reject("unavailable");
            }
            return reject("busy");
        }
        // Journal receipts survive the queue, so reopening a confirmation cannot place a second time.
        var debit=GameWallet.receiptStatus(server,player.getUUID(),receipt(request,"debit"));
        if(debit==GameWallet.ReceiptStatus.UNAVAILABLE)return reject("unavailable");
        if(debit==GameWallet.ReceiptStatus.APPLIED){
            var refund=GameWallet.receiptStatus(server,player.getUUID(),receipt(request,"refund"));
            if(refund==GameWallet.ReceiptStatus.UNAVAILABLE)return reject("unavailable");
            return new Result(true, refund==GameWallet.ReceiptStatus.APPLIED?"cancelled":"completed",0,expected.blocks());
        }
        // Old receipts, active orders and cancellation keep working without the new app fee.
        if (!RealtyAccessSettings.appEnabled()) return reject("unavailable");
        if (!RealtyAccess.unlocked(player)) return reject("access_locked");
        return null;
    }

    static Result commitPlan(ServerPlayer player, Offer offer, UUID request, RealtySpeed speed, boolean full, String name,
                             RealtyQuote.Quote actual, List<Step> plan, Map<Block,Integer> lockedCounts) {
        // Shared by both flows, including after the large plan's worker hands it back.
        if (!currentOffer(player, offer)) return reject("unavailable");
        MinecraftServer server = player.level().getServer();
        Store store = store(server);
        long frozenRate=speed.cents(player);
        if(actual.labor()!=Math.multiplyExact((long)actual.placementCount(),frozenRate))return reject("quote_changed");
        var job = new Job(request, player.getUUID(), player.level().dimension(), initialFastFlag(speed), actual.baseTotal(), plan,
                 cleanName(name), System.currentTimeMillis(), frozenRate, full, true, offer.range, actual.orderFee(), true, speed);
        job.deferPistons=pistonPlan(plan);
        job.useStock(actual.stockBlocks());
        job.research=RealtyResearchQueue.grouped(plan.size(),lockedCounts);
        if(job.deferPistons&&(store.pistons==null||!store.pistons.beginOrder(request)))return reject("unavailable");
        try {
            // Write the placement plan before the durable wallet operation; an orphan intent never starts.
            store.write(job);
            store.job = job;
        } catch (CheckpointTooLarge tooLarge) {
            return reject("checkpoint_too_large");
        } catch (IOException writeFailure) {
            LOG.error("Cannot save realty placement intent", writeFailure);
            return reject("unavailable");
        }
        if (!RealtyLimits.snapshot().permits(offer.limits)) {
            // No debit has been attempted. On exceptional cleanup failure, the normal unpaid-intent
            // reconciliation will remove this manifest; it cannot start without its wallet receipt.
            try {
                if(!job.deferPistons||store.pistons==null||store.pistons.discardUnfunded(job.request))store.clear();
            }
            catch (IOException cleanup) { LOG.warn("Cannot remove stale unpaid realty intent", cleanup); }
            return reject("settings_changed");
        }
        UUID debit = receipt(request, "debit");
        boolean paid = job.orderFee == 0
                ? RealtyWallet.debit(server, job.owner, debit, BigInteger.valueOf(job.total))
                : RealtyWallet.fundOrder(server, job.owner, job.request, debit, BigInteger.valueOf(job.total));
        if (!paid) {
            // Ambiguous ledger failures must leave the intent for read-only receipt reconciliation.
            if (reconcile(server, store)) return purchased(job, actual);
            return reject("funds_or_wallet");
        }
        job.funded = true;
        endOffer(player, offer);
        return purchased(job, actual);
    }

    public record AchievementStats(long completed,BigInteger spent){}
    public static AchievementStats achievementStats(ServerPlayer player){
        try{
            var totals=store(player.level().getServer()).history(player.getUUID()).achievementTotals();
            return new AchievementStats(totals.completed(),totals.spent());
        }catch(IOException unavailable){return new AchievementStats(0,BigInteger.ZERO);}
    }

    /** Recent terminal orders plus the single current order, visible only to its authenticated owner. */
    public static List<Order> orders(ServerPlayer player) {
        if (!eligible(player)) return List.of();
        Store store = store(player.level().getServer());
        var owner = player.getUUID();
        var rows = new ArrayList<Order>();
        RealtyOrderHistory history = null;
        try { history = store.history(owner); }
        catch (IOException unavailable) { LOG.debug("Cannot read realty order history", unavailable); }
        Job job = store.job;
        if (job != null && job.owner.equals(owner) && (history == null || history.find(job.request) == null)) {
            if (recoveryBlocked(job,player) || job.funded
                    || !job.exactAccounting && GameWallet.hasApplied(player.level().getServer(), owner, receipt(job.request, "debit")))
                rows.add(job.order(orderStatus(job,player)));
        }
        if (history != null) rows.addAll(history.recent());
        return List.copyOf(rows);
    }

    private static RealtyInventoryMaterials.PlacementReceipt placementReceipt(Job job, ServerPlayer player) {
        if (job.stockItems.isEmpty())return RealtyInventoryMaterials.PlacementReceipt.NONE;
        var target=job.cursor<job.steps.size() ? job.afterAt(job.cursor) : null;
        var item=target==null ? null : job.stockItems.get(target.getBlock());
        return RealtyInventoryMaterials.receiptState(player.getPersistentData(),job.request,job.cursor,item,
                item==null ? 0 : RealtyBlockMaterial.units(target));
    }

    static boolean unprovenStockAfter(boolean restored, boolean stock,
                                      RealtyInventoryMaterials.PlacementReceipt receipt,
                                      BlockState target, BlockState observed) {
        return restored && stock && receipt==RealtyInventoryMaterials.PlacementReceipt.NONE
                && !target.isAir() && placementMatches(target,observed);
    }

    private static boolean markUnprovenStock(Job job, RealtyInventoryMaterials.PlacementReceipt receipt, BlockState observed) {
        if (job.holdStep>=0) return true;
        if (!job.restoredStock || !job.funded || job.checkpoint || job.cursor>=job.steps.size()) return false;
        BlockState target=job.afterAt(job.cursor);
        if (!unprovenStockAfter(true,job.stockItems.containsKey(target.getBlock()),receipt,target,observed))return false;
        job.holdStep=job.cursor;
        return true;
    }

    /** Persist only an observed conflict; normal placements never write this gate. */
    private static void publishHold(Store store, Job job, java.util.function.BooleanSupplier saveWorld) throws IOException {
        if (job.holdPublished) return;
        if (job.holdStep < 0 || job.holdStep != job.cursor) throw new IOException("Invalid realty hold cursor");
        persistProgress(store,job,false,saveWorld);
        job.holdPublished=true;
    }

    private static boolean observeRestoredStock(Job job, ServerPlayer player, RealtyInventoryMaterials.PlacementReceipt receipt) {
        if (job.holdStep < 0) {
            if (!job.restoredStock || !job.funded || job.checkpoint || job.cursor>=job.steps.size()
                    || receipt!=RealtyInventoryMaterials.PlacementReceipt.NONE) return false;
            BlockState target=job.afterAt(job.cursor);
            if (!job.stockItems.containsKey(target.getBlock())) return false;
            if (player==null) return true;
            var level=player.level().getServer().getLevel(job.dimension);
            BlockPos pos=job.stepAt(job.cursor).pos();
            var chunk=level==null ? null : RealtyChunkReadiness.loadedChunk(level,pos);
            if (chunk==null) return true; // do not force-load or settle an uninspectable stock head
            if (!markUnprovenStock(job,receipt,chunk.getBlockState(pos))) return false;
        }
        if (!job.holdPublished && player!=null && (job.retryHoldAt==0 || System.nanoTime()-job.retryHoldAt>=0)) {
            job.retryHoldAt=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(2);
            var active=STORES.get(player.level().getServer());
            if (active!=null && active.job==job) try {
                publishHold(active,job,()->flushJobWorld(player.level().getServer(),job.dimension));
            } catch (IOException | RuntimeException error) {
                LOG.error("Cannot persist disputed realty step; keeping the live order on hold",error);
            }
        }
        return true;
    }

    private static boolean pistonRecoveryBlocked(Store store,Job job){
        return job.deferPistons&&job.funded&&(store.pistons==null||!store.pistons.canContinue(job.request,job.checkpoint));
    }

    private static boolean recoveryBlocked(Job job, ServerPlayer player) {
        if(job.railHoldStep>=0)return true;
        if(job.deferPistons&&player!=null){
            var store=STORES.get(player.level().getServer());
            if(store!=null&&store.job==job&&pistonRecoveryBlocked(store,job))return true;
        }
        if (player==null) return job.holdStep>=0 || !job.stockItems.isEmpty();
        var receipt=placementReceipt(job,player);
        return observeRestoredStock(job,player,receipt) || receipt!=RealtyInventoryMaterials.PlacementReceipt.NONE;
    }

    private static String orderStatus(Job job, ServerPlayer player) {
        if (recoveryBlocked(job,player)) return "waiting_recovery";
        if (!job.abort && !job.manualPause && !job.speedPending()
                && !player.level().dimension().equals(job.dimension)) return "waiting_dimension";
        return job.activeStatus();
    }

    /** A history-only action; do not remove a receipt until the active manifest has settled and cleared. */
    static boolean removeHistoryOrder(ServerPlayer player, UUID request) {
        if (!eligible(player) || request == null) return false;
        var store = store(player.level().getServer());
        if (!store.healthy || (store.job != null && request.equals(store.job.request))) return false;
        try {
            return store.history(player.getUUID()).remove(request);
        } catch (IOException unavailable) {
            LOG.warn("Cannot remove realty history order", unavailable);
            return false;
        }
    }

    /** Material records and active progress are visible only to the authenticated order owner. */
    public static boolean hasOrderMaterials(ServerPlayer player, UUID request) {
        if (!eligible(player) || request == null) return false;
        var store = store(player.level().getServer());
        var owner = player.getUUID();
        var job = store.job;
        if (job != null && job.funded && owner.equals(job.owner) && request.equals(job.request))
            return job.materials != null;
        try { return store.history(owner).hasMaterials(request); }
        catch (IOException unavailable) { return false; }
    }

    public static RealtyOrderMaterials.Snapshot orderMaterials(ServerPlayer player, UUID request) {
        if (!eligible(player) || request == null) return null;
        var store = store(player.level().getServer());
        var owner = player.getUUID();
        var job = store.job;
        if (job != null && job.funded && owner.equals(job.owner) && request.equals(job.request))
            return job.materials == null ? null : job.materials.snapshot();
        try { return store.history(owner).materials(request); }
        catch (IOException unavailable) { return null; }
    }

    /** Read-only snapshot of the exact next inventory item, limited to the active order owner. */
    record WaitingOrderItem(Item item, int count) {}

    static WaitingOrderItem waitingOrderItem(ServerPlayer player, UUID request) {
        if (!eligible(player) || request == null) return null;
        var store = store(player.level().getServer());
        var job = store.job;
        if (!store.healthy || job == null || !job.funded || !player.getUUID().equals(job.owner)
                || !request.equals(job.request) || !"waiting_materials".equals(orderStatus(job,player))
                || job.cursor >= job.steps.size())
            return null;
        var block = job.afterAt(job.cursor).getBlock();
        var item = job.stockItems.get(block);
        if(job.materials==null)return null;
        if(item==null){
            var study=missingResearch(player,block,false);
            return study.isEmpty()?null:new WaitingOrderItem(study.get(0),job.materials.remainingUnits(BuiltInRegistries.BLOCK.getKey(block)));
        }
        int missing = job.awaitingStock(block, RealtyInventoryMaterials.reserved(player.getPersistentData(),item));
        return missing > 0 ? new WaitingOrderItem(item, missing) : null;
    }

    record MissingMaterial(Block block, Item item, int count, int reserved, int required, int available, int capacity, boolean needsStudy) {
        MissingMaterial(Block b, Item i,int n,int r,int required,int a,int c){this(b,i,n,r,required,a,c,false);}
        int depositable(){return needsStudy?0:Math.min(count,Math.min(available,capacity));}
    }

    private static Job activeStockOrder(ServerPlayer player, UUID request) {
        if(!eligible(player)||request==null)return null;
        var store=store(player.level().getServer());
        var job=store.job;
        return store.healthy&&job!=null&&job.funded&&!job.abort&&!job.checkpoint&&!job.speedPending()
                &&job.cursor<job.steps.size()&&request.equals(job.request)&&player.getUUID().equals(job.owner)
                &&job.materials!=null&&!recoveryBlocked(job,player)?job:null;
    }

    static List<MissingMaterial> missingMaterials(ServerPlayer player, UUID request) {
        var job=activeStockOrder(player,request);
        if(job==null)return List.of();
        return missingMaterials(player,job);
    }

    private static List<MissingMaterial> missingMaterials(ServerPlayer player,Job job) {
        var rows=new ArrayList<MissingMaterial>();
        var inventory=job.stockItems.isEmpty()?Map.<Item,Integer>of():RealtyInventoryMaterials.availableCounts(player.getInventory());
        var data=player.getPersistentData();
        job.stockItems.forEach((block,item)->{
            int reserved=RealtyInventoryMaterials.reserved(data,item);
            int missing=job.awaitingStock(block,reserved);
            if(missing>0)rows.add(new MissingMaterial(block,item,missing,reserved,reserved+missing,
                    inventory.getOrDefault(item,0),RealtyInventoryMaterials.remainingCapacity(data,item)));
        });
        for(var id:job.materials.blockIds()){
            var block=BuiltInRegistries.BLOCK.getValue(id);
            if(job.stockItems.containsKey(block))continue;
            int left=job.materials.remainingUnits(id);if(left<=0)continue;
            for(var item:missingResearch(player,block,false))rows.add(new MissingMaterial(block,item,left,0,left,0,0,true));
        }
        rows.sort(Comparator.comparing(row->BuiltInRegistries.BLOCK.getKey(row.block()).toString()));
        return List.copyOf(rows);
    }

    static Set<Identifier> unstudiedInOrder(ServerPlayer p,UUID id){
        var job=activeStockOrder(p,id);if(job==null)return Set.of();
        var out=new HashSet<Identifier>();
        for(var key:job.materials.blockIds())if(job.materials.remainingUnits(key)>0){
            var b=BuiltInRegistries.BLOCK.getValue(key);
            if(!job.stockItems.containsKey(b)&&!missingResearch(p,b,false).isEmpty())out.add(key);
        }
        return Set.copyOf(out);
    }

    /** Read-only owner-scoped counts for all inventory-supplied rows, including fully reserved rows. */
    static Map<Identifier,Integer> stockShortages(ServerPlayer player, UUID request) {
        var job=activeStockOrder(player,request);
        if(job==null)return Map.of();
        var data=player.getPersistentData();
        var result=new HashMap<Identifier,Integer>();
        job.stockItems.forEach((block,item)->result.put(BuiltInRegistries.BLOCK.getKey(block),
                job.awaitingStock(block,RealtyInventoryMaterials.reserved(data,item))));
        return Map.copyOf(result);
    }

    /** The UI cannot choose the item, quantity, or target order independently of this server snapshot. */
    static boolean depositMissing(ServerPlayer player, UUID request, List<MissingMaterial> confirmed) {
        if(confirmed==null || confirmed.isEmpty() || activeStockOrder(player,request)==null) return false;
        var fresh=missingMaterials(player,request);
        if(!fresh.equals(confirmed)) return false;
        var inventory=player.getInventory();
        var before=RealtyInventorySync.counts(inventory);
        int deposited=0;
        for(var row:fresh) if(row.depositable()>0)
            deposited+=RealtyInventoryMaterials.deposit(inventory,row.item(),
                    player.getPersistentData(),row.depositable());
        if(deposited<=0)return false;
        try {
            player.level().getServer().getPlayerList().saveAll();
        } finally {
            // The Realty laptop container has no inventory slots. BroadcastChanges alone
            // cannot synchronize them until it closes. Send the actual changed stacks now.
            for(var packet:RealtyInventorySync.changed(inventory,before))player.connection.send(packet);
        }
        return true;
    }

    static boolean allowSkipMissing(ServerPlayer player, UUID request, List<MissingMaterial> confirmed) {
        var job=activeStockOrder(player,request);
        if(job==null||confirmed.isEmpty()||!missingMaterials(player,request).equals(confirmed))return false;
        var previous=new HashMap<>(job.skipBudget);
        if(confirmed.stream().allMatch(MissingMaterial::needsStudy))return false;
        for(var row:confirmed)if(!row.needsStudy())job.skipBudget.merge(row.block(),row.count(),Math::addExact);
        try {
            persistProgress(player.level().getServer(),store(player.level().getServer()),job);
            return true;
        } catch(IOException|RuntimeException unavailable) {
            job.skipBudget=previous;
            LOG.warn("Cannot save realty material skip selection",unavailable);
            return false;
        }
    }

    /** Server-thread snapshot of names only. Displaying them never performs a wallet operation. */
    public static Map<UUID, RealtyWallet.HistoryBuilding> historyBuildings(ServerPlayer player) {
        if (!eligible(player)) return Map.of();
        Store store = store(player.level().getServer());
        var owner = player.getUUID();
        var result = new HashMap<UUID, RealtyWallet.HistoryBuilding>();
        try {
            for (Order order : store.history(owner).recent()) {
                rememberHistoryBuilding(result, owner, order, !"completed".equals(order.status()));
                rememberSpeedHistory(result, owner, order.name(), store.history(owner).speedHistory(order.id()));
            }
        } catch (IOException unavailable) { LOG.debug("Cannot read named realty history", unavailable); }
        Job job = store.job;
        if (job != null && job.owner.equals(owner)) {
            // Snapshot only the immutable charged amount and any finalized cancellation. The worker
            // still requires a matching typed ledger entry, so an unpaid intent is never shown.
            rememberHistoryBuilding(result, owner, job.order(job.activeStatus()), job.abort && job.checkpoint);
            rememberSpeedHistory(result, owner, job.name, speedHistory(job));
        }
        return Map.copyOf(result);
    }

    static void rememberHistoryBuilding(Map<UUID, RealtyWallet.HistoryBuilding> labels, UUID owner,
                                        Order order, boolean includeRefund) {
        String name = order.name();
        name = historyName(name);
        labels.putIfAbsent(RealtyWallet.historyId(owner, receipt(order.id(), "debit")),
                new RealtyWallet.HistoryBuilding(owner, true, order.charged() - order.orderFeeSpent() - order.speedExtra(), name, "build", null, null));
        if (order.speedExtra() > 0)
            labels.putIfAbsent(RealtyWallet.historyId(owner, receipt(order.id(), "speed_upgrade")),
                    new RealtyWallet.HistoryBuilding(owner, true, order.speedExtra(), name, "speed", null, null));
        if (order.orderFeeSpent() > 0)
            labels.putIfAbsent(RealtyWallet.orderFeeHistoryId(owner, order.id()),
                    new RealtyWallet.HistoryBuilding(owner, true, order.orderFeeSpent(), name, "fee", null, null));
        if (includeRefund && order.refund() > 0) {
            labels.putIfAbsent(RealtyWallet.historyId(owner, receipt(order.id(), "refund")),
                    new RealtyWallet.HistoryBuilding(owner, false, order.refund(), name,
                        "completed_partial".equals(order.status()) ? "skipped" : "cancelled".equals(order.status()) ? "cancelled" : null,
                        null, null));
        }
    }

    private static String historyName(String name) {
        return name == null || name.isBlank() || DEFAULT_NAME.equals(name) || "Unnamed".equalsIgnoreCase(name) ? null : name;
    }

    record HistorySpeed(UUID receipt, long cents, RealtySpeed from, RealtySpeed to) {}

    private static List<HistorySpeed> speedHistory(Job job) {
        var rows = new ArrayList<HistorySpeed>();
        RealtySpeed previous = job.placementSpeed;
        if (job.upgrade != null && job.upgrade.applied() && job.speedValidated) {
            var next = previous == null ? null : RealtySpeed.FAST;
            rows.add(new HistorySpeed(RealtyWallet.historyId(job.owner, receipt(job.request, "speed_upgrade")),
                    job.speedTotal(), previous, next));
            previous = next;
        }
        for (int i = 0; i < job.validatedRetunes; i++) {
            var change = job.retunes.get(i);
            if (change.delta() != 0)
                rows.add(new HistorySpeed(RealtyWallet.historyId(job.owner, receipt(job.request, "speed_change:" + change.token())),
                        change.delta(), previous, change.speed()));
            previous = change.speed();
        }
        return List.copyOf(rows);
    }

    private static void rememberSpeedHistory(Map<UUID, RealtyWallet.HistoryBuilding> labels, UUID owner,
                                             String name, List<HistorySpeed> rows) {
        for (var change : rows) {
            labels.put(change.receipt(), new RealtyWallet.HistoryBuilding(owner, change.cents() > 0,
                    Math.abs(change.cents()), historyName(name), "speed",
                    change.from() == null ? null : change.from().name(), change.to() == null ? null : change.to().name()));
        }
    }

    /** Non-destructive server-side control; a paused job keeps its frozen quote and paid state. */
    public static boolean setPaused(ServerPlayer player, UUID request, boolean pause) {
        if (!eligible(player) || request == null) return false;
        MinecraftServer server = player.level().getServer();
        Store store = store(server);
        Job job = store.job;
        if (!store.healthy || job == null || !job.owner.equals(player.getUUID()) || !request.equals(job.request)
                || !job.funded || job.abort || job.checkpoint || job.cursor >= job.steps.size()
                || recoveryBlocked(job,player))
            return false;
        if (job.manualPause == pause) return true;
        if (!reconcileSpeed(player.level().getServer(), store, job)) return false;
        job.manualPause = pause;
        try {
            persistProgress(server, store, job);
            job.pace.resetForResume();
            return true;
        } catch (IOException | RuntimeException error) {
            job.manualPause = !pause;
            LOG.warn("Cannot save realty pause state", error);
            return false;
        }
    }

    /** A quote contains only still unearned labor; materials, clearing and the first-placement fee are not repriced. */
    public record AccelerationQuote(long originalRemainingCents, long acceleratedRemainingCents,
                                   long extraCents, boolean affordable) {}
    static AccelerationQuote accelerationQuote(ServerPlayer player, UUID request) {
        if (!eligible(player) || request == null) return null;
        Store store = store(player.level().getServer());
        Job job = store.job;
        if (!store.healthy || job == null || !request.equals(job.request) || !job.owner.equals(player.getUUID())
                || !job.canAccelerate() || recoveryBlocked(job,player)) return null;
        long blocks = job.remainingSolids();
        long ordinary = blocks * job.laborRate, quick = blocks * job.acceleratedRate();
        long difference = quick - ordinary;
        try {
            Math.addExact(Math.addExact(job.total, job.orderFee), difference);
            var funds = GameWallet.availableAsync(player.level().getServer(), job.owner).join();
            if (funds == null) return null;
            boolean affordable = funds.compareTo(java.math.BigDecimal.valueOf(difference, 2)) >= 0;
            return new AccelerationQuote(ordinary, quick, difference, affordable);
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    static Result accelerate(ServerPlayer player, UUID request, long quotedExtraCents) {
        if (!eligible(player) || request == null || quotedExtraCents <= 0) return reject("unavailable");
        Store store = store(player.level().getServer());
        Job job = store.job;
        if (!store.healthy || job == null || !request.equals(job.request) || !job.owner.equals(player.getUUID()))
            return reject("unavailable");
        if (recoveryBlocked(job,player)) return reject("waiting_recovery");
        if (job.upgrade != null && job.upgrade.applied() && job.speedValidated)
            return job.speedTotal() == quotedExtraCents ? result(job, "speed_upgraded") : reject("quote_changed");
        if (job.speedPending()) return reject("speed_pending");
        if (!job.canAccelerate()||(job.placementSpeed==RealtySpeed.NORMAL&&job.laborRate==RealtySpeed.NORMAL.cents(true)&&!RealtySpeed.perk(player))) return reject("unavailable");
        long surcharge = (long)job.remainingSolids() * job.speedDelta();
        if (surcharge != quotedExtraCents) return reject("quote_changed");
        try {
            Math.addExact(Math.addExact(job.total, job.orderFee), surcharge);
            job.upgrade = new SpeedUpgrade(job.cursor, job.processedSolids(), false);
            // Absent a durable intent, never touch paid funds. Request remains paused even after activation.
            persistProgress(player.level().getServer(), store, job);
        } catch (IOException | RuntimeException failure) {
            job.upgrade = null;
            LOG.warn("Cannot save realty acceleration intent", failure);
            return reject("unavailable");
        }
        var state=RealtyWallet.applyUpgradeDebit(player.level().getServer(), job.owner, receipt(request, "speed_upgrade"), surcharge);
        String code=resolveUpgrade(player.level().getServer(), store, job, state);
        return "speed_upgraded".equals(code) ? result(job, code) : reject(code);
    }

    record SpeedChangeQuote(RealtySpeed target,long before,long after,long delta,int cursor,int revision,
                            boolean affordable,long estimateMillis) {}

    private static Job speedOrder(ServerPlayer player, UUID request){
        if(!eligible(player)||request==null)return null;
        var store=store(player.level().getServer());
        var job=store.job;
        return store.healthy&&job!=null&&request.equals(job.request)&&player.getUUID().equals(job.owner)
                &&job.canRetune()&&!recoveryBlocked(job,player)?job:null;
    }

    static RealtySpeed pausedSpeed(ServerPlayer player,UUID request){
        var job=speedOrder(player,request);return job==null?null:job.currentMode();
    }

    static RealtySpeedSnapshot speedPickerSnapshot(ServerPlayer player,UUID request){
        var job=speedOrder(player,request);if(job==null)return null;
        try {var paused=job.order("paused_by_player");return RealtySpeedSnapshot.order(job.steps.size()-job.cursor,job.remainingSolids(),job.currentMode(),job.currentRate(),paused.refund(),paused.orderFee()-paused.orderFeeSpent(),paused.charged(),RealtySpeedSnapshot.balance(player),RealtySpeed.perk(player));}
        catch(RuntimeException unavailable){return null;}
    }

    static SpeedChangeQuote speedChangeQuote(ServerPlayer player,UUID request,RealtySpeed target){
        var job=speedOrder(player,request);
        if(job==null||target==null||target==job.currentMode())return null;
        try{
            long before=Math.multiplyExact((long)job.remainingSolids(),job.currentRate());
            long after=Math.multiplyExact((long)job.remainingSolids(),target.cents(player));
            long delta=Math.subtractExact(after,before);
            var paused=job.order("paused_by_player");
            if(delta<0&&-delta>paused.refund())return null;
            adjustedChargeWithFee(paused,delta);
            boolean affordable=delta<=0;
            if(!affordable){
                var funds=GameWallet.availableAsync(player.level().getServer(),job.owner).join();
                if(funds==null)return null;
                affordable=funds.compareTo(java.math.BigDecimal.valueOf(delta,2))>=0;
            }
            long millis=RealtyBuildPace.previewSeconds(job.steps.size()-job.cursor,target)*1000L;
            return new SpeedChangeQuote(target,before,after,delta,job.cursor,job.retunes.size(),affordable,millis);
        }catch(RuntimeException unavailable){return null;}
    }

    // The order row omits a held first-placement fee. Reserve its headroom now even
    // before the first block; after capture, history and the completion total use long cents.
    static long adjustedChargeWithFee(Order order,long delta) {
        return Math.addExact(Math.addExact(order.charged(),delta),order.orderFee()-order.orderFeeSpent());
    }

    static Result changeSpeed(ServerPlayer player,UUID request,SpeedChangeQuote expected){
        if(expected==null)return reject("unavailable");
        var job=speedOrder(player,request);
        if(job==null)return reject("unavailable");
        var quote=speedChangeQuote(player,request,expected.target());
        if(quote==null||quote.delta()!=expected.delta()||quote.before()!=expected.before()
                ||quote.cursor()!=expected.cursor()||quote.revision()!=expected.revision())return reject("quote_changed");
        if(!quote.affordable())return reject("funds_or_wallet");
        var store=store(player.level().getServer());
        var change=new Retune(UUID.randomUUID(),expected.target(),job.cursor,job.placedSolids(),job.remainingSolids(),
                job.currentRate(),expected.target().cents(player),false);
        job.retunes.add(change);
        try{persistProgress(player.level().getServer(),store,job);}
        catch(IOException|RuntimeException unavailable){job.retunes.remove(job.retunes.size()-1);return reject("unavailable");}
        var payment=retunePayment(player.level().getServer(),job,change,true);
        if(!resolveRetune(player.level().getServer(),store,job,payment))return reject("speed_pending");
        return payment==RealtyWallet.UpgradePayment.APPLIED?result(job,"speed_upgraded"):reject("funds_or_wallet");
    }

    private static RealtyWallet.UpgradePayment retunePayment(MinecraftServer server,Job job,Retune change,boolean apply){
        return change.delta()==0?RealtyWallet.UpgradePayment.APPLIED:RealtyWallet.adjustSpeed(server,job.owner,
                receipt(job.request,"speed_change:"+change.token()),change.delta(),apply);
    }

    private static boolean resolveRetune(MinecraftServer server,Store store,Job job,RealtyWallet.UpgradePayment payment){
        int at=job.validatedRetunes;
        var change=job.retunes.get(at);
        if(payment==RealtyWallet.UpgradePayment.UNAVAILABLE)return false;
        boolean paid=payment==RealtyWallet.UpgradePayment.APPLIED;
        if(change.applied()&&!paid)return false;
        if(!change.applied()){
            if(paid)job.retunes.set(at,change.appliedChange());else job.retunes.remove(at);
            try{persistProgress(server,store,job);}
            catch(IOException|RuntimeException unavailable){
                if(paid)job.retunes.set(at,change);else job.retunes.add(at,change);
                return false;
            }
        }
        if(paid){job.validatedRetunes++;job.pace=new RealtyBuildPace(change.speed());}
        return true;
    }

    /** Recovery only inspects the exact receipt and never creates an unconfirmed adjustment. */
    private static boolean reconcileSpeed(MinecraftServer server, Store store, Job job) {
        if(!reconcileLegacySpeed(server,store,job))return false;
        while(job.validatedRetunes<job.retunes.size()){
            var change=job.retunes.get(job.validatedRetunes);
            if(!resolveRetune(server,store,job,retunePayment(server,job,change,false)))return false;
        }
        return true;
    }

    private static boolean reconcileLegacySpeed(MinecraftServer server,Store store,Job job){
        if (!job.legacySpeedPending()) return true;
        var state=RealtyWallet.inspectUpgradeDebit(server, job.owner, receipt(job.request, "speed_upgrade"), job.speedTotal());
        return !"speed_pending".equals(resolveUpgrade(server, store, job, state));
    }

    private static String resolveUpgrade(MinecraftServer server, Store store, Job job, RealtyWallet.UpgradePayment state) {
        var before = job.upgrade;
        if (state == RealtyWallet.UpgradePayment.UNAVAILABLE) return "speed_pending";
        if (state == RealtyWallet.UpgradePayment.APPLIED && before.applied()) {
            job.speedValidated = true;
            job.installUpgradedPace();
            return "speed_upgraded";
        }
        if (before.applied()) return "speed_pending"; // an applied overlay without matching funds never runs
        boolean paid = state == RealtyWallet.UpgradePayment.APPLIED;
        job.upgrade = paid ? new SpeedUpgrade(before.at(), before.solidsBefore(), true) : null;
        try {
            persistProgress(server, store, job);
        } catch (IOException | RuntimeException unavailable) {
            job.upgrade = before;
            LOG.warn("Acceleration receipt waiting for realty checkpoint", unavailable);
            return "speed_pending";
        }
        if (!paid) return "funds_or_wallet";
        job.speedValidated = true;
        job.installUpgradedPace();
        return "speed_upgraded";
    }

    public static Result cancel(ServerPlayer player) {
        if (!eligible(player)) return reject("unavailable");
        Job job = store(player.level().getServer()).job;
        return cancel(player, job == null ? null : job.request);
    }

    public static Result cancel(ServerPlayer player, UUID request) {
        if (!eligible(player) || request == null) return reject("unavailable");
        Store store = store(player.level().getServer());
        Job job = store.job;
        if (!store.healthy) return reject("unavailable");
        if (job == null || !job.owner.equals(player.getUUID()) || !request.equals(job.request)) {
            try {
                Order previous = store.history(player.getUUID()).find(request);
                if (previous != null && previous.status().equals("cancelled"))
                    return new Result(true, previous.status(), previous.placed(), previous.blocks());
            } catch (IOException unavailable) { LOG.debug("Cannot read cancellation receipt", unavailable); }
            return reject("unavailable");
        }
        if (recoveryBlocked(job,player)) return reject("waiting_recovery");
        if (!job.funded && !reconcile(player.level().getServer(), store)) return reject("unavailable");
        if (recoveryBlocked(job,player)) return reject("waiting_recovery"); // includes cancel before first recovery tick
        if (!job.funded || job.cursor >= job.steps.size()) return reject("unavailable");
        if (!reconcileSpeed(player.level().getServer(), store, job)) return reject("speed_pending");
        job.abort = true;
        boolean closed = settle(player.level().getServer(), store, job);
        return result(job, closed ? "cancelled" : "refund_pending");
    }

    /** An admissible replacement quote prices only actual changes to the site. */
    public record Preflight(RealtyQuote.Quote quote, boolean blocked, String error, Blocker blocker) {}
    static Preflight preflight(ServerPlayer player, Offer offer, BlockPos origin, List<LitematicReader.Cell> cells, RealtySpeed speed,
                                      boolean replace, boolean full, List<BlockPos> clearPositions) {
        Site site = inspect(player, offer, origin, cells, replace, full, clearPositions, true);
        boolean invalid = site.error() != null;
        if (!invalid) {
            var pricing = RealtyQuote.calculateForBuild(player, site.placements(), speed.cents(player));
            var q = RealtyQuote.withOrderFee(full
                    ? RealtyQuote.fullQuote(pricing, site.clears(), site.replaced(), site.changes())
                    : replace ? RealtyQuote.withConfirmedSite(pricing, site.changes()) : pricing);
            return researchAdmission(player, q, researchItems(site.placements()));
        }
        RealtyQuote.Quote q = !full && !(site.blocker() != null && "nothing_to_do".equals(site.blocker().reason()))
                && currentOffer(player, offer) && !"settings_changed".equals(site.error())
                && offer.range.contains(origin) && cells != null
                && siteSizeProblem(cells.size(), 0, replace, false, offer.limits) == null
                ? RealtyQuote.calculateForBuild(player, cells, speed.cents(player)) : new RealtyQuote.Quote(0, 0, 0, List.of());
        q = RealtyQuote.withOrderFee(q);
        return invalid ? new Preflight(q, true, site.error(), site.blocker())
                : researchAdmission(player, q, researchItems(cells));
    }
    /** Same site checks as start(), but no pricing, wallet reads, plan allocations or chunk generation. */
    static Blocker siteBlocker(ServerPlayer player, Offer offer, BlockPos origin, List<LitematicReader.Cell> cells,
                               boolean replace, boolean full, List<BlockPos> clearPositions) {
        return inspect(player, offer, origin, cells, replace, full, clearPositions, false).blocker();
    }

    private static Site inspect(ServerPlayer player, Offer offer, BlockPos origin, List<LitematicReader.Cell> cells,
                                boolean replace, boolean full, List<BlockPos> clearPositions, boolean collect) {
        if (!currentOffer(player, offer) || cells == null || clearPositions == null)
            return Site.invalid("unavailable", "unavailable", null, null);
        if (!RealtyLimits.snapshot().permits(offer.limits))
            return Site.invalid("settings_changed", "settings_changed", null, null);
        if (!offer.range.contains(origin)) return Site.blocked("too_far", origin, null);
        var level = player.level();
        if (!level.isInWorldBounds(origin) || !level.getWorldBorder().isWithinBounds(origin))
            return Site.blocked("outside_world", origin, null);
        if (full && !player.getAbilities().mayBuild) return Site.blocked("no_permission", null, null);
        String sizeProblem = siteSizeProblem(cells.size(), clearPositions.size(), replace, full, offer.limits);
        if (sizeProblem != null) return Site.invalid(sizeProblem, sizeProblem, null, null);
        var seen = new LongOpenHashSet();
        var moves = collect ? new ArrayList<RealtyQuote.SiteCell>() : null;
        var solids = collect ? new ArrayList<LitematicReader.Cell>() : null;
        var bedFootprint=new RealtyBedFootprint();
        int operations = 0, clears = 0, replaced = 0;
        for (var cell : cells) {
            BlockPos pos = cell == null ? null : cell.pos();
            if (pos == null || cell.state() == null || cell.state().isAir()) return Site.blocked("invalid_cell", pos, null);
            String unreadable = unreadableReason(player, level, offer.range, pos);
            if (unreadable != null) return Site.blocked(unreadable, pos, null);
            if (!seen.add(pos.asLong())) return Site.blocked("duplicate_cell", pos, null);
            var chunk = RealtyChunkReadiness.loadedChunk(level, pos);
            if (chunk == null) return Site.blocked(RealtyChunkReadiness.missingReason(level, pos), pos, null);
            BlockState before = chunk.getBlockState(pos);
            if ((waterSatisfiedByPlant(cell.state(),before,false)||RealtyFirePlacement.sameFire(cell.state(),before))&&level.getBlockEntity(pos)==null) continue; // existing source, preserve the plant
            boolean matches = placementMatches(cell.state(), before);
            if (skipMatchingCell(replace, full, matches)) continue; // no work, research or payment
            if (matches) return Site.blocked("already_matches", pos, before.getBlock());
            if (RealtyTechnicalBlocks.omitImportedOutput(cell.state())) return Site.blocked("unsafe_output", pos, cell.state().getBlock());
            before=quotedPlacementBefore(level,pos,before,cell.state());
            FullAction action = FullAction.at(before.isAir(), false, false);
            if (intersectsPlayer(player, pos))
                return Site.blocked("player_in_way", pos, before.isAir() ? null : before.getBlock());
            String obstacle = existingBlocker(level, pos, before, replace || full);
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
            String unreadable = unreadableReason(player, level, offer.range, raw);
            if (unreadable != null) return Site.blocked(unreadable, raw, null);
            BlockPos pos = raw.immutable();
            if (!seen.add(pos.asLong())) return Site.blocked("duplicate_cell", pos, null);
            var chunk = RealtyChunkReadiness.loadedChunk(level, pos);
            if (chunk == null) return Site.blocked(RealtyChunkReadiness.missingReason(level, pos), pos, null);
            BlockState before = chunk.getBlockState(pos);
            if (FullAction.at(before.isAir(), true, false) == FullAction.NONE || skipTransientFlowClear(level,pos,before)) continue;
            if (intersectsPlayer(player, pos)) return Site.blocked("player_in_way", pos, before.getBlock());
            String obstacle = existingBlocker(level, pos, before, true);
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

    static boolean sameConfirmedSite(List<RealtyQuote.SiteCell> expected, List<RealtyQuote.SiteCell> actual) {
        if (expected.size() != actual.size()) return false;
        for (int i = 0; i < actual.size(); i++) {
            var before = expected.get(i);
            var now = actual.get(i);
            if (!before.pos().equals(now.pos()) || before.after() != now.after()
                    || !frozenBeforeMatches(before.before(), now.before(), true)) return false;
        }
        return true;
    }

    private static boolean pistonPlan(List<Step> plan){
        if(plan instanceof RealtyPackedPlan packed)return packed.hasPistons();
        for(var step:plan)if(RealtyPistonDeferral.code(step.after())!=0)return true;
        return false;
    }

    /** The native pre-movement hook runs before any block, drop or piston head changes. */
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void deferOwnedPiston(net.neoforged.neoforge.event.level.PistonEvent.Pre event){
        if(!(event.getLevel() instanceof ServerLevel level))return;
        var store=store(level.getServer());var queue=store.pistons;
        if(queue==null||!queue.hasTracked())return;
        if(queue.holds(level,event.getPos(),level.getBlockState(event.getPos()))){
            var job=store.job;
            // The compact ownership file can be read before asynchronous plan recovery completes.
            if(store.recovering!=null||store.healthy&&job!=null&&job.deferPistons&&job.request.equals(queue.activeRequest())){
                event.setCanceled(true);return;
            }
        }
        // Do not block or seize somebody else's piston. If it moves one of ours, its former
        // coordinate is no longer ours. Native resolver work is bounded by the piston push limit.
        try{
            var structure=event.getStructureHelper();
            if(structure!=null&&structure.resolve()){
                for(var pos:structure.getToPush())queue.forget(level,pos);
                for(var pos:structure.getToDestroy())queue.forget(level,pos);
            }
        }catch(RuntimeException failure){LOG.debug("Cannot inspect unrelated piston movement",failure);}
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void forgetBrokenPiston(net.neoforged.neoforge.event.level.block.BreakBlockEvent event){
        if(event.getLevel() instanceof ServerLevel level){
            var store=STORES.get(level.getServer());if(store!=null&&store.pistons!=null)store.pistons.forget(level,event.getPos());
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void forgetReplacedPiston(net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent event){
        if(event.getLevel() instanceof ServerLevel level){
            var store=STORES.get(level.getServer());if(store!=null&&store.pistons!=null)store.pistons.forget(level,event.getPos());
        }
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void observePistonNeighborChange(net.neoforged.neoforge.event.level.BlockEvent.NeighborNotifyEvent event){
        if(event.getLevel() instanceof ServerLevel level){
            var store=STORES.get(level.getServer());if(store!=null&&store.pistons!=null)store.pistons.observe(level,event.getPos());
        }
    }

    static int placementStage(BlockState target) {
        if (target.isAir()) return -1;
        // Source fluids must establish the basin before plants which themselves contain water.
        // Otherwise greenery in stage zero releases isolated source columns for the entire build.
        if (RealtyFirePlacement.fire(target)) return 5; // ignite after supports, fluids and vegetation
        if (aquaticPlant(target)) return 4;
        if (target.is(Blocks.WATER) || target.is(Blocks.LAVA)) return 3;
        if (RealtyRailPlacement.vanilla(target)) return 2;
        if (RealtyAttachmentSupport.direction(target)!=null) return 1;
        if (target.is(Blocks.WALL_TORCH) || target.is(Blocks.SOUL_WALL_TORCH)
                || target.is(Blocks.REDSTONE_WALL_TORCH) || target.is(Blocks.LANTERN)
                || target.is(Blocks.SOUL_LANTERN)) return 1;
        return 0;
    }

    static boolean skipMatchingCell(boolean replace, boolean full, boolean matches) {
        return matches && (replace || full);
    }

    static boolean exceedsOperationLimit(int actualChanges) { return actualChanges > RealtyAccessSettings.DEFAULT_CHANGES; }

    /** Counts known before transforming a preview. Full mode still counts only changed work after scanning. */
    static String siteSizeProblem(int solids, int explicitAir, boolean full) {
        return siteSizeProblem(solids, explicitAir, full, RealtyLimits.DEFAULT);
    }

    static String siteSizeProblem(int solids, int explicitAir, boolean full, RealtyLimits limits) {
        return siteSizeProblem(solids, explicitAir, false, full, limits);
    }

    static String siteSizeProblem(int solids, int explicitAir, boolean replace, boolean full, RealtyLimits limits) {
        if (!replace && !full && solids > limits.changes()) return "too_large";
        return (long) solids + (full ? explicitAir : 0L) > limits.scanCells() ? "scan_too_large" : null;
    }

    static int previewRefreshTicks(int candidates, boolean full, boolean awaitingTerrain) {
        int base = awaitingTerrain ? 20 : full ? 100 : 30;
        int batches = 1 + Math.max(0, candidates - 1) / PREVIEW_BATCH_CELLS;
        return base * Math.min(batches, awaitingTerrain ? 4 : 6);
    }

    static String unreadableReason(ServerPlayer player, ServerLevel level, RealtyPlacementRange range, BlockPos pos) {
        if (!range.contains(pos)) return "too_far";
        if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos)) return "outside_world";
        return player.getAbilities().mayBuild && level.mayInteract(player, pos) ? null : "no_permission";
    }

    static String occupiedReason(boolean replace, boolean hasStorage, boolean protectedBlock) {
        if (hasStorage) return "storage_or_device";
        if (protectedBlock) return "protected_block";
        return replace ? null : "occupied";
    }

    static String existingBlocker(ServerLevel level, BlockPos pos, BlockState before, boolean replace) {
        if (before.isAir()) return null;
        boolean storage = RealtyContainerRemoval.protectedAt(level,pos,before,replace);
        return obstacleAfterStorageCheck(level, pos, before, replace, storage);
    }

    /** Replace and Full use the same demolition protection even for breakable technical blocks. */
    static String obstacleAfterStorageCheck(net.minecraft.world.level.BlockGetter level, BlockPos pos,
                                            BlockState before, boolean replace, boolean storage) {
        boolean protectedBlock = !storage && ((replace && RealtyTechnicalBlocks.excluded(before)) || !(before.getDestroySpeed(level, pos) >= 0));
        return occupiedReason(replace, storage, protectedBlock);
    }

    private static boolean eligible(ServerPlayer player) {
        return RealtyAccess.supported(player);
    }

    private static boolean accessible(ServerPlayer player, ServerLevel level, BlockPos pos) {
        return !level.isOutsideBuildHeight(pos) && level.getWorldBorder().isWithinBounds(pos)
                && player.getAbilities().mayBuild && level.mayInteract(player, pos);
    }

    static boolean intersectsPlayer(ServerPlayer player, BlockPos pos) {
        if(player.getBoundingBox().intersects(new AABB(pos)))return true;
        return (player.level().getServer().isDedicatedServer()||player.level().getServer().isPublished()) && !player.level().getEntitiesOfClass(net.minecraft.world.entity.player.Player.class,new AABB(pos),p->!p.isSpectator()).isEmpty();
    }

    static boolean safeOutput(BlockState state) {
        Block block = state.getBlock();
        return block != Blocks.COMMAND_BLOCK && block != Blocks.CHAIN_COMMAND_BLOCK
                && block != Blocks.REPEATING_COMMAND_BLOCK && block != Blocks.STRUCTURE_BLOCK
                && block != Blocks.JIGSAW && block != Blocks.STRUCTURE_VOID
                && block != Blocks.SPAWNER && block != Blocks.BARRIER && block != Blocks.BEDROCK
                && block != Blocks.END_PORTAL && block != Blocks.END_GATEWAY
                && block != Blocks.NETHER_PORTAL && block != Blocks.MOVING_PISTON;
    }

    static boolean looseFluid(BlockState state){return state.is(Blocks.WATER) || state.is(Blocks.LAVA) || state.is(Blocks.BUBBLE_COLUMN);}
    static boolean waterSource(BlockState state){
        return (state.is(Blocks.WATER)||state.is(Blocks.BUBBLE_COLUMN))&&state.getFluidState().isSourceOfType(net.minecraft.world.level.material.Fluids.WATER);
    }

    static boolean aquaticPlant(BlockState target){
        // Vanilla plants carrying an intrinsic water source, not a generic fluid-bearing mod block.
        return target.is(Blocks.KELP)||target.is(Blocks.KELP_PLANT)
                ||target.is(Blocks.SEAGRASS)||target.is(Blocks.TALL_SEAGRASS);
    }

    /** A vanilla aquatic plant already contains the intended ordinary source. This is a no-work
     * destination test ONLY, never a match for frozen removal consent or a paid placement. */
    static boolean waterSatisfiedByPlant(BlockState target,BlockState observed,boolean hasBlockEntity){
        return !hasBlockEntity && target.is(Blocks.WATER) && waterSource(target) && aquaticPlant(observed)
                && observed.getFluidState().isSourceOfType(net.minecraft.world.level.material.Fluids.WATER);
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
        // Sugar cane's hidden tick counter is not crop maturity or a selectable growth/shape setting.
        // Keep the schematic's age on import; comparisons never erase it from a world block.
        if(block==Blocks.SUGAR_CANE)return state.setValue(net.minecraft.world.level.block.SugarCaneBlock.AGE,0);
        if(RealtyFirePlacement.fire(state))return block.defaultBlockState(); // live native age/side flags only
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

    private static void playPlacementSound(ServerLevel level, ServerPlayer player, Step step) {
        try {
            var state = step.after();
            if (state.isAir()) {
                var old = step.before().getSoundType(level, step.pos(), player);
                level.playSound(null, step.pos(), old.getBreakSound(), SoundSource.BLOCKS,
                        (old.getVolume() + 1f) / 2f, old.getPitch() * 0.8f);
                return;
            }
            if (state.is(Blocks.WATER) || state.is(Blocks.LAVA)) {
                level.playSound(null, step.pos(), state.is(Blocks.WATER) ? SoundEvents.BUCKET_EMPTY
                        : SoundEvents.BUCKET_EMPTY_LAVA, SoundSource.BLOCKS, 0.65f, 1f);
                return;
            }
            var sound = state.getSoundType(level, step.pos(), player);
            level.playSound(null, step.pos(), sound.getPlaceSound(), SoundSource.BLOCKS,
                    (sound.getVolume() + 1f) / 2f, sound.getPitch() * 0.8f);
        } catch (RuntimeException soundFailure) {
            // Sound never interrupts a successful placement or alters its billing.
            LOG.debug("Cannot play construction sound at {}", step.pos(), soundFailure);
        }
    }

    private static boolean mayChange(ServerLevel level, BlockPos pos, BlockState existing, boolean replace) {
        if (existing.isAir()) return true;
        return replace && !RealtyContainerRemoval.protectedAt(level,pos,existing,true)
                && existing.getDestroySpeed(level, pos) >= 0;
    }

    private static boolean bedMateValid(ServerPlayer player,Job job,Step step){
        if(!RealtyContainerRemoval.bed(step.before()))return true;
        if(!job.exactAccounting)return false;
        var other=job.mateStep(step);if(other==null)return false;
        var level=player.level();var pos=other.pos();
        if(job.range==null || !job.range.contains(pos) || !accessible(player,level,pos))return false;
        var chunk=RealtyChunkReadiness.loadedChunk(level,pos);if(chunk==null)return false;
        var state=chunk.getBlockState(pos);
        int mateIndex=job.mateIndex(other);
        if(mateIndex<job.cursor)return !job.skipped.get(mateIndex) && placementMatches(other.after(),state);
        return other.before()==state && !RealtyContainerRemoval.protectedAt(level,pos,state,true);
    }
    private static boolean changedDuringHook(ServerLevel level,BlockPos pos,BlockState initial,
                                             net.minecraft.world.level.block.entity.BlockEntity device,boolean approved) {
        return level.getBlockState(pos)!=initial || level.getBlockEntity(pos)!=device
                || (device!=null||RealtyContainerRemoval.bed(initial)) && RealtyContainerRemoval.protectedAt(level,pos,initial,approved);
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();

        Store store = store(server);
        Job job = store.job;
        if(store.pistons!=null)store.pistons.tick(server,job!=null&&job.deferPistons?job.request:null,store.healthy);
        if (!store.healthy || job == null) return;
        int tick = server.getTickCount();
        if(pistonRecoveryBlocked(store,job)){
            job.waitingSite="waiting_recovery";
            notifyWaiting(job,server.getPlayerList().getPlayer(job.owner),RealtyConstructionNotice.Wait.RECOVERY,
                    job.cursor<job.steps.size()?job.stepAt(job.cursor).pos():job.range.center());
            return;
        }
        if("waiting_recovery".equals(job.waitingSite))job.waitingSite=null;
        if (tick < job.retryTick) return;
        if(job.railHoldStep>=0){
            notifyWaiting(job,server.getPlayerList().getPlayer(job.owner),RealtyConstructionNotice.Wait.RAIL_HOLD,job.stepAt(job.railHoldStep).pos());
            persistRailHold(server,store,job);job.retryTick=tick+SAVE_FAILURE_RETRY;return;
        }
        job.retryTick = tick + 20;
        var player = server.getPlayerList().getPlayer(job.owner);
        if (player==null && !job.stockItems.isEmpty()) return;
        var headReceipt=player==null ? RealtyInventoryMaterials.PlacementReceipt.NONE : placementReceipt(job,player);
        if (headReceipt==RealtyInventoryMaterials.PlacementReceipt.AMBIGUOUS) return;
        boolean exactPending=headReceipt==RealtyInventoryMaterials.PlacementReceipt.EXACT;
        if (exactPending) {
            // Validate the interrupted stock step before it may affect the world or permit settlement.
            if (job.abort || job.manualPause || !eligible(player) || !player.level().dimension().equals(job.dimension)) return;
            var step=job.stepAt(job.cursor);
            var level=player.level();
            var chunk=RealtyChunkReadiness.loadedChunk(level,step.pos());
            if (chunk==null || !accessible(player,level,step.pos())
                    || (job.range!=null && !job.range.contains(step.pos()))
                    || RealtyTechnicalBlocks.unsupportedOutput(step.after())) return;
            BlockState actual=chunk.getBlockState(step.pos());
            // A paid item is not proof that it is still safe to place again. A restored or
            // externally edited chunk can legitimately contain the original (including air) state.
            if (!paidPlacementVisible(step.after(),actual,chunk.getBlockEntity(step.pos())!=null)) return;
        }
        if (job.holdStep>=0) { observeRestoredStock(job,player,headReceipt); return; }
        if (!job.funded && !reconcile(server, store)) return;
        if(pistonRecoveryBlocked(store,job)){
            job.waitingSite="waiting_recovery";
            notifyWaiting(job,player,RealtyConstructionNotice.Wait.RECOVERY,
                    job.cursor<job.steps.size()?job.stepAt(job.cursor).pos():job.range.center());
            return;
        }
        if (observeRestoredStock(job,player,headReceipt)) return;
        if (!exactPending && !reconcileSpeed(server, store, job)) return;
        if (!exactPending && job.verifiedFeeStep >= 0 && !commitVerifiedFee(server, store, job)) return;
        if (job.abort || job.cursor >= job.steps.size()) {
            if (settle(server, store, job) && player != null) notice(player, job, job.abort ? "cancelled" : job.skippedCount>0?"completed_partial":"completed");
            return;
        }
        if (job.steps instanceof RealtyPackedPlan && !checkpointPackedProgress(server, store, job, tick)) {
            job.retryTick = tick + SAVE_FAILURE_RETRY;
            return; // do not extend an uncheckpointed suffix when a scheduled save failed
        }
        job.retryTick = tick;
        if (job.manualPause || !eligible(player) || !player.level().dimension().equals(job.dimension)) return;
        var level = player.level();
        int count = job.pace.dispatch(tick);
        boolean batched = job.pace.batched();
        long started = batched && count != 0 ? System.nanoTime() : 0L;
        if(count==0)return;
        var studyCache=new HashMap<Block,List<Item>>();
        boolean saveInventory = false;
        int[] automaticInventoryBefore=null;
        try {
        for (int attempt = 0; attempt < count && job.cursor < job.steps.size(); attempt++) {
            // A late block remains at the queue cursor for a later dispatch, not as a larger tick allowance.
            if (batched && !job.pace.withinTime(attempt, System.nanoTime() - started)) break;
            if(job.research.unreleased(job.cursor)){
                var before=job.research;
                var next=before.release(b->studyCache.computeIfAbsent(b,block->missingResearch(player,block,false)).isEmpty());
                if(next!=before){
                    job.research=next;
                    try{persistProgress(server,store,job);}
                    catch(IOException|RuntimeException e){job.research=before;job.retryTick=tick+SAVE_FAILURE_RETRY;return;}
                }
            }
            Step step = job.stepAt(job.cursor);
            var receipt=placementReceipt(job,player);
            if(receipt==RealtyInventoryMaterials.PlacementReceipt.AMBIGUOUS)return;
            if(job.restoredStock && observeRestoredStock(job,player,receipt))return;
            // Old frozen plans remain readable and accounting stays intact. Unsupported output must never be written.
            if (RealtyTechnicalBlocks.unsupportedOutput(step.after())) {
                LOG.warn("Realty job cannot place a technical block: {}", step.after().getBlock());
                player.sendSystemMessage(RealtyConstructionNotice.aborted(RealtyConstructionNotice.Abort.TECHNICAL,step.pos(),step.after()));
                job.abort = true;
                break;
            }
            if (RealtyChunkReadiness.loadedChunk(level, step.pos()) == null
                    || (job.range == null && !player.blockPosition().closerThan(step.pos(), LEGACY_JOB_DISTANCE))) {
                job.waitingSite = "waiting_terrain";
                notifyWaiting(job,player,RealtyConstructionNotice.Wait.TERRAIN,step.pos());
                return; // Stay paused and do not catch up when the player returns.
            }
            if (!"waiting_obstacle".equals(job.waitingSite))job.waitingSite = null;
            if ((job.range != null && !job.range.contains(step.pos())) || !accessible(player, level, step.pos())
                    || (job.full && !player.getAbilities().mayBuild)) {
                player.sendSystemMessage(RealtyConstructionNotice.aborted(RealtyConstructionNotice.Abort.PERMISSION,step.pos(),step.after()));
                job.abort = true;
                break;
            }
            BlockState current = level.getBlockState(step.pos());
            Item supplied = job.stockItems.get(step.after().getBlock());
            boolean charged = receipt==RealtyInventoryMaterials.PlacementReceipt.EXACT;
            // If a safe ordinary frozen cell is already satisfied in this live job, no mutation,
            // inventory debit or paid-placement proof is needed. A restored job remains conservative.
            var existingDevice=level.getBlockEntity(step.pos());
            if (job.trySatisfyExisting(step,current,existingDevice!=null,receipt)) continue;
            // Shop checks precede any mutation. A paid inventory receipt is only reconciled, never purchased again.
            if(job.exactAccounting&&!charged&&supplied==null
                    &&!studyCache.computeIfAbsent(step.after().getBlock(),b->missingResearch(player,b,false)).isEmpty()){
                job.waitingSite=null;
                if(!job.waitingMaterials)for(var note:RealtyMissingNotice.messages(missingMaterials(player,job)))player.sendSystemMessage(note);
                job.waitingMaterials=true;job.retryTick=tick+20;return;
            }
            // Recover safely if the chunk saved but the placement cursor did not.
            if (charged && !paidPlacementVisible(step.after(),current,level.getBlockEntity(step.pos())!=null)) return;
            // A neighbor may have filled the exact frozen cell already. No placement receipt or material delivery.
            if ((looseFluid(current)||waterSatisfiedByPlant(step.after(),current,existingDevice!=null))
                    && job.trySatisfyFluid(current,existingDevice!=null,receipt)) continue;
            if (current == step.after() || charged) {
                // An external edit is not evidence that we placed or removed anything. Retain the unpaid suffix.
                if ((job.full || job.strictPlacement()) && !charged) {
                    pauseObstruction(job,player,step,current,tick);return;
                }
                int at = job.cursor;
                job.waitingMaterials = false;
                job.advance();
                if (job.proveFirstPlacement(at,current)) {
                    if (!commitVerifiedFee(server,store,job)) job.retryTick = tick + 20;
                    return;
                }
                if (charged) return; // resume ordinary fee/speed reconciliation before the next step
                continue;
            }
            // Exact consent covers this frozen state only. The preflight snapshot never proves an inventory is still empty.
            boolean approvedRemoval=job.exactAccounting && !step.before().isAir();
            boolean replacingLiquid=job.mayPlaceIntoFlow(step,current,existingDevice!=null,receipt)
                    || job.mayEmbedWaterSource(step,current,existingDevice!=null,receipt);
            boolean drift=safeTerrainBeforeMatches(step,current,existingDevice!=null,job.full&&job.exactAccounting);
            // No break fee when the quoted break is no longer needed. Stock receipts and restored
            // ambiguous paid placements do not gain any new inference or free refund route.
            boolean waiveBreak=job.mayWaiveBreak(step,current,existingDevice!=null,receipt);
            if ((!replacingLiquid && !drift && !waiveBreak && !frozenBeforeMatches(step.before(), current, job.full || job.exactAccounting))
                    || RealtyContainerRemoval.protectedAt(level,step.pos(),current,approvedRemoval) || !bedMateValid(player,job,step)) {
                pauseObstruction(job,player,step,current,tick);return;
            }
            var occupants=level.getEntitiesOfClass(LivingEntity.class, new AABB(step.pos()));
            if (!occupants.isEmpty()) {
                job.waitingSite = "waiting_space";
                // The exact same collision gate governs placement. Select a stable actual blocker for the owner-facing notice.
                if(player!=null){
                    LivingEntity blocker=occupants.getFirst();
                    for(var candidate:occupants)if(candidate.getId()<blocker.getId())blocker=candidate;
                    if(job.notices.space(job.cursor,blocker.getId(),tick)){
                        var displayName=blocker instanceof net.minecraft.world.entity.player.Player
                                ?blocker.getName():blocker.getType().getDescription();
                        player.sendSystemMessage(RealtyConstructionNotice.livingBlocker(displayName,blocker.blockPosition(),step.pos(),occupants.size()-1));
                    }
                }
                return;
            }
            if(RealtyFirePlacement.fire(step.after())&&!fireReady(server,store,job,player,level,step,receipt,tick,true))return;
            var attachment = RealtyAttachmentSupport.direction(step.after());
            if (attachment!=null) {
                if (!supportsLoaded(level,step)) {
                    job.waitingSite="waiting_terrain";
                    notifyWaiting(job,player,RealtyConstructionNotice.Wait.TERRAIN,step.pos());return;
                }
                var support=RealtyAttachmentSupport.missing(step.after(),level,step.pos());
                if (support!=null) {
                    if(deferToPlannedSupport(server,store,job,player,step,support,receipt,tick))return;
                    boolean first=job.skippedUnsupported.isEmpty();
                    if (job.skipUnsupportedAt(step,current,existingDevice!=null,support,level.getBlockState(support).isAir(),receipt)) {
                        if(first)player.sendSystemMessage(Component.translatableWithFallback("crypto_economy.realty.unsupported_redstone",
                                "Attachments without a support are skipped. No materials or payment are used for them."));
                        continue;
                    }
                    pauseMissingSupport(job,player,step,support,tick);
                    return;
                }
            }
            job.waitingSite=null;
            boolean debitReserve = supplied != null && !charged;
            int supplyUnits=debitReserve ? RealtyBlockMaterial.units(step.after()) : 0;
            int reserved=debitReserve ? RealtyInventoryMaterials.reserved(player.getPersistentData(),supplied) : 0;
            if (debitReserve && reserved<supplyUnits &&
                    !RealtyInventoryMaterials.canSupply(player.getInventory(),supplied,player.getPersistentData(),supplyUnits)) {
                if (job.trySkip(step.after().getBlock(),reserved)) continue;
                if (!job.waitingMaterials) {
                    player.sendSystemMessage(
                            Component.translatable("crypto_economy.realty.waiting_inventory_item",new ItemStack(supplied).getHoverName())
                                    .withStyle(net.minecraft.ChatFormatting.GOLD),true);
                    // Use the same remaining-unit/reserve view as Missing Materials,
                    // not just the first block that happened to stop the placement cursor.
                    for(var notice:RealtyMissingNotice.messages(missingMaterials(player,job)))
                        player.sendSystemMessage(notice);
                }
                job.waitingMaterials = true;
                return;
            }
            job.waitingMaterials = false;
            boolean setting = false, consumedStock=false, declinedMutation=false;
            RealtyInventoryMaterials.PlacementReservation automatic=null;
            int cursorBefore = job.cursor;
            try {
                // Keep old accepted Replace plans from removing excluded terrain, including in an unpublished world.
                if(RealtyTechnicalBlocks.excluded(current)){
                    player.sendSystemMessage(RealtyConstructionNotice.aborted(RealtyConstructionNotice.Abort.TECHNICAL,step.pos(),current));
                    job.abort=true;break;
                }
                if ((replacingLiquid || existingDevice!=null || RealtyContainerRemoval.bed(current) || job.full || player.level().getServer().isDedicatedServer() || player.level().getServer().isPublished()) && !current.isAir()){
                    if(!mayChange(level,step.pos(),current,true)){job.abort=true;break;}
                    // Ask protection integrations about the paired half BEFORE disturbing either side.
                    if(RealtyContainerRemoval.bed(current)){
                        var mate=job.mateStep(step);
                        if(mate==null){pauseObstruction(job,player,step,current,tick);return;}
                        if(!job.mateDone(mate)){
                            var mateEntity=level.getBlockEntity(mate.pos());
                            boolean partnerDenied=net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
                                    new net.neoforged.neoforge.event.level.block.BreakBlockEvent(level,mate.pos(),mate.before(),player)).isCanceled();
                            if(!partnerDenied && !mate.after().isAir())partnerDenied=EventHooks.onBlockPlace(player,
                                    BlockSnapshot.create(level.dimension(),level,mate.pos()),Direction.UP);
                            if(partnerDenied || level.getBlockEntity(mate.pos())!=mateEntity || !bedMateValid(player,job,step)
                                    || changedDuringHook(level,step.pos(),current,existingDevice,approvedRemoval)){
                                pauseObstruction(job,player,step,current,tick);return;
                            }
                        }
                    }
                    boolean breakDenied=net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
                            new net.neoforged.neoforge.event.level.block.BreakBlockEvent(level,step.pos(),current,player)).isCanceled();
                    // A protection hook may have changed the block or given the container new value.
                    if(changedDuringHook(level,step.pos(),current,existingDevice,approvedRemoval) || !bedMateValid(player,job,step)){
                        pauseObstruction(job,player,step,level.getBlockState(step.pos()),tick);return;
                    }
                    if(breakDenied){player.sendSystemMessage(RealtyConstructionNotice.aborted(RealtyConstructionNotice.Abort.BREAK_DENIED,step.pos(),step.after()));job.abort=true;break;}
                }
                var snapshot = BlockSnapshot.create(level.dimension(), level, step.pos());
                boolean denied=!step.after().isAir() && EventHooks.onBlockPlace(player,snapshot,Direction.UP);
                // Protection hooks can synchronously populate, open or replace a formerly empty container.
                if(changedDuringHook(level,step.pos(),current,existingDevice,approvedRemoval) || !bedMateValid(player,job,step)){
                    pauseObstruction(job,player,step,level.getBlockState(step.pos()),tick);return;
                }
                if(denied){player.sendSystemMessage(RealtyConstructionNotice.aborted(RealtyConstructionNotice.Abort.PLACE_DENIED,step.pos(),step.after()));job.abort=true;break;}
                // Integrations can change the support while the target snapshot itself remains intact.
                // Recheck before any inventory transfer or setBlock: vanilla onPlace can drop a wire immediately.
                if (attachment!=null) {
                    if(!supportsLoaded(level,step)){
                        job.waitingSite="waiting_terrain";
                        notifyWaiting(job,player,RealtyConstructionNotice.Wait.TERRAIN,step.pos());return;
                    }
                    var missing=RealtyAttachmentSupport.missing(step.after(),level,step.pos());
                    if(missing!=null){pauseMissingSupport(job,player,step,missing,tick);return;}
                }
                if(RealtyFirePlacement.fire(step.after())&&!fireReady(server,store,job,player,level,step,receipt,tick,false))return;
                // Permission hooks have accepted the exact placement. Transfer only the deficit,
                // immediately before mutation, and retain the existing authoritative receipt path.
                if (debitReserve && RealtyInventoryMaterials.reserved(player.getPersistentData(),supplied)<supplyUnits) {
                    if(automaticInventoryBefore==null)automaticInventoryBefore=RealtyInventorySync.counts(player.getInventory());
                    automatic=RealtyInventoryMaterials.reserveForPlacement(player.getInventory(),supplied,player.getPersistentData(),supplyUnits);
                    if(automatic==null)return;
                    if(automatic.changed())saveInventory=true;
                }
                // Place member states together without invalidating incomplete pairs (doors/beds).
                if(job.deferPistons&&RealtyPistonDeferral.newPiston(current,step.after())
                        &&!store.pistons.prepare(job.request,level,step.pos(),current,step.after())){
                    job.waitingSite="waiting_recovery";
                    notifyWaiting(job,player,RealtyConstructionNotice.Wait.RECOVERY,step.pos());return;
                }
                setting = true;
                boolean placed=RealtyFirePlacement.setBlock(level,step.pos(), RealtyRailPlacement.initialState(step.after()), RealtyRailPlacement.flags(step.after(),
                        Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | (job.full || replacingLiquid ? Block.UPDATE_SUPPRESS_DROPS : 0)));
                BlockState observed = job.strictPlacement() || RealtyRailPlacement.vanilla(step.after())
                        ? level.getBlockState(step.pos()) : step.after();
                if (!placed || !placementMatches(step.after(), observed)) {
                    declinedMutation=!placed;
                    LOG.warn("Realty placement result at {} differed from the confirmed block: expected {}, observed {}",
                            step.pos(), step.after(), observed);
                    if(RealtyRailPlacement.vanilla(step.after()) && observed.is(step.after().getBlock()) && observed!=current) {
                        if(RealtyRailPlacement.rollbackMismatch(level,step.pos(),step.after(),current,observed)){
                            declinedMutation=true;
                        }else{
                            // No refund or paid proof for an uncertain external change. A different block or
                            // a previous non-air rail is never erased by this narrow rollback.
                            holdUnverifiedRail(server,store,job,step,tick);
                            return;
                        }
                    }
                    player.sendSystemMessage(RealtyConstructionNotice.aborted(!placed?RealtyConstructionNotice.Abort.MUTATION_REFUSED:RealtyConstructionNotice.Abort.STATE_MISMATCH,step.pos(),step.after()));
                    job.abort = true;
                    break; // an exact receipt cannot claim a different world state
                }
                if (debitReserve) {
                    if (RealtyInventoryMaterials.reserved(player.getPersistentData(),supplied)<supplyUnits) {
                        // A block callback invalidated the reservation check; do not advance an unpaid step.
                        level.setBlock(step.pos(),current,Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
                        player.sendSystemMessage(RealtyConstructionNotice.aborted(RealtyConstructionNotice.Abort.INVENTORY_CHANGED,step.pos(),step.after()));
                        job.abort = true;
                        break;
                    }
                    RealtyInventoryMaterials.consumeReserved(supplied,player.getPersistentData(),job.request,cursorBefore,supplyUnits);
                    consumedStock=true;
                    saveInventory = true;
                }
                job.advance(waiveBreak);
                if(job.deferPistons&&RealtyPistonDeferral.newPiston(current,step.after())
                        &&!store.pistons.placed(job.request,level,step.pos(),current,step.after(),level.getBlockState(step.pos()))){
                    job.waitingSite="waiting_recovery";
                    notifyWaiting(job,player,RealtyConstructionNotice.Wait.RECOVERY,step.pos());return;
                }
                if(RealtyRailPlacement.vanilla(step.after())) {
                    try{RealtyRailPlacement.refreshPower(level,step.pos(),observed);}
                    catch(RuntimeException failure){LOG.warn("Rail signal refresh failed at {}",step.pos(),failure);}
                }
                if (!step.after().getFluidState().isEmpty())
                    level.scheduleTick(step.pos(), step.after().getFluidState().getType(), 5);
                if ((!job.effectiveFast() && !batched) || tick >= job.nextSoundTick) {
                    job.nextSoundTick = (long) tick + FAST_SOUND_INTERVAL;
                    playPlacementSound(level, player, step);
                }
                if (job.proveFirstPlacement(cursorBefore, observed)) {
                    // Freeze the first verified non-air change before any later action or cancellation settles.
                    if (!commitVerifiedFee(server, store, job)) {
                        job.retryTick = tick + 20;
                        return;
                    }
                    break;
                }
            } catch (RuntimeException failed) {
                if(setting&&job.cursor==cursorBefore&&RealtyRailPlacement.vanilla(step.after())){
                    // Inventory debit may have succeeded before an exception. Never roll back a paid/disputed rail.
                    if(consumedStock||placementReceipt(job,player)!=RealtyInventoryMaterials.PlacementReceipt.NONE){
                        holdUnverifiedRail(server,store,job,step,tick);return;
                    }
                    var now=level.getBlockState(step.pos());
                    if(now.is(step.after().getBlock())&&now!=current){
                        try{declinedMutation=RealtyRailPlacement.rollbackMismatch(level,step.pos(),step.after(),current,now);}
                        catch(RuntimeException rollback){LOG.error("Rail rollback failed at {}",step.pos(),rollback);}
                        if(!declinedMutation){holdUnverifiedRail(server,store,job,step,tick);return;}
                    }
                }
                if (!job.strictPlacement() && setting && job.cursor == cursorBefore && level.getBlockState(step.pos()) == step.after())
                    job.advance();
                LOG.warn("Realty placement stopped at {}", step.pos(), failed);
                player.sendSystemMessage(RealtyConstructionNotice.aborted(RealtyConstructionNotice.Abort.CALLBACK,step.pos(),step.after()));
                job.abort = true;
                break;
            } finally {
                // Refund only before mutation or when setBlock refused and the original cell is intact.
                // Ambiguous callbacks keep the persisted reserve for normal recovery.
                if(automatic!=null&&automatic.changed()&&!consumedStock){
                    try{
                        if(RealtyInventoryMaterials.receiptState(player.getPersistentData(),job.request,cursorBefore,supplied,supplyUnits)
                                ==RealtyInventoryMaterials.PlacementReceipt.NONE
                                &&(!setting||declinedMutation&&level.getBlockState(step.pos())==current
                                        &&level.getBlockEntity(step.pos())==existingDevice))
                            automatic.rollback(player.getInventory(),player.getPersistentData());
                    }catch(RuntimeException ambiguous){LOG.warn("Realty automatic stock refund needs reserve recovery",ambiguous);}
                }
            }
        }
        } finally {
            // Integrated server: save the item and its prefix marker in the same player record
            // before the next tick can unload/save the changed chunks.
            try{if (saveInventory) server.getPlayerList().saveAll();}
            finally{
                if(automaticInventoryBefore!=null)
                    for(var packet:RealtyInventorySync.changed(player.getInventory(),automaticInventoryBefore))player.connection.send(packet);
            }
        }
        if (job.abort || job.cursor >= job.steps.size()) {
            job.retryTick = tick + 20;
            if (settle(server, store, job)) notice(player, job, job.abort ? "cancelled" : job.skippedCount>0?"completed_partial":"completed");
        }
    }

    /** Keep a partial job for a normal save-and-exit; the wallet is not charged again on reentry. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void stopping(ServerStoppingEvent event) {
        Store store = STORES.remove(event.getServer());
        if(store!=null&&store.pistons!=null)store.pistons.flushPending();
        if (store == null || store.job == null || !store.healthy) return;
        try {
            Job job = store.job;
            if(job.railHoldStep>=0){persistRailHold(event.getServer(),store,job);return;}
            var player=event.getServer().getPlayerList().getPlayer(job.owner);
            if (job.holdStep>=0) {
                publishHold(store,job,()->flushJobWorld(event.getServer(),job.dimension));
                return;
            }
            if ((player!=null || job.cursor==job.worldSavedCursor) && recoveryBlocked(job,player)) {
                if (job.holdStep>=0) publishHold(store,job,()->flushJobWorld(event.getServer(),job.dimension));
                return;
            }
            // ServerStoppingEvent precedes the final vanilla save. Never move the cursor ahead of the chunks.
            persistProgress(store, job, job.checkpoint, () -> flushJobWorld(event.getServer(), job.dimension));
        } catch (IOException | RuntimeException error) {
            LOG.error("Cannot checkpoint realty placement before world save", error);
        }
    }

    private static boolean reconcile(MinecraftServer server, Store store) {
        Job job = store.job;
        if (job == null) return false;
        var debit=GameWallet.receiptStatus(server,job.owner,receipt(job.request,"debit"));
        if(debit==GameWallet.ReceiptStatus.UNAVAILABLE)return false;
        boolean paid=debit==GameWallet.ReceiptStatus.APPLIED;
        if (job.orderFee > 0) {
            var fee = RealtyWallet.orderFeeState(server, job.owner, job.request);
            if (fee == RealtyWallet.FeeState.UNAVAILABLE) return false;
            if (fee != RealtyWallet.FeeState.ABSENT) {
                if (!paid
                        || (fee == RealtyWallet.FeeState.CAPTURED && !job.feeProofDurable)
                        || (fee == RealtyWallet.FeeState.RELEASED && (!job.checkpoint || job.verifiedFeeStep >= 0)))
                    return false; // incomplete or contradictory state never authorizes placement
                job.feeCaptured = fee == RealtyWallet.FeeState.CAPTURED;
                job.funded = true;
                return true;
            }
            if (paid) return false;
        } else if (paid) {
            // Decorate a legacy debit with its typed history entry; the matching receipt remains unchanged.
            RealtyWallet.debit(server, job.owner, receipt(job.request, "debit"), BigInteger.valueOf(job.total));
            job.funded = true;
            return true;
        }
        // An exact outstanding stock debit contradicts an absent order charge; preserve both records.
        if(recoveryBlocked(job,server.getPlayerList().getPlayer(job.owner)))return false;
        try {
            // The ledger authoritatively answered ABSENT above; UNAVAILABLE never discards an intent.
            // A valid empty piston header belongs to the unpaid admission, not a placed block.
            if(job.deferPistons&&store.pistons!=null&&!store.pistons.discardUnfunded(job.request))return false;
            store.clear();
        } catch (IOException | RuntimeException unavailable) {
            LOG.debug("Realty purchase intent awaiting ledger recovery", unavailable);
        }
        return false;
    }

    static boolean packedCheckpointDue(int cursor, int savedCursor, int lastClock, int now) {
        return cursor > savedCursor && now - lastClock >= PACKED_SAVE_INTERVAL;
    }

    private static boolean checkpointPackedProgress(MinecraftServer server, Store store, Job job, int tick) {
        // Vanilla's regular autosave uses flush=false; LevelEvent.Save alone does not establish a disk boundary.
        if (!job.checkpointClockStarted || job.cursor == job.worldSavedCursor) {
            job.checkpointClockStarted = true;
            job.checkpointClock = tick;
            return true;
        }
        if (!packedCheckpointDue(job.cursor, job.worldSavedCursor, job.checkpointClock, tick)) return true;
        try {
            persistProgress(store, job, false, () -> flushJobWorld(server, job.dimension));
            job.checkpointClock = tick;
            return true;
        } catch (IOException | RuntimeException failure) {
            LOG.warn("Realty progress waiting for a successful world save", failure);
            return false;
        }
    }

    private static boolean flushJobWorld(MinecraftServer server, ResourceKey<Level> dimension) {
        var level = server.getLevel(dimension);
        // Vanilla returns true if it iterated any level, even when noSave prevented saving the target level.
        return level != null && !level.noSave() && server.saveEverything(true, true, false);
    }

    private static void holdUnverifiedRail(MinecraftServer server,Store store,Job job,Step step,int tick){
        job.railHoldStep=job.cursor;job.waitingSite="waiting_obstacle";job.retryTick=tick+SAVE_FAILURE_RETRY;
        LOG.error("Unresolved rail placement at {}; preserving the unverified order and funds for recovery",step.pos());
        notifyWaiting(job,server.getPlayerList().getPlayer(job.owner),RealtyConstructionNotice.Wait.RAIL_HOLD,step.pos());
        persistRailHold(server,store,job);
    }

    private static void persistRailHold(MinecraftServer server,Store store,Job job){
        if(job.railHoldDurable)return;
        // Unlike an ordinary prefix checkpoint the disputed cell may have changed without moving
        // the cursor; flush it as well. If a save fails, retain the in-memory hold and retry.
        try{if(!flushJobWorld(server,job.dimension))throw new IOException("Cannot save disputed rail world");
            persistProgress(store,job,false,()->true);job.railHoldDurable=true;}
        catch(IOException|RuntimeException failure){LOG.error("Cannot preserve disputed rail manifest",failure);}
    }

    private static void persistProgress(MinecraftServer server, Store store, Job job) throws IOException {
        persistProgress(store, job, job.checkpoint, () -> flushJobWorld(server, job.dimension));
    }

    private static void persistProgress(Store store, Job job, boolean terminal,
                                        java.util.function.BooleanSupplier saveWorld) throws IOException {
        if (job.cursor < job.worldSavedCursor)
            throw new IOException("Realty cursor cannot move backwards");
        // Chunk save first, then the atomic cursor manifest. Neither commit implies the wallet has settled.
        if (job.cursor > job.worldSavedCursor && !saveWorld.getAsBoolean())
            throw new IOException("Cannot confirm realty progress before a successful world save");
        boolean previous = job.checkpoint;
        job.checkpoint = terminal;
        try {
            if(job.deferPistons&&store.pistons!=null)store.pistons.checkpoint();
            store.write(job);
        } catch (IOException | RuntimeException failed) {
            job.checkpoint = previous;
            throw failed;
        }
        job.worldSavedCursor = job.cursor;
        if (job.verifiedFeeStep >= 0) job.feeProofDurable = true;
    }

    private static void persistFeeProof(MinecraftServer server, Store store, Job job) throws IOException {
        if (job.feeProofDurable) return;
        if (job.verifiedFeeStep < 0) throw new IOException("Missing proof of first realty placement");
        persistProgress(store, job, false, () -> flushJobWorld(server, job.dimension));
    }

    private static boolean commitVerifiedFee(MinecraftServer server, Store store, Job job) {
        if (job.feeCaptured) return true;
        try {
            persistFeeProof(server, store, job);
            job.feeCaptured = RealtyWallet.captureOrderFee(server, job.owner, job.request);
            return job.feeCaptured;
        } catch (IOException | RuntimeException unavailable) {
            LOG.warn("Realty fee waiting for the first placement checkpoint", unavailable);
            return false;
        }
    }

    private static boolean settle(MinecraftServer server, Store store, Job job) {
        if(pistonRecoveryBlocked(store,job)||recoveryBlocked(job,server.getPlayerList().getPlayer(job.owner)))return false;
        try {
            if (job.cursor == job.steps.size()) job.abort = false;
            if (!job.checkpoint) {
                // Never finalize a refund or completion for placements the last successful save did not cover.
                persistProgress(store, job, true, () -> flushJobWorld(server, job.dimension));
            }
            if (job.orderFee > 0) {
                if (job.verifiedFeeStep >= 0) {
                    if (!commitVerifiedFee(server, store, job)) return false;
                } else if (!RealtyWallet.releaseOrderFee(server, job.owner, job.request)) {
                    return false; // unlock the held funds without recording a purchase/refund for them
                }
            }
            String status = job.abort ? "cancelled" : job.skippedCount > 0 ? "completed_partial" : "completed";
            long refund = job.order(status).refund();
            if (refund > 0 && !RealtyWallet.refund(server, job.owner, receipt(job.request, "refund"),
                    BigInteger.valueOf(refund))) return false;
            // After a crash, the same refund receipt and order UUID replay without double credit or rows.
            var terminal = job.order(status);
            var history = store.history(job.owner);
            boolean notifyCompletion = completionNoticeAllowed(terminal, history.find(job.request) != null);
            history.record(terminal, job.materials == null ? null : job.materials.snapshot(), speedHistory(job));
            try{var achieved=history.achievementTotals();com.sss.cryptoeconomy.AchievementProgress.realtyCompleted(server,job.owner,achieved.completed(),achieved.spent());}
            catch(RuntimeException error){LOG.debug("Achievement update failed",error);}
            if(job.deferPistons&&store.pistons!=null)store.pistons.release(job.request);
            store.clear();
            if (notifyCompletion) {
                var player = server.getPlayerList().getPlayer(job.owner);
                if (player != null) {
                    try {
                        CryptoEconomy.realtyCompleted(player, terminal.id(), terminal.name(), terminal.spent());
                    } catch (RuntimeException unavailable) {
                        // This presentation cannot make a successfully finalized transaction pending again.
                        LOG.debug("Cannot deliver realty completion notification", unavailable);
                    }
                }
            }
            return true;
        } catch (IOException | RuntimeException unavailable) {
            LOG.warn("Realty settlement awaiting storage recovery", unavailable);
            return false;
        }
    }

    static boolean completionNoticeAllowed(Order terminal, boolean alreadyRecorded) {
        if(alreadyRecorded||terminal.placed()<0||terminal.placed()>terminal.blocks())return false;
        return switch(terminal.status()){
            case "completed" -> terminal.placed()==terminal.blocks();
            case "completed_partial" -> terminal.placed()<terminal.blocks();
            default -> false;
        };
    }

    private static boolean supportsLoaded(ServerLevel level, Step step){
        var first=RealtyAttachmentSupport.direction(step.after());
        var second=RealtyAttachmentSupport.secondDirection(step.after());
        return (first==null||RealtyChunkReadiness.loadedChunk(level,step.pos().relative(first))!=null)
                &&(second==null||RealtyChunkReadiness.loadedChunk(level,step.pos().relative(second))!=null);
    }

    private static void notifyWaiting(Job job,ServerPlayer player,RealtyConstructionNotice.Wait reason,BlockPos pos){
        if(player!=null&&job.notices.first(job.cursor,reason))player.sendSystemMessage(RealtyConstructionNotice.waiting(reason,pos));
    }

    /**
     * Publish logical order first, while both placements still belong to the unpaid suffix.
     * The immutable original plan (including all position/cost/reserve terms) is untouched.
     * The ordinary placement path rechecks consent, chunks, block entities, stock receipts
     * and native survival for the new head on a subsequent tick.
     */
    private static boolean deferToPlannedSupport(MinecraftServer server,Store store,Job job,ServerPlayer player,Step step,
                                                 BlockPos support,RealtyInventoryMaterials.PlacementReceipt receipt,int tick){
        int physical=job.attachmentSupports.plannedIndex(support);
        if(physical<0 || !job.exactAccounting || receipt!=RealtyInventoryMaterials.PlacementReceipt.NONE
                || job.checkpoint||job.abort||job.holdStep>=0||job.railHoldStep>=0)return false;
        int target=job.dependencies.logical(job.research.logicalIndex(physical));
        if(target<=job.cursor)return false; // already-paid or skipped supports remain a real world obstruction
        if(job.research.unreleased(target)){
            var previous=job.research;
            var next=previous.release(b->missingResearch(player,b,false).isEmpty());
            if(next!=previous){
                job.research=next;
                try{persistProgress(server,store,job);}
                catch(IOException|RuntimeException failure){
                    job.research=previous;job.retryTick=tick+SAVE_FAILURE_RETRY;
                    notifyWaiting(job,player,RealtyConstructionNotice.Wait.CHECKPOINT,step.pos());return true;
                }
                target=job.dependencies.logical(job.research.logicalIndex(physical));
            }
            if(job.research.unreleased(target)){
                if(job.waitForObstacle(tick))player.sendSystemMessage(RealtyConstructionNotice.dependency("unresearched",support));
                return true;
            }
        }
        // Confirm no ambiguous stock step or pending fee/retune has escaped the ordinary gate.
        if(job.speedPending() || !job.funded || placementReceipt(job,player)!=RealtyInventoryMaterials.PlacementReceipt.NONE)return false;
        var decision=job.dependencies.check(job.cursor,target,job.steps.size(),job.research,job::stepAt);
        if(decision!=RealtyDependencyOrder.Decision.READY){
            if(job.waitForObstacle(tick))player.sendSystemMessage(RealtyConstructionNotice.dependency(
                    decision==RealtyDependencyOrder.Decision.CYCLE?"cycle":decision==RealtyDependencyOrder.Decision.LIMIT?"limit":"invalid",support));
            return true;
        }
        // No changes to any paid cell, wallet, inventory, cursor or actual world happen here.
        job.dependencies.add(job.cursor,target);
        try{
            persistProgress(server,store,job);
        }catch(IOException|RuntimeException failure){
            job.dependencies.undoLast();job.retryTick=tick+SAVE_FAILURE_RETRY;
            notifyWaiting(job,player,RealtyConstructionNotice.Wait.CHECKPOINT,step.pos());return true;
        }
        job.waitingSite=null;job.waitingMaterials=false;job.obstructedCursor=-1;job.retryTick=tick+1;
        return true;
    }

    private static boolean fireReady(MinecraftServer server,Store store,Job job,ServerPlayer player,ServerLevel level,
                                     Step step,RealtyInventoryMaterials.PlacementReceipt receipt,int tick,boolean allowDeferral){
        if(!RealtyFirePlacement.loaded(level,step.pos(),step.after())){
            job.waitingSite="waiting_terrain";notifyWaiting(job,player,RealtyConstructionNotice.Wait.TERRAIN,step.pos());return false;
        }
        if(step.after().canSurvive(level,step.pos()))return true;
        if(allowDeferral)for(int pass=0;pass<2;pass++)for(var direction:RealtyFirePlacement.supports(step.after())){
            var pos=step.pos().relative(direction);int physical=job.attachmentSupports.plannedIndex(pos);
            if(physical<0)continue;int logical=job.dependencies.logical(job.research.logicalIndex(physical));
            if(logical<=job.cursor||job.research.unreleased(logical)!=(pass==1))continue;
            if(RealtyFirePlacement.candidate(step.after(),job.physicalAfter(physical),level,pos,direction)
                    && deferToPlannedSupport(server,store,job,player,step,pos,receipt,tick))return false;
        }
        if(job.waitForObstacle(tick))player.sendSystemMessage(step.after().is(Blocks.SOUL_FIRE)
                ?RealtyConstructionNotice.missingSupport(step.pos().below(),step.after()):RealtyConstructionNotice.fireSupport(step.pos()));
        return false;
    }

    private static void pauseMissingSupport(Job job,ServerPlayer player,Step step,BlockPos support,int tick){
        if(job.waitForObstacle(tick))player.sendSystemMessage(RealtyConstructionNotice.missingSupport(support,step.after()));
    }

    private static void pauseObstruction(Job job,ServerPlayer player,Step step,BlockState actual,int tick){
        // Keep the cursor and all confirmed terms untouched. Retry at most once per second.
        if(job.waitForObstacle(tick)) {
            LOG.info("Realty job {} paused at {}: quoted {}, target {}, actual {}",job.request,step.pos(),
                    step.before(),step.after(),actual);
            boolean protectedSite=!bedMateValid(player,job,step)
                    || RealtyContainerRemoval.protectedAt(player.level(),step.pos(),actual,false);
            player.sendSystemMessage(RealtyConstructionNotice.obstruction(step.pos(),step.before(),actual,protectedSite));
        }
    }

    private static void notice(ServerPlayer player, Job job, String state) {
        if (successfulStatus(state)) return; // the existing completion banner handles success
        player.sendSystemMessage(Component.translatableWithFallback("screen.crypto_economy.realty."+state,
                "Construction stopped (%s/%s). The rest was refunded.",
                job.cursor-job.skippedCount,job.steps.size()));
    }

    static boolean successfulStatus(String status){
        return "completed".equals(status)||"completed_partial".equals(status);
    }

    private static UUID receipt(UUID request, String phase) {
        return UUID.nameUUIDFromBytes(("crypto_economy:realty:" + phase + ":" + request).getBytes(StandardCharsets.UTF_8));
    }

    static long consumedCents(long[] costs, int placed) {
        if (placed < 0 || placed > costs.length) throw new IllegalArgumentException("Invalid placement progress");
        long spent = 0;
        for (int i = 0; i < placed; i++) {
            if (costs[i] <= 0) throw new IllegalArgumentException("Invalid placement cost");
            spent = Math.addExact(spent, costs[i]);
        }
        return spent;
    }

    static String cleanName(String name) {
        if (name == null || name.equals(OLD_DEFAULT_NAME)
                || (name.length() == NAME_UNITS && OLD_DEFAULT_NAME.startsWith(name))) return DEFAULT_NAME;
        var safe = new StringBuilder(NAME_UNITS);
        for (int i = 0; i < name.length() && safe.length() < NAME_UNITS;) {
            int cp = name.codePointAt(i);
            int units = Character.charCount(cp);
            i += units;
            if (Character.isISOControl(cp) || Character.getType(cp) == Character.FORMAT
                    || Character.getType(cp) == Character.SURROGATE) continue;
            if (safe.length() + units > NAME_UNITS) break;
            safe.appendCodePoint(cp);
        }
        String clean = safe.toString().strip();
        return clean.isEmpty() ? DEFAULT_NAME : clean;
    }

    static Result reject(String code) {
        DiagnosticProbe.reject("realty","server_action",RealtyPlacementFeedback.diagnosticCode(code));
        return new Result(false, code, 0, 0);
    }
    private static Result result(Job job, String code) { return new Result(true, code, job.cursor-job.skippedCount, job.steps.size()); }
    // A replay, history query, refund or ordinary progress never repeats the purchase presentation.
    private static Result purchased(Job job, RealtyQuote.Quote accepted) {
        return new Result(true, "started", job.cursor, job.steps.size(),
                new PurchaseNotice(job.request, job.name, accepted.total()));
    }
    static boolean validSavedTerms(BlockState before, BlockState after, long cost, long fee, boolean full) {
        return cost>0 && safeOutput(after) && before!=after && fee>=0 && fee<=cost
                && (full || (fee==0 && !after.isAir()))
                && (!before.hasBlockEntity() || RealtyContainerRemoval.candidate(before))
                && (!full || ((!before.isAir())==(fee>0) && safeOutput(before)))
                && (!after.isAir() || (!before.isAir() && after.is(Blocks.AIR) && fee==cost));
    }

    private static final java.util.concurrent.ExecutorService RECOVERY_IO =
            java.util.concurrent.Executors.newSingleThreadExecutor(r->{var t=new Thread(r,"Crypto Economy realty recovery"); t.setDaemon(true);return t;});

    private static Store store(MinecraftServer server) {
        Store current=STORES.get(server);
        if(current==null) {
            Path file=com.sss.cryptoeconomy.WorldDataPaths.directory(server.getWorldPath(LevelResource.ROOT)).resolve("crypto_economy-realty-job.dat");
            if(Files.exists(file)) {
                current=new Store(file,true);
                // The worker reads frozen registry definitions and files only, not the world, queue or wallet.
                // While it runs, all money-changing paths see an unhealthy placeholder and refuse new orders.
                current.recovering=java.util.concurrent.CompletableFuture.supplyAsync(()->new Store(file),RECOVERY_IO);
            } else current=new Store(file);
            current.pistons=new RealtyPistonDeferral(file);
            STORES.put(server,current);
        }
        if(current.recovering!=null && current.recovering.isDone()) {
            var pending=current.recovering; current.recovering=null;
            var pistonState=current.pistons;
            try {current=pending.join();current.pistons=pistonState;STORES.put(server,current);}
            catch(RuntimeException failed){LOG.error("Cannot initialize realty queue",failed);}
        }
        return current;
    }

    static final class CheckpointTooLarge extends IOException {
        CheckpointTooLarge() { super("Realty job exceeds the checkpoint size limit"); }
    }

    static void ensureCheckpointSize(Path file) throws IOException {
        if (Files.size(file) > MAX_CHECKPOINT_BYTES) throw new CheckpointTooLarge();
    }

    private static final class Store {
        private final Path file;
        private RealtyPistonDeferral pistons;
        // Every history edit is durable before it becomes visible. Idle readers can be evicted safely.
        private final Map<UUID, RealtyOrderHistory> histories = new java.util.LinkedHashMap<>(64,.75f,true) {
            @Override protected boolean removeEldestEntry(Map.Entry<UUID, RealtyOrderHistory> eldest) {
                return size() > 64;
            }
        };
        private boolean healthy = true;
        private Job job;
        private UUID publishedPlan;
        private java.util.concurrent.CompletableFuture<Store> recovering;
        private Store(Path file,boolean placeholder){this.file=file;this.healthy=false;}
        private Path planFile() {return file.resolveSibling(file.getFileName()+".plan");}
        Store(Path file) {
            this.file = file;
            if (!Files.exists(file)) return;
            try {
                ensureCheckpointSize(file);
                var tag = LitematicReader.readNbt(file,MAX_CHECKPOINT_BYTES,MAX_CHECKPOINT_NBT_BYTES,false);
                var steps = PortNbt.list(tag,"steps", Tag.TAG_COMPOUND);
                int version = tag.getIntOr("version",0);
                boolean deferPistons=version==21;
                if(deferPistons){
                    if(!PortNbt.contains(tag,"pistonBase",Tag.TAG_INT))throw new IOException("Incomplete piston deferral manifest");
                    version=tag.getIntOr("pistonBase",0);
                    if(version<5||version>20)throw new IOException("Invalid piston deferral version");
                }else if(tag.contains("pistonBase"))throw new IOException("Unversioned piston deferral");
                boolean hasDependencyOrder=version==20;
                if(hasDependencyOrder){
                    if(!PortNbt.contains(tag,"dependencyBase",Tag.TAG_INT)||!PortNbt.contains(tag,"dependencySwaps",Tag.TAG_LONG_ARRAY))
                        throw new IOException("Incomplete dependency order manifest");
                    version=tag.getIntOr("dependencyBase",0);
                    if(version<5||version>19)throw new IOException("Invalid dependency order version");
                }else if(tag.contains("dependencyBase")||tag.contains("dependencySwaps"))throw new IOException("Unversioned dependency order");
                boolean hasRailHold=version==19;
                if(hasRailHold){
                    if(!PortNbt.contains(tag,"railHoldBase",Tag.TAG_INT)||!PortNbt.contains(tag,"railHoldStep",Tag.TAG_INT))
                        throw new IOException("Incomplete rail recovery checkpoint");
                    version=tag.getIntOr("railHoldBase",0);
                    if(version<3||version>18)throw new IOException("Invalid rail recovery version");
                }else if(tag.contains("railHoldBase")||tag.contains("railHoldStep"))throw new IOException("Unversioned rail recovery");
                boolean hasUnsupported=version==18;
                if(hasUnsupported){
                    if(!PortNbt.contains(tag,"supportBase",Tag.TAG_INT)||!PortNbt.contains(tag,"skippedUnsupported",Tag.TAG_LONG_ARRAY))
                        throw new IOException("Incomplete unsupported attachment checkpoint");
                    version=tag.getIntOr("supportBase",0);
                    if(version<5||version>17)throw new IOException("Invalid unsupported attachment checkpoint version");
                }else if(tag.contains("supportBase")||tag.contains("skippedUnsupported"))
                    throw new IOException("Unversioned unsupported attachment checkpoint");
                boolean hasTerrain=version==17;
                if(hasTerrain){
                    if(!PortNbt.contains(tag,"terrainBase",Tag.TAG_INT)||!PortNbt.contains(tag,"satisfiedExisting",Tag.TAG_LONG_ARRAY)
                            ||!PortNbt.contains(tag,"waivedBreak",Tag.TAG_LONG_ARRAY))
                        throw new IOException("Incomplete terrain checkpoint");
                    version=tag.getIntOr("terrainBase",0);
                    if(version<5||version>16)throw new IOException("Invalid terrain checkpoint version");
                }else if(tag.contains("terrainBase")||tag.contains("satisfiedExisting")||tag.contains("waivedBreak"))
                    throw new IOException("Unversioned terrain checkpoint");
                boolean hasFlow=version==16;
                if(hasFlow){
                    if(!PortNbt.contains(tag,"flowBase",Tag.TAG_INT)||!PortNbt.contains(tag,"satisfiedFlow",Tag.TAG_LONG_ARRAY))
                        throw new IOException("Incomplete naturally filled flow checkpoint");
                    version=tag.getIntOr("flowBase",0);
                    if(version<5||version>15)throw new IOException("Invalid naturally filled flow version");
                }else if(tag.contains("flowBase")||tag.contains("satisfiedFlow"))throw new IOException("Unversioned naturally filled flow");
                boolean hasWater=version==15;
                if(hasWater){
                    if(!PortNbt.contains(tag,"waterBase",Tag.TAG_INT)||!PortNbt.contains(tag,"satisfiedWater",Tag.TAG_LONG_ARRAY))
                        throw new IOException("Incomplete naturally filled water checkpoint");
                    version=tag.getIntOr("waterBase",0);
                    if(version<5||version>14)throw new IOException("Invalid naturally filled water version");
                }else if(tag.contains("waterBase")||tag.contains("satisfiedWater"))throw new IOException("Unversioned naturally filled water");
                boolean hasResearch=version==14;
                if(hasResearch){
                    if(!PortNbt.contains(tag,"researchBase",Tag.TAG_INT)||!PortNbt.contains(tag,"researchRuns",Tag.TAG_LIST))
                        throw new IOException("Incomplete research queue");
                    version=tag.getIntOr("researchBase",0);
                    if(version<5||version>13)throw new IOException("Invalid research queue version");
                }else if(tag.contains("researchBase")||tag.contains("researchRuns"))throw new IOException("Unversioned research queue");
                boolean held=version==13;
                if (held) {
                    if (!PortNbt.contains(tag,"stockBase",Tag.TAG_INT) || !PortNbt.contains(tag,"stockHold",Tag.TAG_INT))
                        throw new IOException("Incomplete disputed realty checkpoint");
                    version=tag.getIntOr("stockBase",0);
                    if (version<8 || version>12) throw new IOException("Invalid disputed realty terms");
                } else if (tag.contains("stockHold") || tag.contains("stockBase"))
                    throw new IOException("Unversioned disputed realty checkpoint");
                boolean full = version >= 3 && tag.getBooleanOr("full",false);
                boolean breakdown = version >= 3 && tag.getBooleanOr("breakdown",false);
                if (full && !breakdown) throw new IOException("Missing full-replacement breakdown");
                boolean unitStock=version==12;
                boolean retuned=version==11 || (unitStock && PortNbt.contains(tag,"retunes",Tag.TAG_LIST));
                boolean skips = version == 10 || retuned || unitStock;
                boolean fiveSpeeds = version == 9 || (skips && PortNbt.contains(tag,"placementSpeed",Tag.TAG_STRING));
                if (fiveSpeeds && (!PortNbt.contains(tag,"placementSpeed", Tag.TAG_STRING) || !tag.getBooleanOr("exact",false)
                        || !PortNbt.contains(tag,"packedPlan", Tag.TAG_BYTE)))
                    throw new IOException("Missing five-speed realty terms");
                RealtySpeed placementSpeed = fiveSpeeds ? RealtySpeed.valueOf(tag.getStringOr("placementSpeed","")) : null;
                boolean inventory = version == 8 || version==10 || unitStock || ((fiveSpeeds||retuned) && tag.contains("stockBlocks"));
                boolean augmented = version == 7 || ((inventory || fiveSpeeds || retuned) && tag.contains("speedAt"));
                boolean packed = version == 6 || ((augmented || inventory || fiveSpeeds || retuned) && tag.getBooleanOr("packedPlan",false));
                boolean unanchored = augmented && tag.getBooleanOr("legacyUnanchored",false);
                if (unanchored && (packed || tag.getBooleanOr("exact",false) || tag.contains("offerOrigin") || tag.contains("offerRadius")))
                    throw new IOException("Invalid unanchored legacy order");
                boolean anchored = version >= 4 && !unanchored;
                if (anchored && !PortNbt.contains(tag,"offerOrigin", Tag.TAG_LONG)) throw new IOException("Missing placement origin");
                if (anchored && tag.contains("offerRadius") && !PortNbt.contains(tag,"offerRadius", Tag.TAG_INT))
                    throw new IOException("Invalid saved placement radius");
                int savedRadius = PortNbt.contains(tag,"offerRadius", Tag.TAG_INT) ? tag.getIntOr("offerRadius",0) : RealtyPlacementRange.LEGACY_RADIUS;
                var range = anchored ? new RealtyPlacementRange(BlockPos.of(tag.getLongOr("offerOrigin",0L)), savedRadius) : null;
                if ((version < 1 || version > 12)
                        || ((augmented || inventory) && (!PortNbt.contains(tag,"packedPlan", Tag.TAG_BYTE) || !PortNbt.contains(tag,"exact", Tag.TAG_BYTE)))
                        || (packed ? !steps.isEmpty() || !PortNbt.contains(tag,"exact",Tag.TAG_BYTE)
                        : steps.isEmpty() || steps.size() > 300_000))
                    throw new IOException("Invalid realty placement checkpoint");
                var dimension = ResourceKey.create(Registries.DIMENSION, Identifier.parse(tag.getStringOr("dimension","")));
                long laborRate = PortNbt.contains(tag,"laborRate", Tag.TAG_LONG) ? tag.getLongOr("laborRate",0L) : -1;
                List<Step> plan = packed ? RealtyPackedPlan.read(planFile(),PortNbt.uuid(tag,"request"),range,full,laborRate)
                        : new ArrayList<Step>(steps.size());
                if (packed && tag.getIntOr("count",0)!=plan.size()) throw new IOException("Realty plan size mismatch");
                long total = packed ? tag.getLongOr("total",0L) : 0; // constructor independently sums the packed plan
                var seen = new HashSet<BlockPos>();
                for (int i = 0; i < steps.size(); i++) {
                    var item = steps.getCompoundOrEmpty(i);
                    var pos = BlockPos.of(item.getLongOr("pos",0L));
                    var before = LitematicReader.frozenBlockState(item.getCompoundOrEmpty("before"));
                    var after = LitematicReader.frozenBlockState(item.getCompoundOrEmpty("after"));
                    long cost = item.getLongOr("cost",0L);
                    long fee = version >= 3 ? item.getLongOr("breakFee",0L) : 0;
                    if (cost <= 0 || (range != null && !range.contains(pos)) || !seen.add(pos) || !safeOutput(after) || before == after || fee < 0 || fee > cost
                            || (!full && (fee != 0 || after.isAir()))
                            || (before.hasBlockEntity() && !RealtyContainerRemoval.candidate(before))
                            || (full && ((!before.isAir()) != (fee > 0) || !safeOutput(before)))
                            || (after.isAir() && (before.isAir() || !after.is(Blocks.AIR) || fee != cost)))
                        throw new IOException("Invalid realty checkpoint cell");
                    total = Math.addExact(total, cost);
                    plan.add(new Step(pos, before, after, cost, fee));
                }
                long time = PortNbt.contains(tag,"time", Tag.TAG_LONG) ? tag.getLongOr("time",0L) : Files.getLastModifiedTime(file).toMillis();
                if (time <= 0) throw new IOException("Invalid realty order time");
                if ((full && laborRate < 0) || (laborRate != -1 && (laborRate <= 0
                        || (!packed && plan.stream().anyMatch(step -> !step.after().isAir() && step.cost() - step.breakFee() < laborRate)))))
                    throw new IOException("Invalid realty labor rate");
                boolean exact = version == 5 || ((packed || augmented || inventory || fiveSpeeds || retuned) && tag.getBooleanOr("exact",false));
                if (exact && (!PortNbt.contains(tag,"orderFee", Tag.TAG_LONG) || !PortNbt.contains(tag,"feePlacementProof", Tag.TAG_INT)))
                    throw new IOException("Missing realty fee accounting");
                long orderFee = exact ? tag.getLongOr("orderFee",0L) : 0;
                int feeProof = exact ? tag.getIntOr("feePlacementProof",0) : -1;
                Job loaded = new Job(PortNbt.uuid(tag,"request"), PortNbt.uuid(tag,"owner"), dimension,
                        tag.getBooleanOr("fast",false), total, plan, cleanName(tag.getStringOr("name","")), time, laborRate, full, breakdown,
                        range, orderFee, exact, placementSpeed);
                if(deferPistons&&(!exact||!pistonPlan(plan)))throw new IOException("Invalid piston deferral plan");
                loaded.deferPistons=deferPistons;
                if (inventory) {
                    var list = PortNbt.list(tag,"stockBlocks",Tag.TAG_STRING);
                    var ids = new HashSet<String>();
                    for (int i=0;i<list.size();i++) ids.add(list.getStringOr(i,""));
                    if (!exact || ids.isEmpty() || ids.size()!=list.size())
                        throw new IOException("Invalid inventory supply terms");
                    loaded.useStock(ids);
                    if(unitStock!=loaded.multiUnitStock())throw new IOException("Invalid inventory supply units version");
                    // Never let an inventory-paid cell switch to a purchased or unsupported state on recovery.
                    for (Step step : plan) {
                        Item supplied=loaded.stockItems.get(step.after().getBlock());
                        if(supplied!=null && (RealtyInventoryMaterials.item(step.after())!=supplied
                                || !RealtyQuote.validFrozenStockCharge(step.after(),step.cost()-step.breakFee()-laborRate)))
                            throw new IOException("Invalid inventory supply cell cost or state");
                    }
                }
                int progress = tag.getIntOr("cursor",0);
                if(hasResearch){
                    if(!exact||progress<0||progress>plan.size())throw new IOException("Invalid saved research progress");
                    loaded.research=RealtyResearchQueue.load(PortNbt.list(tag,"researchRuns",Tag.TAG_COMPOUND),plan.size(),progress,
                            i->loaded.physicalAfter(i).getBlock());
                    if(loaded.research.physical.stream().anyMatch(r->loaded.stockItems.containsKey(r.block())))
                        throw new IOException("Inventory material cannot be a research run");
                }
                if(hasDependencyOrder){
                    if(!exact||progress<0||progress>plan.size())throw new IOException("Invalid dependency order prefix");
                    loaded.dependencies=RealtyDependencyOrder.load(PortNbt.longArray(tag,"dependencySwaps"),progress,plan.size(),loaded.research,plan::get);
                }
                if (feeProof < -1 || feeProof >= progress || (feeProof >= 0
                        && (feeProof >= plan.size() || orderFee <= 0 || loaded.afterAt(feeProof).isAir())))
                    throw new IOException("Invalid first realty placement proof");
                loaded.verifiedFeeStep = feeProof;
                loaded.feeProofDurable = feeProof >= 0;
                loaded.abort = tag.getBooleanOr("abort",false);
                loaded.manualPause = tag.getBooleanOr("manualPause",false);
                loaded.checkpoint = tag.getBooleanOr("checkpoint",false);
                if (progress < 0 || progress > plan.size() || total != tag.getLongOr("total",0L)
                        || (loaded.checkpoint && !loaded.abort && progress != plan.size()))
                    throw new IOException("Invalid realty job progress");
                var skipBits=skips?java.util.BitSet.valueOf(PortNbt.longArray(tag,"skippedStock")):new java.util.BitSet();
                if(hasWater){
                    var bits=java.util.BitSet.valueOf(PortNbt.longArray(tag,"satisfiedWater"));
                    if(!exact || bits.isEmpty() || bits.length()>progress || skipBits.intersects(bits))
                        throw new IOException("Invalid naturally filled water cursor");
                    loaded.satisfiedWater.or(bits);
                    skipBits.or(bits);
                }
                if(hasFlow){
                    var bits=java.util.BitSet.valueOf(PortNbt.longArray(tag,"satisfiedFlow"));
                    if(!exact || bits.isEmpty() || bits.length()>progress || skipBits.intersects(bits))
                        throw new IOException("Invalid naturally filled flow cursor");
                    loaded.satisfiedFlow.or(bits);
                    skipBits.or(bits);
                }
                if(hasTerrain){
                    var satisfied=java.util.BitSet.valueOf(PortNbt.longArray(tag,"satisfiedExisting"));
                    var waived=java.util.BitSet.valueOf(PortNbt.longArray(tag,"waivedBreak"));
                    if(!exact || (!full&&!waived.isEmpty()) || (satisfied.isEmpty()&&waived.isEmpty()) || satisfied.length()>progress
                            || waived.length()>progress || skipBits.intersects(satisfied) || skipBits.intersects(waived)
                            || satisfied.intersects(waived)) throw new IOException("Invalid terrain checkpoint cursor");
                    for(int i=satisfied.nextSetBit(0);i>=0;i=satisfied.nextSetBit(i+1))
                        if(!loaded.eligibleExisting(loaded.stepAt(i)))throw new IOException("Invalid externally satisfied step");
                    for(int i=waived.nextSetBit(0);i>=0;i=waived.nextSetBit(i+1))
                        if(!loaded.eligibleWaivedBreak(loaded.stepAt(i)))throw new IOException("Invalid waived break fee");
                    loaded.satisfiedExisting.or(satisfied);
                    loaded.waivedBreak.or(waived);
                    skipBits.or(satisfied);
                }
                if(hasUnsupported){
                    var bits=java.util.BitSet.valueOf(PortNbt.longArray(tag,"skippedUnsupported"));
                    if(!exact || bits.isEmpty() || bits.length()>progress || skipBits.intersects(bits) || loaded.waivedBreak.intersects(bits))
                        throw new IOException("Invalid unsupported attachment cursor");
                    loaded.skippedUnsupported.or(bits);skipBits.or(bits);
                }
                if(skipBits.length()>progress||(feeProof>=0&&skipBits.get(feeProof)))throw new IOException("Invalid skipped cursor");
                for(int i=skipBits.nextSetBit(0);i>=0;i=skipBits.nextSetBit(i+1)){
                    if(loaded.satisfiedWater.get(i) ? !loaded.freeWaterStep(loaded.stepAt(i)) :
                            loaded.satisfiedFlow.get(i) ? !loaded.frozenFlowStep(loaded.stepAt(i)) :
                            loaded.skippedUnsupported.get(i) ? !loaded.eligibleUnsupported(loaded.stepAt(i)) :
                            loaded.satisfiedExisting.get(i) ? !loaded.eligibleExisting(loaded.stepAt(i)) :
                            !loaded.stockItems.containsKey(loaded.afterAt(i).getBlock()))
                        throw new IOException("Invalid unbilled realty step");
                }
                if (loaded.steps instanceof RealtyPackedPlan p) {
                    var prefix=p.aggregate(progress,loaded.materials,laborRate,true,loaded.research,skipBits,loaded.dependencies);
                    for(int i=skipBits.nextSetBit(0);i>=0;i=skipBits.nextSetBit(i+1)){
                        loaded.cursor=i;loaded.advanceSkipped();
                    }
                    loaded.cursor=progress; loaded.spent=prefix.costs(); loaded.cleared=prefix.clears();
                    loaded.spentBreakFee=prefix.fees();
                    // Net material cost is identical after waiving a break: cost and fee fall together.
                    for(int i=loaded.waivedBreak.nextSetBit(0);i>=0;i=loaded.waivedBreak.nextSetBit(i+1)){
                        long fee=loaded.stepAt(i).breakFee();
                        loaded.spent=Math.subtractExact(loaded.spent,fee);
                        loaded.spentBreakFee=Math.subtractExact(loaded.spentBreakFee,fee);
                    }
                    publishedPlan=loaded.request;
                } else {
                    for(int i=0;i<progress;i++){
                        if(skipBits.get(i))loaded.advanceSkipped();else loaded.advance(loaded.waivedBreak.get(i));
                    }
                }
                if(skips){
                    var budget=tag.getCompoundOrEmpty("skipStockBudget");
                    for(String id:budget.keySet()){
                        if(!loaded.stockIds.contains(id)||!PortNbt.contains(budget,id,Tag.TAG_INT))throw new IOException("Invalid stock budget");
                        Block block=BuiltInRegistries.BLOCK.getValue(Identifier.parse(id));
                        int amount=budget.getIntOr(id,0);
                        if(amount<=0||amount>loaded.materials.plannedUnits(BuiltInRegistries.BLOCK.getKey(block)))
                            throw new IOException("Invalid skip quantity");
                        loaded.skipBudget.put(block,amount);
                    }
                }
                // The recovered manifest is the only acknowledged prefix; never infer cursor from world state.
                loaded.worldSavedCursor = progress;
                loaded.restoredManifest = true;
                if(hasRailHold){
                    if(loaded.abort||loaded.checkpoint||progress>=plan.size()||tag.getIntOr("railHoldStep",-1)!=progress
                            ||!RealtyRailPlacement.vanilla(loaded.afterAt(progress)))throw new IOException("Invalid rail hold step");
                    loaded.railHoldStep=progress;loaded.railHoldDurable=true;
                }
                loaded.restoredStock = !loaded.stockItems.isEmpty() && !loaded.checkpoint && progress<loaded.steps.size();
                if (held) {
                    if (!loaded.restoredStock || tag.getIntOr("stockHold",0)!=progress
                            || !loaded.stockItems.containsKey(loaded.afterAt(progress).getBlock()))
                        throw new IOException("Invalid disputed realty step");
                    loaded.holdStep=progress;
                    loaded.holdPublished=true;
                }
                if (augmented) {
                    restoreUpgrade(tag, loaded);
                    loaded.skippedSinceUpgrade=loaded.skipped.get(loaded.upgrade.at(),progress).cardinality();
                    for(int i=loaded.satisfiedExisting.nextSetBit(loaded.upgrade.at());i>=0;i=loaded.satisfiedExisting.nextSetBit(i+1))
                        if(loaded.afterAt(i).isAir())loaded.skippedClearsSinceUpgrade++;
                }
                if(retuned)restoreRetunes(tag,loaded);
                job = loaded;
            } catch (IOException | RuntimeException corrupt) {
                healthy = false;
                LOG.error("Realty queue not loaded; kept the original checkpoint at {}", file.getFileName(), corrupt);
            }
        }

        private static void restoreUpgrade(CompoundTag tag, Job job) throws IOException {
            if (!PortNbt.contains(tag,"speedAt", Tag.TAG_INT) || !PortNbt.contains(tag,"speedBefore", Tag.TAG_INT)
                    || !PortNbt.contains(tag,"speedApplied", Tag.TAG_BYTE) || job.fast || job.laborRate <= 0 || job.speedDelta() <= 0)
                throw new IOException("Invalid realty speed upgrade");
            var instant = new SpeedUpgrade(tag.getIntOr("speedAt",0), tag.getIntOr("speedBefore",0), tag.getBooleanOr("speedApplied",false));
            if (instant.at() < 0 || instant.at() >= job.steps.size() || instant.at() > job.cursor
                    || instant.solidsBefore() < 0 || instant.solidsBefore() >= job.steps.size() - job.clears
                    || (!instant.applied() && (!job.manualPause || job.abort || job.checkpoint || instant.at() != job.cursor)))
                throw new IOException("Invalid realty speed boundary");
            int solids;
            if (instant.at() == job.cursor) solids = job.processedSolids();
            else if (job.steps instanceof RealtyPackedPlan p) solids = instant.at() - p.aggregate(instant.at(), null, 0, false,job.research,null,job.dependencies).clears();
            else solids = (int)java.util.stream.IntStream.range(0,instant.at()).filter(i->!job.afterAt(i).isAir()).count();
            if (solids != instant.solidsBefore()) throw new IOException("Invalid realty speed accounting");
            job.upgrade = instant;
            Math.addExact(Math.addExact(job.total, job.orderFee), job.speedTotal());
            // The runtime reconciles even an applied overlay against the exact wallet receipt before running.
        }

        private static void restoreRetunes(CompoundTag tag,Job job) throws IOException {
            var rows=PortNbt.list(tag,"retunes",Tag.TAG_COMPOUND);
            var seen=new HashSet<UUID>();
            if(!job.exactAccounting||rows.isEmpty()||rows.size()>MAX_RETUNES)throw new IOException("Invalid speed adjustments");
            int cursor=0,clears=0,placed=0;
            long rate=job.upgrade!=null&&job.upgrade.applied()?job.acceleratedRate():job.laborRate;
            for(int i=0;i<rows.size();i++){
                var row=rows.getCompoundOrEmpty(i);
                var speed=RealtySpeed.valueOf(row.getStringOr("mode",""));
                int at=row.getIntOr("at",0);boolean applied=row.getBooleanOr("applied",false);
                if(at<cursor||at>job.cursor||job.upgrade!=null&&at<job.upgrade.at()
                        ||!applied&&(i!=rows.size()-1||at!=job.cursor||!job.manualPause||job.abort||job.checkpoint))
                    throw new IOException("Invalid speed boundary");
                while(cursor<at){
                    if(job.afterAt(cursor).isAir())clears++;
                    else if(!job.skipped.get(cursor))placed++;
                    cursor++;
                }
                int remaining=job.steps.size()-job.clears-(at-clears);
                var token=PortNbt.uuid(row,"token");
                if(remaining<=0||!seen.add(token)||row.getIntOr("remaining",0)!=remaining||row.getIntOr("placed",0)!=placed
                        ||row.getLongOr("from",0L)!=rate||row.getLongOr("to",0L)<=0||row.getLongOr("to",0L)>15_000)
                    throw new IOException("Invalid speed accounting snapshot");
                job.retunes.add(new Retune(token,speed,at,placed,remaining,rate,row.getLongOr("to",0L),applied));
                rate=row.getLongOr("to",0L);
            }
        }

        private RealtyOrderHistory history(UUID owner) throws IOException {
            RealtyOrderHistory history = histories.get(owner);
            if (history == null) {
                history = RealtyOrderHistory.open(file.getParent().resolve("crypto_economy-realty-history"), owner);
                histories.put(owner, history);
            }
            return history;
        }

        private void write(Job job) throws IOException {
            var tag = new CompoundTag();
            boolean packed = job.steps instanceof RealtyPackedPlan;
            var stockSkips=(java.util.BitSet)job.skipped.clone();
            stockSkips.andNot(job.satisfiedWater);
            stockSkips.andNot(job.satisfiedFlow);
            stockSkips.andNot(job.satisfiedExisting);
            stockSkips.andNot(job.skippedUnsupported);
            tag.putInt("version", job.multiUnitStock()?12:!job.retunes.isEmpty()?11:!stockSkips.isEmpty()||!job.skipBudget.isEmpty() ? 10 : job.placementSpeed != null ? 9
                    : !job.stockIds.isEmpty() ? 8 : job.upgrade != null ? 7 : packed ? 6 : job.exactAccounting ? 5 : job.range == null ? 3 : 4);
            if (job.holdStep>=0) {
                if (job.holdStep!=job.cursor || !job.restoredStock || job.checkpoint || job.cursor>=job.steps.size()
                        || !job.stockItems.containsKey(job.afterAt(job.cursor).getBlock()))
                    throw new IOException("Invalid disputed realty step");
                // Earlier releases reject version 13; they must never reinterpret a hold as a refund.
                tag.putInt("stockBase",tag.getIntOr("version",0));
                tag.putInt("stockHold",job.holdStep);
                tag.putInt("version",13);
            }
            if(job.research!=RealtyResearchQueue.EMPTY){
                tag.putInt("researchBase",tag.getIntOr("version",0));tag.putInt("version",14);
                tag.put("researchRuns",job.research.save());
            }
            if(!job.satisfiedWater.isEmpty()){
                tag.putInt("waterBase",tag.getIntOr("version",0));tag.putInt("version",15);
                tag.putLongArray("satisfiedWater",job.satisfiedWater.toLongArray());
            }
            if(!job.satisfiedFlow.isEmpty()){
                tag.putInt("flowBase",tag.getIntOr("version",0));tag.putInt("version",16);
                tag.putLongArray("satisfiedFlow",job.satisfiedFlow.toLongArray());
            }
            if(!job.satisfiedExisting.isEmpty()||!job.waivedBreak.isEmpty()){
                tag.putInt("terrainBase",tag.getIntOr("version",0));tag.putInt("version",17);
                tag.putLongArray("satisfiedExisting",job.satisfiedExisting.toLongArray());
                tag.putLongArray("waivedBreak",job.waivedBreak.toLongArray());
            }
            if(!job.skippedUnsupported.isEmpty()){
                tag.putInt("supportBase",tag.getIntOr("version",0));tag.putInt("version",18);
                tag.putLongArray("skippedUnsupported",job.skippedUnsupported.toLongArray());
            }
            if(job.railHoldStep>=0){
                if(job.railHoldStep!=job.cursor||job.abort||job.checkpoint||job.cursor>=job.steps.size()
                        ||!RealtyRailPlacement.vanilla(job.afterAt(job.cursor)))throw new IOException("Invalid rail hold step");
                tag.putInt("railHoldBase",tag.getIntOr("version",0));tag.putInt("railHoldStep",job.railHoldStep);tag.putInt("version",19);
            }
            if(!job.dependencies.unchanged()){
                tag.putInt("dependencyBase",tag.getIntOr("version",0));
                tag.putLongArray("dependencySwaps",job.dependencies.save());tag.putInt("version",20);
            }
            if(job.deferPistons){
                tag.putInt("pistonBase",tag.getIntOr("version",0));tag.putInt("version",21);
            }
            if(!job.retunes.isEmpty()){
                tag.putBoolean("packedPlan",packed);tag.putBoolean("exact",job.exactAccounting);
                var changes=new ListTag();
                for(var change:job.retunes){
                    var row=new CompoundTag();
                    PortNbt.putUuid(row,"token",change.token());row.putString("mode",change.speed().name());
                    row.putInt("at",change.at());row.putInt("placed",change.placedSolids());row.putInt("remaining",change.remaining());
                    row.putLong("from",change.from());row.putLong("to",change.to());row.putBoolean("applied",change.applied());
                    changes.add(row);
                }
                tag.put("retunes",changes);
            }
            if(!stockSkips.isEmpty()||!job.skipBudget.isEmpty()){
                tag.putLongArray("skippedStock",stockSkips.toLongArray());
                var budget=new CompoundTag();
                job.skipBudget.forEach((block,count)->budget.putInt(BuiltInRegistries.BLOCK.getKey(block).toString(),count));
                tag.put("skipStockBudget",budget);
            }
            if (job.placementSpeed != null) {
                tag.putString("placementSpeed", job.placementSpeed.name());
                tag.putBoolean("packedPlan", packed);
                tag.putBoolean("exact", job.exactAccounting);
            }
            if (!job.stockIds.isEmpty()) {
                tag.putBoolean("packedPlan",packed);
                tag.putBoolean("exact",job.exactAccounting);
                var stock = new ListTag();
                job.stockIds.stream().sorted().forEach(id -> stock.add(net.minecraft.nbt.StringTag.valueOf(id)));
                tag.put("stockBlocks",stock);
            }
            if (job.upgrade != null) {
                tag.putBoolean("packedPlan", packed);
                tag.putBoolean("exact", job.exactAccounting);
                if (job.range == null) tag.putBoolean("legacyUnanchored", true);
                tag.putInt("speedAt", job.upgrade.at());
                tag.putInt("speedBefore", job.upgrade.solidsBefore());
                tag.putBoolean("speedApplied", job.upgrade.applied());
            }
            if(packed) {
                tag.putBoolean("exact", job.exactAccounting); tag.putInt("count",job.steps.size());
                if(!job.request.equals(publishedPlan)) {
                    ((RealtyPackedPlan)job.steps).publish(planFile(),job.request);
                    publishedPlan=job.request;
                }
            }
            if (job.exactAccounting) {
                tag.putLong("orderFee", job.orderFee);
                tag.putInt("feePlacementProof", job.verifiedFeeStep);
            }
            if (job.range != null) {
                tag.putLong("offerOrigin", job.range.center().asLong());
                tag.putInt("offerRadius", job.range.radius());
            }
            tag.putBoolean("full", job.full);
            tag.putBoolean("breakdown", job.breakdownKnown);
            tag.putString("name", job.name);
            tag.putLong("time", job.timeMs);
            PortNbt.putUuid(tag,"request", job.request);
            PortNbt.putUuid(tag,"owner", job.owner);
            tag.putString("dimension", job.dimension.identifier().toString());
            tag.putLong("total", job.total);
            if (job.laborRate > 0) tag.putLong("laborRate", job.laborRate);
            tag.putInt("cursor", job.cursor);
            tag.putBoolean("fast", job.fast);
            tag.putBoolean("abort", job.abort);
            if (job.manualPause) tag.putBoolean("manualPause", true);
            tag.putBoolean("checkpoint", job.checkpoint);
            if(!packed) {
            var steps = new ListTag();
            // The immutable state tags are written repeatedly to preserve the existing disk format,
            // but only need to be constructed once per unique state for a large commitment.
            var encodedStates = new java.util.IdentityHashMap<BlockState, CompoundTag>();
            for (Step step : job.steps) {
                var item = new CompoundTag();
                item.putLong("pos", step.pos().asLong());
                item.put("before", encodedStates.computeIfAbsent(step.before(), NbtUtils::writeBlockState));
                item.put("after", encodedStates.computeIfAbsent(step.after(), NbtUtils::writeBlockState));
                item.putLong("cost", step.cost());
                item.putLong("breakFee", step.breakFee());
                steps.add(item);
            }
            tag.put("steps", steps);
            }
            Path tmp = Files.createTempFile(file.getParent(), "crypto_economy-realty-", ".tmp");
            try {
                NbtIo.writeCompressed(tag, tmp);
                ensureCheckpointSize(tmp); // A file that cannot be read back is never published or billed.
                try (var channel = java.nio.channels.FileChannel.open(tmp, java.nio.file.StandardOpenOption.WRITE)) {
                    channel.force(true);
                }
                Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally { Files.deleteIfExists(tmp); }
        }

        private void clear() throws IOException {
            Files.deleteIfExists(file); // remove manifest before its immutable sidecar
            job = null; publishedPlan=null;
            try {Files.deleteIfExists(planFile());} catch(IOException stale) {LOG.warn("Cannot remove inactive realty plan",stale);}
        }
    }
}
