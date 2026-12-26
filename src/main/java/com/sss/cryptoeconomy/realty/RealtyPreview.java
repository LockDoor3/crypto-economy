package com.sss.cryptoeconomy.realty;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.sss.cryptoeconomy.CryptoEconomy;
import com.sss.cryptoeconomy.realty.LitematicReader.Blueprint;
import com.sss.cryptoeconomy.realty.LitematicReader.Cell;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client-only hologram. Never writes to ClientLevel or spawns fake block entities. */
@Mod.EventBusSubscriber(modid = CryptoEconomy.ID, value = Dist.CLIENT)
public final class RealtyPreview {
    private static final int MAX_CELLS_PER_FRAME = 8_192;
    private static final int MAX_COVERAGE_BOXES = 4_096;
    private static final int MAX_PREVIEW_DETAIL_CELLS = 32_000;
    private static final int MAX_CONFLICT_MARKERS = 192;
    private static final int MAX_MATCH_MARKERS = 96;
    private static final RandomSource RANDOM = RandomSource.create(0);
    private static final MultiBufferSource.BufferSource BUFFERS = MultiBufferSource.immediate(new BufferBuilder(32768));
    private static final BlockState EMPTY = Blocks.AIR.defaultBlockState();
    private static Snapshot current;
    private static volatile java.lang.ref.WeakReference<Blueprint> extentSource = new java.lang.ref.WeakReference<>(null);
    private static Coverage coverage;

    private RealtyPreview() {}

