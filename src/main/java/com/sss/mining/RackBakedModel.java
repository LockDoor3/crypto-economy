package com.sss.mining;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;

final class RackBakedModel extends BakedModelWrapper<BakedModel> {
    private static volatile TextureAtlasSprite[] fanTextures = new TextureAtlasSprite[0];
    private final Map<Direction, List<List<BakedQuad>>> cardQuads;

    private RackBakedModel(BakedModel parent, Map<Direction, List<List<BakedQuad>>> cardQuads) {
        super(parent);
        this.cardQuads = cardQuads;
    }

    static void bake(Map<ResourceLocation, BakedModel> models) {
        List<List<BakedQuad>> sources = new ArrayList<>();
        TextureAtlasSprite[] sprites = new TextureAtlasSprite[Rules.GPUS.length];
        RandomSource random = RandomSource.create(0);
        for (int i = 0; i < Rules.GPUS.length; i++) {
            var key = new ModelResourceLocation(Mining.id(Rules.GPUS[i]), "inventory");
            BakedModel model = Objects.requireNonNull(models.get(key), "Missing model " + key);
            sprites[i] = model.getParticleIcon();
                // Share the item casing with the rig; its front fans animate separately.
            List<BakedQuad> quads = new ArrayList<>(model.getQuads(null, null, random));
            for (Direction side : Direction.values()) {
                quads.addAll(model.getQuads(null, side, random));
            }
            sources.add(exposed(quads));
        }
        var orientations = new java.util.EnumMap<Direction, List<List<BakedQuad>>>(Direction.class);
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            var slots = new ArrayList<List<BakedQuad>>();
            for (int slot = 0; slot < 6; slot++) {
                for (List<BakedQuad> source : sources) {
                    var quads = new ArrayList<BakedQuad>(source.size());
                    for (BakedQuad quad : source) quads.add(place(quad, facing, slot));
                    slots.add(List.copyOf(quads));
                }
            }
            orientations.put(facing, List.copyOf(slots));
        }
        var immutable = Map.copyOf(orientations);
        models.replaceAll((key, model) ->
            key instanceof ModelResourceLocation location
                && Mining.ID.equals(location.getNamespace())
                && "basic_mining_rig".equals(location.getPath())
                && !"inventory".equals(location.getVariant())
            ? new RackBakedModel(model, immutable) : model);
        ServerCassetteModel.bake(models,random);
        fanTextures = sprites;
    }

    static TextureAtlasSprite fanTexture(int card) {
        TextureAtlasSprite[] sprites = fanTextures;
        return card > 0 && card <= sprites.length ? sprites[card - 1] : null;
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random,
                                    ModelData data, RenderType layer) {
        var frame = super.getQuads(state, side, random, data, layer);
        if (state == null || side != null || (layer != null && layer != RenderType.solid())) return frame;
        Integer packed = data.get(RackModelData.CARDS);
        if (packed == null || packed == 0) return frame;
        var slots = cardQuads.get(state.getValue(Rack.FACE));
        var assembled = new ArrayList<>(frame);
        for (int slot = 0; slot < 6; slot++) {
            int card = RackModelData.card(packed, slot);
            if (card > 0 && card <= Rules.GPUS.length) assembled.addAll(slots.get(slot * Rules.GPUS.length + card - 1));
        }
        return assembled;
    }


    static List<BakedQuad> exposed(List<BakedQuad> quads) {
        var result = new ArrayList<BakedQuad>(quads.size());
        for (BakedQuad face : quads) {
            boolean covered = false;
            for (BakedQuad other : quads) {
                if (face.getDirection().getOpposite() == other.getDirection() && sameArea(face, other)) {
                    covered = true;
                    break;
                }
            }
            if (!covered) result.add(face);
        }
        return List.copyOf(result);
    }

    private static boolean sameArea(BakedQuad face, BakedQuad other) {
        int[] first = face.getVertices(), second = other.getVertices();
        int stride = first.length / 4;
        for (int i = 0; i < first.length; i += stride) {
            boolean matched = false;
            for (int j = 0; j < second.length; j += stride) {
                if (first[i] == second[j] && first[i + 1] == second[j + 1] && first[i + 2] == second[j + 2]) {
                    matched = true;
                    break;
                }
            }
            if (!matched) return false;
        }
        return true;
    }

    static BakedQuad place(BakedQuad quad, Direction facing, int slot) {
        int rackTurn = (-(int) (facing.toYRot() / 90)) & 3;
        int cardTurn = (rackTurn + 1) & 3;
        int[] vertices = quad.getVertices().clone();
        int stride = vertices.length / 4;
        float offsetX = (slot % 3 - 1) * 5 / 16f;
        float offsetY = (slot < 3 ? 11 : 4) / 16f;
        for (int vertex = 0; vertex < vertices.length; vertex += stride) {
            float x = Float.intBitsToFloat(vertices[vertex]) - .5f;
            float y = Float.intBitsToFloat(vertices[vertex + 1]) - .5f;
            float z = Float.intBitsToFloat(vertices[vertex + 2]) - .5f;

            // Apply the original ninety-degree GPU turn, then position it inside the rack.
            float rackX = z + offsetX;
            float rackZ = -x + 1 / 16f;
            vertices[vertex] = Float.floatToRawIntBits(.5f + turnX(rackX, rackZ, rackTurn));
            vertices[vertex + 1] = Float.floatToRawIntBits(y + offsetY);
            vertices[vertex + 2] = Float.floatToRawIntBits(.5f + turnZ(rackX, rackZ, rackTurn));

            int normalIndex = vertex + stride - 1;
            int normal = vertices[normalIndex];
            int nx = (byte) normal;
            int nz = (byte) (normal >>> 16);
            vertices[normalIndex] = (normal & 0xFF00FF00)
                | ((int) turnX(nx, nz, cardTurn) & 255)
                | (((int) turnZ(nx, nz, cardTurn) & 255) << 16);
        }
        Direction normal = quad.getDirection();
        Direction direction = Direction.getNearest(
            turnX(normal.getStepX(), normal.getStepZ(), cardTurn),
            normal.getStepY(), turnZ(normal.getStepX(), normal.getStepZ(), cardTurn));
        return new BakedQuad(vertices, quad.getTintIndex(), direction, quad.getSprite(), quad.isShade(), quad.hasAmbientOcclusion());
    }

    private static float turnX(float x, float z, int turn) {
        return switch (turn) { case 1 -> z; case 2 -> -x; case 3 -> -z; default -> x; };
    }

    private static float turnZ(float x, float z, int turn) {
        return switch (turn) { case 1 -> -x; case 2 -> -z; case 3 -> x; default -> z; };
    }
}
