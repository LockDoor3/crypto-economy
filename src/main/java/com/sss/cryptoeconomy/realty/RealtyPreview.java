package com.sss.cryptoeconomy.realty;

import com.mojang.blaze3d.vertex.QuadInstance;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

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
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.util.context.ContextKey;
import net.minecraft.util.ARGB;


import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/** Client-only hologram. Never writes to ClientLevel or spawns fake block entities. */
@EventBusSubscriber(modid = CryptoEconomy.ID, value = Dist.CLIENT)
public final class RealtyPreview {
    private static final int MAX_CELLS_PER_FRAME = 8_192;
    private static final int MAX_COVERAGE_BOXES = 4_096;
    private static final int MAX_PREVIEW_DETAIL_CELLS = 32_000;
    private static final int MAX_CONFLICT_MARKERS = 192;
    private static final int MAX_MATCH_MARKERS = 96;
    private static final RandomSource RANDOM = RandomSource.create(0);
    private static final ContextKey<GhostFrame> FRAME=new ContextKey<>(net.minecraft.resources.Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"realty_preview"));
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
        java.util.concurrent.CompletableFuture.supplyAsync(() -> coverageOf(blueprint, request), net.minecraft.util.Util.backgroundExecutor())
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

    /** All reads of the schematic and the client world occur in extraction, never the render callback. */
    @SubscribeEvent public static void extract(ExtractLevelRenderStateEvent event){
        Snapshot plan=current;if(plan==null)return;
        Minecraft game=Minecraft.getInstance();if(game.level!=plan.level){clear();return;}
        if(plan.bounds==null||!event.getFrustum().isVisible(plan.bounds)||game.player==null)return;
        Vec3 player=game.player.position(),camera=event.getCamera().position();if(!overlapsPreview(plan.bounds,player))return;
        var models=game.getModelManager();var dispatcher=new ModelBlockRenderer(game.options.ambientOcclusion().get(),true,game.getBlockColors());
        var fluids=new FluidRenderer(models.getFluidStateModelSet());var frame=new GhostFrame(camera);
        int remaining=MAX_CELLS_PER_FRAME,conflicts=0,matches=0;
        var coarse=plan.coarse;coarse.clear();
        for(Section section:plan.nearFirst(camera)){
            if(!overlapsPreview(section.bounds,player)||!event.getFrustum().isVisible(section.bounds))continue;
            boolean sectionInsideRadius=RealtyPose.sectionInsideHorizontalPreview(section.bounds,player.x,player.z);
            boolean sectionInsideHeight=section.bounds.minY>=plan.level.getMinY()&&section.bounds.maxY<=plan.level.getMaxY()+1;
            var chunk=plan.level.getChunkSource().getChunkNow(section.x>>4,section.z>>4);
            for(Cell cell:section.cells){
                BlockPos pos=cell.pos();if((!sectionInsideHeight&&plan.level.isOutsideBuildHeight(pos))||(!sectionInsideRadius&&!RealtyPose.insideHorizontalPreview(pos.getX()+.5,pos.getZ()+.5,player.x,player.z)))continue;
                BlockState desired=cell.state(),existing=chunk==null?null:chunk.getBlockState(pos);
                if(existing!=null&&(RealtyBuild.placementMatches(desired,existing)||RealtyBuild.waterSatisfiedByPlant(desired,existing,false))){if(matches<plan.matchMarkers.length)plan.matchMarkers[matches++]=pos;continue;}
                if(remaining<=0){coarse.add(section.bounds);break;}
                if(existing!=null&&!existing.isAir()&&conflicts<plan.conflictMarkers.length
                        &&marksConflict(existing,desired,RealtyBuild.looseFluid(existing)&&chunk.getBlockEntity(pos)!=null))
                    plan.conflictMarkers[conflicts++]=pos;
                --remaining;
                // Subtract camera at extraction before the float cast, retaining precision far from the origin.
                if(desired.getRenderShape()==net.minecraft.world.level.block.RenderShape.MODEL)dispatcher.tesselateBlock(frame::quad,(float)(pos.getX()-camera.x),(float)(pos.getY()-camera.y),(float)(pos.getZ()-camera.z),plan,pos,desired,models.getBlockStateModelSet().get(desired),desired.getSeed(pos));
                FluidState fluid=desired.getFluidState();
                if(!fluid.isEmpty()){
                    frame.fluid.originX=(float)(section.x-camera.x);frame.fluid.originY=(float)(section.y-camera.y);frame.fluid.originZ=(float)(section.z-camera.z);
                    fluids.tesselate(plan,pos,layer->frame.fluid,desired,fluid);
                }
            }
        }
        for(int i=0;i<matches;i++)frame.box(new AABB(plan.matchMarkers[i]).inflate(.006),.56f,.81f,.67f,.48f);
        for(int i=0;i<conflicts;i++)frame.box(new AABB(plan.conflictMarkers[i]).inflate(.016),1f,.39f,.32f,.86f);
        for(var box:coarse)coverageBox(frame,box,player);
        for(var box:plan.coverage)if(overlapsPreview(box,player)&&event.getFrustum().isVisible(box))coverageBox(frame,box,player);
        frame.box(plan.bounds,.53f,.82f,1f,.74f);frame.box(new AABB(plan.origin).inflate(.0125),1f,.70f,.30f,.90f);
        event.getRenderState().setRenderData(FRAME,frame);
    }
    /** Already-matching cells are handled first. Keep red markers in sync with the quote's
     * definition of occupied space: transient water/lava flow, and retained water sources. */
    static boolean marksConflict(BlockState existing,BlockState desired,boolean hasBlockEntity){
        return !RealtyBuild.quotedPlacementBefore(existing,desired,hasBlockEntity).isAir();
    }
    private static void coverageBox(GhostFrame frame,AABB box,Vec3 player){
        if(RealtyPose.insideHorizontalPreview((box.minX+box.maxX)*.5,(box.minZ+box.maxZ)*.5,player.x,player.z))frame.box(box,.44f,.74f,.97f,.26f);
    }
    @SubscribeEvent public static void draw(SubmitCustomGeometryEvent event){
        var frame=event.getLevelRenderState().getRenderData(FRAME);if(frame==null)return;
        var pose=event.getPoseStack();var nodes=event.getSubmitNodeCollector();
        nodes.submitCustomGeometry(pose,RenderTypes.entityTranslucent(TextureAtlas.LOCATION_BLOCKS),(matrix,target)->frame.drawBlocks(matrix,target));
        nodes.submitCustomGeometry(pose,RenderTypes.linesTranslucentNoDepthWrite(),(matrix,target)->frame.drawLines(matrix,target));
    }
    private record GhostQuad(float x,float y,float z,BakedQuad face,int c0,int c1,int c2,int c3,int l0,int l1,int l2,int l3){
        void draw(PoseStack.Pose matrix,VertexConsumer target){
            var normal=face.direction().getUnitVec3f();
            for(int i=0;i<4;i++){
                var p=face.position(i);int color=switch(i){case 0->c0;case 1->c1;case 2->c2;default->c3;};
                int light=switch(i){case 0->l0;case 1->l1;case 2->l2;default->l3;};
                color=ARGB.multiply(color,face.bakedColors().color(i));color=(color&0xffffff)|((color>>>24)*157/255<<24);
                long uv=face.packedUV(i);target.addVertex(matrix,x+p.x(),y+p.y(),z+p.z()).setColor(color).setUv(UVPair.unpackU(uv),UVPair.unpackV(uv))
                    .setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(light).setNormal(matrix,normal);
            }
        }
    }
    private record GhostBox(AABB box,int color){}
    private static final class GhostFrame {
        final Vec3 camera;final List<GhostQuad> quads=new ArrayList<>();final FluidVertices fluid=new FluidVertices();final List<GhostBox> boxes=new ArrayList<>();
        GhostFrame(Vec3 camera){this.camera=camera;}
        void quad(float x,float y,float z,BakedQuad q,QuadInstance v){int e=q.materialInfo().lightEmission();quads.add(new GhostQuad(x,y,z,q,v.getColor(0),v.getColor(1),v.getColor(2),v.getColor(3),v.getLightCoordsWithEmission(0,e),v.getLightCoordsWithEmission(1,e),v.getLightCoordsWithEmission(2,e),v.getLightCoordsWithEmission(3,e)));}
        void box(AABB b,float r,float g,float z,float a){boxes.add(new GhostBox(b.move(-camera.x,-camera.y,-camera.z),ARGB.colorFromFloat(a,r,g,z)));}
        void drawBlocks(PoseStack.Pose matrix,VertexConsumer target){for(var q:quads)q.draw(matrix,target);fluid.draw(matrix,target);}
        void drawLines(PoseStack.Pose matrix,VertexConsumer out){for(var box:boxes){var b=box.box();for(int axis=0;axis<3;axis++){int bit=1<<axis;for(int k=0;k<8;k++){if((k&bit)!=0)continue;line(matrix,out,b,k,axis,box.color());line(matrix,out,b,k|bit,axis,box.color());}}}}
        private static void line(PoseStack.Pose matrix,VertexConsumer out,AABB b,int corner,int axis,int color){out.addVertex(matrix,(float)((corner&1)==0?b.minX:b.maxX),(float)((corner&2)==0?b.minY:b.maxY),(float)((corner&4)==0?b.minZ:b.maxZ)).setColor(color).setNormal(matrix,axis==0?1:0,axis==1?1:0,axis==2?1:0).setLineWidth(2f);}
    }
    private static final class FluidVertices implements VertexConsumer {
        private record V(float x,float y,float z,int color,float u,float v,int light,float nx,float ny,float nz){}
        final List<V> vertices=new ArrayList<>();float originX,originY,originZ,x,y,z,u,v,nx,ny,nz;int color,light;
        @Override public VertexConsumer addVertex(float x,float y,float z){this.x=originX+x;this.y=originY+y;this.z=originZ+z;return this;}
        @Override public VertexConsumer setColor(int r,int g,int b,int a){return setColor(a<<24|r<<16|g<<8|b);}
        @Override public VertexConsumer setColor(int color){this.color=(color&0xffffff)|((color>>>24)*157/255<<24);return this;}
        @Override public VertexConsumer setUv(float u,float v){this.u=u;this.v=v;return this;}
        @Override public VertexConsumer setUv1(int u,int v){return this;}
        @Override public VertexConsumer setUv2(int u,int v){this.light=u|v<<16;return this;}
        @Override public VertexConsumer setUv3(float u,float v){return this;}
        @Override public VertexConsumer setLineWidth(float width){return this;}
        @Override public VertexConsumer setNormal(float x,float y,float z){vertices.add(new V(this.x,this.y,this.z,color,u,v,light,x,y,z));return this;}
        void draw(PoseStack.Pose m,VertexConsumer out){for(var v:vertices)out.addVertex(m,v.x,v.y,v.z).setColor(v.color).setUv(v.u,v.v).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(v.light).setNormal(m,v.nx,v.ny,v.nz);}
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
        @Override public BlockState getBlockState(BlockPos pos) { return states.getOrDefault(pos, RealtyPreview.EMPTY); }
        @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        @Override public net.minecraft.world.level.CardinalLighting cardinalLighting(){return level.cardinalLighting();}
        @Override public LevelLightEngine getLightEngine() { return level.getLightEngine(); }
        @Override public int getBlockTint(BlockPos pos, ColorResolver resolver) {
            return level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)==null?0xffffff:level.getBlockTint(pos,resolver);
        }
        @Override public int getBrightness(LightLayer layer, BlockPos pos) { return layer == LightLayer.SKY ? 15 : 8; }
        @Override public int getRawBrightness(BlockPos pos, int darkness) { return Math.max(8, 15 - darkness); }
        @Override public int getHeight() { return level.getHeight(); }
        @Override public int getMinY() { return level.getMinY(); }
    }

    private static BlockPos sectionOrigin(BlockPos pos) {
        return new BlockPos(pos.getX() & ~15, pos.getY() & ~15, pos.getZ() & ~15);
    }

}