    static void show(Blueprint blueprint, BlockPos origin, int turns, boolean mirror, List<Cell> transformed) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || blueprint == null || blueprint.cells().isEmpty()) {
            clear();
            return;
        }
        int normalized = Math.floorMod(turns, 4);
        Snapshot old = current;
        if (old != null && old.level == level && old.blueprint == blueprint && old.origin.equals(origin)
                && old.turns == normalized && old.mirror == mirror) return;
        int size = transformed.size();
        if (size == 0) { clear(); return; }
        AABB exactBounds = null;
        List<Cell> detail = transformed;
        if (size > MAX_PREVIEW_DETAIL_CELLS) {
            if (extentSource.get() == blueprint && coverage != null)
                exactBounds = RealtyPose.bounds(coverage.extent(), origin, normalized, mirror);
            var sampled = new ArrayList<Cell>(MAX_PREVIEW_DETAIL_CELLS);
            for (int i = 0; i < MAX_PREVIEW_DETAIL_CELLS; i++)
                sampled.add(transformed.get((int) ((long) i * size / MAX_PREVIEW_DETAIL_CELLS)));
            detail = sampled;
        }
        current = new Snapshot(level, blueprint, origin.immutable(), normalized, mirror, detail, exactBounds);
        if (size > MAX_PREVIEW_DETAIL_CELLS) {
            if(extentSource.get()==blueprint&&coverage!=null)current.installCoverage(coverage);
            else requestExtent(blueprint);
        } else if (coverage==null && extentSource.get()!=blueprint) {
            cancelPendingExtent();
        }
    }

    private static void requestExtent(Blueprint blueprint) {
        if (extentSource.get() == blueprint) return;
        var request = new java.lang.ref.WeakReference<>(blueprint);
        extentSource = request;
        coverage = null;
        var game = Minecraft.getInstance();
        java.util.concurrent.CompletableFuture.supplyAsync(() -> coverageOf(blueprint, request), net.minecraft.Util.backgroundExecutor())
                .whenComplete((result,error) -> game.execute(() -> {
                    if (extentSource != request) return;
                    if (error != null) { extentSource.clear(); return; }
                    coverage = result;
                    var active = current;
                    if (active != null && active.blueprint == blueprint && active.level == game.level)
                        active.installCoverage(result);
                }));
    }

    private record Coverage(int[] extent,List<int[]> boxes) {}

    private static Coverage coverageOf(Blueprint blueprint, java.lang.ref.WeakReference<Blueprint> request) {
        final var bins=new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<int[]>();
        int[] step={4};
        int[] extent={Integer.MAX_VALUE,Integer.MAX_VALUE,Integer.MAX_VALUE,Integer.MIN_VALUE,Integer.MIN_VALUE,Integer.MIN_VALUE};
        int[] visited={0};
        blueprint.visitSolids((x,y,z,state)->{
            // A superseded large blueprint must not keep doing millions of background visits.
            if ((visited[0]++ & 1023)==0 && extentSource!=request)
                throw new java.util.concurrent.CancellationException();
            long key=coverageKey(x,y,z,step[0]);
            var box=bins.get(key);
            if(box==null)bins.put(key,new int[]{x,y,z,x,y,z});
            else include(box,x,y,z,x,y,z);
            include(extent,x,y,z,x,y,z);
            // Coarsen instead of dropping parts of the structure when the occupied index fills.
            if(bins.size()>MAX_COVERAGE_BOXES){
                step[0]*=2;
                var previous=new ArrayList<>(bins.values());
                bins.clear();
                for(var b:previous){
                    long parent=coverageKey(b[0],b[1],b[2],step[0]);
                    var dst=bins.get(parent);
                    if(dst==null)bins.put(parent,b);else include(dst,b[0],b[1],b[2],b[3],b[4],b[5]);
                }
            }
        });
        return new Coverage(extent,List.copyOf(bins.values()));
    }

    private static long coverageKey(int x,int y,int z,int step){
        return BlockPos.asLong(Math.floorDiv(x,step),Math.floorDiv(y,step),Math.floorDiv(z,step));
    }

    private static void include(int[] box,int x,int y,int z,int xx,int yy,int zz){
        box[0]=Math.min(box[0],x);box[1]=Math.min(box[1],y);box[2]=Math.min(box[2],z);
        box[3]=Math.max(box[3],xx);box[4]=Math.max(box[4],yy);box[5]=Math.max(box[5],zz);
    }

    private static boolean overlapsPreview(AABB box,Vec3 player){
        double x=Math.max(box.minX,Math.min(box.maxX,player.x));
        double z=Math.max(box.minZ,Math.min(box.maxZ,player.z));
        return RealtyPose.insideHorizontalPreview(x,z,player.x,player.z);
    }

    public static void clear() { current = null; }

    /** Closing the placement screen cancels unfinished work; a temporary move can reuse it. */
    static void close() {
        clear();
        cancelPendingExtent();
    }

    private static void cancelPendingExtent() {
        if (coverage==null && extentSource.get()!=null)
            extentSource=new java.lang.ref.WeakReference<>(null);
    }

    /** Compatibility helper; authoritative code should reference the side-neutral RealtyPose instead. */
    public static List<Cell> transform(Blueprint blueprint, BlockPos origin, int turns, boolean mirror) {
        return RealtyPose.transform(blueprint, origin, turns, mirror);
    }

    @SubscribeEvent
    public static void draw(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Snapshot plan = current;
        if (plan == null) return;
        Minecraft game = Minecraft.getInstance();
        if (game.level != plan.level) {
            clear();
            return;
        }
        if (plan.bounds == null || !event.getFrustum().isVisible(plan.bounds)) return;

        if(game.player==null)return;
        Vec3 player=game.player.position();
        if(!overlapsPreview(plan.bounds,player))return;
        Vec3 camera = event.getCamera().getPosition();
        PoseStack poses = event.getPoseStack();
        var dispatcher = game.getBlockRenderer();
        poses.pushPose();
        try {
            poses.translate(-camera.x, -camera.y, -camera.z);
            var vertices = new GhostVertices(BUFFERS.getBuffer(Layer.GHOST));
            int remaining = MAX_CELLS_PER_FRAME;
            int conflicts = 0, matches = 0;
            var coarse=plan.coarse;
            coarse.clear();
            for (Section section : plan.nearFirst(camera)) {
                if (!overlapsPreview(section.bounds,player)||!event.getFrustum().isVisible(section.bounds)) continue;
                boolean sectionInsideRadius=RealtyPose.sectionInsideHorizontalPreview(section.bounds,player.x,player.z);
                boolean sectionInsideHeight=section.bounds.minY>=plan.level.getMinBuildHeight()
                        && section.bounds.maxY<=plan.level.getMaxBuildHeight();
                // Unloaded terrain may still show the schematic, but has no match/conflict marker.
                var chunk = plan.level.getChunkSource().getChunkNow(section.x >> 4, section.z >> 4);
                for (Cell cell : section.cells) {
                    BlockPos pos = cell.pos();
                    if ((!sectionInsideHeight&&plan.level.isOutsideBuildHeight(pos))||(!sectionInsideRadius&&!RealtyPose.insideHorizontalPreview(pos.getX()+.5,pos.getZ()+.5,player.x,player.z)))continue;
                    BlockState desired = cell.state();
                    BlockState existing = chunk==null?null:chunk.getBlockState(pos);
                    if (existing!=null&&(RealtyBuild.placementMatches(desired,existing)
                            ||RealtyBuild.waterSatisfiedByPlant(desired,existing,false)&&chunk.getBlockEntity(pos)==null)) {
                        if (matches < plan.matchMarkers.length) plan.matchMarkers[matches++] = pos;
                        continue; // The real block already shows the intended model and materials.
                    }
                    if (remaining<=0){coarse.add(section.bounds);break;}
                    if(existing!=null&&!existing.isAir()&&conflicts<plan.conflictMarkers.length
                            &&marksConflict(existing,desired,(RealtyBuild.looseFluid(existing)||RealtyBuild.aquaticPlant(existing))&&chunk.getBlockEntity(pos)!=null))
                        plan.conflictMarkers[conflicts++]=pos;
                    --remaining;
                    BlockState state = desired;
                    if (state.getRenderShape() == RenderShape.MODEL) {
                        poses.pushPose();
                        try {
                            poses.translate(pos.getX(), pos.getY(), pos.getZ());
                            var model = dispatcher.getBlockModel(state);
                            RANDOM.setSeed(state.getSeed(pos));
                            for (RenderType type : model.getRenderTypes(state, RANDOM, ModelData.EMPTY)) {
                                dispatcher.renderBatched(state, pos, plan, poses, vertices, true, RANDOM,
                                        ModelData.EMPTY, type);
                            }
                        } finally {
                            poses.popPose();
                        }
                    }
                    FluidState fluid = state.getFluidState();
                    if (!fluid.isEmpty()) {
                        poses.pushPose();
                        try {
                            // Native fluid tesselation emits positions local to a 16-block section.
                            poses.translate(section.x, section.y, section.z);
                            vertices.fluidPose = poses.last().pose();
                            dispatcher.renderLiquid(pos, plan, vertices, state, fluid);
                        } finally {
                            vertices.fluidPose = null;
                            poses.popPose();
                        }
                    }
                }
            }
            BUFFERS.endBatch(Layer.GHOST);
            VertexConsumer lines = BUFFERS.getBuffer(RenderType.lines());
            for (int i = 0; i < matches; i++) {
                LevelRenderer.renderLineBox(poses, lines, new AABB(plan.matchMarkers[i]).inflate(.006),
                        .56f, .81f, .67f, .48f);
            }
            for (int i = 0; i < conflicts; i++) {
                LevelRenderer.renderLineBox(poses, lines, new AABB(plan.conflictMarkers[i]).inflate(.016),
                        1f, .39f, .32f, .86f);
            }
            for(var box:coarse)drawCoverageBox(poses,lines,box,player);
            for(var box:plan.coverage)if(overlapsPreview(box,player)&&event.getFrustum().isVisible(box))
                drawCoverageBox(poses,lines,box,player);
            LevelRenderer.renderLineBox(poses, lines, plan.bounds, .53f, .82f, 1f, .74f);
            LevelRenderer.renderLineBox(poses, lines, new AABB(plan.origin).inflate(.0125), 1f, .70f, .30f, .90f);
            BUFFERS.endBatch(RenderType.lines());
        } finally {
            poses.popPose();
        }
    }

    /** Already matching cells are handled first. Keep red markers in sync with the quote's
     * definition of occupied space, including water that is displaced or retained for free. */
    static boolean marksConflict(BlockState existing,BlockState desired,boolean hasBlockEntity){
        return !(RealtyFirePlacement.sameType(desired,existing)&&!hasBlockEntity)
                && !RealtyBuild.waterSatisfiedByPlant(desired,existing,hasBlockEntity)
                && !RealtyBuild.quotedPlacementBefore(existing,desired,hasBlockEntity).isAir();
    }

    private static void drawCoverageBox(PoseStack poses,VertexConsumer lines,AABB box,Vec3 player){
        if(!RealtyPose.insideHorizontalPreview((box.minX+box.maxX)*.5,(box.minZ+box.maxZ)*.5,player.x,player.z))return;
        LevelRenderer.renderLineBox(poses,lines,box,.44f,.74f,.97f,.26f);
    }

    private record Section(int x, int y, int z, AABB bounds, List<Cell> cells) {
        double distanceSquared(Vec3 camera) {
            double dx = Math.max(bounds.minX - camera.x, Math.max(0, camera.x - bounds.maxX));
            double dy = Math.max(bounds.minY - camera.y, Math.max(0, camera.y - bounds.maxY));
            double dz = Math.max(bounds.minZ - camera.z, Math.max(0, camera.z - bounds.maxZ));
            return dx * dx + dy * dy + dz * dz;
        }
    }

    private static final class Snapshot implements BlockAndTintGetter {
        final ClientLevel level;
        final Blueprint blueprint;
        final BlockPos origin;
        final int turns;
        final boolean mirror;
        AABB bounds; // Client-thread only; replaced when exact bounds finish in the background.
        List<AABB> coverage=List.of();
        void installCoverage(Coverage result){
            bounds=RealtyPose.bounds(result.extent(),origin,turns,mirror);
            coverage=result.boxes().stream().map(box->RealtyPose.bounds(box,origin,turns,mirror)).toList();
        }
        final Map<BlockPos, BlockState> states = new HashMap<>();
        final List<Section> sections = new ArrayList<>();
        final List<AABB> coarse = new ArrayList<>();
        final BlockPos[] matchMarkers = new BlockPos[MAX_MATCH_MARKERS];
        final BlockPos[] conflictMarkers = new BlockPos[MAX_CONFLICT_MARKERS];
        private BlockPos cameraSection;

        Snapshot(ClientLevel level, Blueprint blueprint, BlockPos origin, int turns, boolean mirror, List<Cell> transformed, AABB exactBounds) {
            this.level = level;
            this.blueprint = blueprint;
            this.origin = origin;
            this.turns = turns;
            this.mirror = mirror;
            Map<BlockPos, List<Cell>> groups = new LinkedHashMap<>();
            for (Cell cell : transformed) {
                states.put(cell.pos(), cell.state());
                groups.computeIfAbsent(sectionOrigin(cell.pos()), unused -> new ArrayList<>()).add(cell);
            }
            AABB all = null;
            for (var entry : groups.entrySet()) {
                BlockPos key = entry.getKey();
                int x = key.getX(), y = key.getY(), z = key.getZ();
                AABB box = null;
                for (Cell cell : entry.getValue()) {
                    AABB one = new AABB(cell.pos());
                    box = box == null ? one : box.minmax(one);
                }
                if (box != null) {
                    sections.add(new Section(x, y, z, box, entry.getValue()));
                    all = all == null ? box : all.minmax(box);
                }
            }
            bounds = exactBounds == null ? all : exactBounds;
        }

        List<Section> nearFirst(Vec3 camera) {
            BlockPos section = sectionOrigin(BlockPos.containing(camera));
            if (!section.equals(cameraSection)) {
                cameraSection = section;
                sections.sort(Comparator.comparingDouble(s -> s.distanceSquared(camera)));
            }
            return sections;
        }

        @Override public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        @Override public BlockState getBlockState(BlockPos pos) { return states.getOrDefault(pos, EMPTY); }
        @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        @Override public float getShade(Direction dir, boolean shaded) { return level.getShade(dir, shaded); }
        @Override public LevelLightEngine getLightEngine() { return level.getLightEngine(); }
        @Override public int getBlockTint(BlockPos pos, ColorResolver resolver) {
            return level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)==null?0xffffff:level.getBlockTint(pos,resolver);
        }
        @Override public int getBrightness(LightLayer layer, BlockPos pos) { return layer == LightLayer.SKY ? 15 : 8; }
        @Override public int getRawBrightness(BlockPos pos, int darkness) { return Math.max(8, 15 - darkness); }
        @Override public int getHeight() { return level.getHeight(); }
        @Override public int getMinBuildHeight() { return level.getMinBuildHeight(); }
    }

    private static BlockPos sectionOrigin(BlockPos pos) {
        return new BlockPos(pos.getX() & ~15, pos.getY() & ~15, pos.getZ() & ~15);
    }

    private static final class GhostVertices implements VertexConsumer {
        private final VertexConsumer actual;
        private org.joml.Matrix4f fluidPose;
        GhostVertices(VertexConsumer actual) { this.actual = actual; }

        @Override public VertexConsumer vertex(double x, double y, double z) {
            if (fluidPose == null) actual.vertex(x, y, z);
            else actual.vertex(fluidPose, (float) x, (float) y, (float) z);
            return this;
        }
        @Override public VertexConsumer color(int r, int g, int b, int a) {
            actual.color(r, g, b, a * 157 / 255);
            return this;
        }
        @Override public VertexConsumer uv(float u, float v) { actual.uv(u, v); return this; }
        // BLOCK does not include UV1 (overlay).
        @Override public VertexConsumer overlayCoords(int u, int v) { return this; }
        @Override public VertexConsumer uv2(int u, int v) { actual.uv2(u, v); return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { actual.normal(x, y, z); return this; }
        @Override public void endVertex() { actual.endVertex(); }
        @Override public void defaultColor(int r, int g, int b, int a) { actual.defaultColor(r, g, b, a * 157 / 255); }
        @Override public void unsetDefaultColor() { actual.unsetDefaultColor(); }
    }

    private static final class Layer extends RenderType {
        private static final RenderType GHOST = create("crypto_economy_realty_ghost", DefaultVertexFormat.BLOCK,
                VertexFormat.Mode.QUADS, 32768, false, true, CompositeState.builder()
                        .setShaderState(RENDERTYPE_TRANSLUCENT_SHADER).setTextureState(BLOCK_SHEET_MIPPED)
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setLightmapState(LIGHTMAP)
                        .setWriteMaskState(COLOR_WRITE).createCompositeState(false));

        private Layer() {
            super("unused", DefaultVertexFormat.BLOCK, VertexFormat.Mode.QUADS, 256, false, false, () -> {}, () -> {});
        }
    }
}
