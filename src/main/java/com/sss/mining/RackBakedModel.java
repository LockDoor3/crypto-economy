package com.sss.mining;

import java.util.*;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.*;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.DelegateBlockStateModel;
import net.neoforged.neoforge.client.model.quad.BakedNormals;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;
import com.sss.cryptoeconomy.client.PortModels;
import org.joml.Vector3f;
import org.joml.Vector3fc;

final class RackBakedModel extends DelegateBlockStateModel {
    private static volatile TextureAtlasSprite[] fanTextures = new TextureAtlasSprite[0];
    private final Map<Direction, List<BlockStateModelPart>> cardQuads;

    private RackBakedModel(BlockStateModel parent, Map<Direction, List<BlockStateModelPart>> cardQuads) {
        super(parent);
        this.cardQuads = cardQuads;
    }

    private static final Map<String,StandaloneModelKey<PortModels.Skin>> SKINS=new LinkedHashMap<>();
    static void register(ModelEvent.RegisterStandalone event){
        // Identity keys are stable across resource reloads but are not created before client registration.
        if(SKINS.isEmpty()){
            for(String gpu:Rules.GPUS) SKINS.put(gpu,PortModels.key(Mining.id("item/"+gpu)));
            for(String id:List.of("asic_rock","basic_mining_rig","server_mining_rig","gpu_module_170hx","gpu_module_170hx_mounted","gpu_module_170hx_mounted_on"))
                SKINS.put(id,PortModels.key(Mining.id("item/"+id)));
            for(String id:List.of("server_cassette_off","server_cassette_on")) SKINS.put(id,PortModels.key(Mining.id("block/"+id)));
        }
        SKINS.forEach((name,key)->PortModels.register(event,key,Mining.id((name.startsWith("server_cassette_")?"block/":"item/")+name)));
    }
    static PortModels.Skin skin(ModelEvent.ModifyBakingResult event,String name){return PortModels.get(event,SKINS.get(name));}
    static BlockStateModelPart part(BlockStateModel parent,List<BakedQuad> list){return new SimpleModelWrapper(PortModels.quads(list),false,parent.particleMaterial());}
    static net.minecraft.resources.Identifier blockAlias(net.minecraft.resources.Identifier id){
        if(!id.getNamespace().equals(Mining.ID)||!id.getPath().startsWith("item/"))return id;
        return Mining.id("block/mining_gpu/"+id.getPath().substring(5));
    }
    static TextureAtlasSprite blockSprite(ModelEvent.ModifyBakingResult event,TextureAtlasSprite source){
        if(source.atlasLocation().equals(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS))return source;
        return Objects.requireNonNull(event.getBlockAtlasPreparations().getSprite(blockAlias(source.contents().name())),"Missing block atlas alias "+source.contents().name());
    }
    static BakedQuad blockCopy(ModelEvent.ModifyBakingResult event,BakedQuad face){
        var old=face.materialInfo().sprite();var sprite=blockSprite(event,old);if(old==sprite)return face;
        long[] uv=new long[4];for(int i=0;i<4;i++){
            long p=face.packedUV(i);float u=net.minecraft.client.model.geom.builders.UVPair.unpackU(p),v=net.minecraft.client.model.geom.builders.UVPair.unpackV(p);
            uv[i]=net.minecraft.client.model.geom.builders.UVPair.pack(sprite.getU((u-old.getU0())/(old.getU1()-old.getU0())),sprite.getV((v-old.getV0())/(old.getV1()-old.getV0())));
        }
        var mat=face.materialInfo();var next=BakedQuad.MaterialInfo.of(new net.minecraft.client.resources.model.sprite.Material.Baked(sprite,false),sprite.transparency(),mat.tintIndex(),mat.shadeDirectionOverride(),mat.lightEmission(),mat.ambientOcclusion());
        return new BakedQuad(face.position0(),face.position1(),face.position2(),face.position3(),uv[0],uv[1],uv[2],uv[3],face.direction(),next,face.bakedNormals(),face.bakedColors());
    }
    static void bake(ModelEvent.ModifyBakingResult event) {
        List<List<BakedQuad>> sources=new ArrayList<>();
        TextureAtlasSprite[] sprites=new TextureAtlasSprite[Rules.GPUS.length];
        for(int i=0;i<Rules.GPUS.length;i++){
            var skin=skin(event,Rules.GPUS[i]);sprites[i]=blockSprite(event,skin.properties().particleMaterial().sprite());
            sources.add(exposed(skin.quads().getAll()).stream().map(q->blockCopy(event,q)).toList());
        }
        var rotations=new EnumMap<Direction,List<List<BakedQuad>>>(Direction.class);
        for(Direction facing:Direction.Plane.HORIZONTAL){
            var slots=new ArrayList<List<BakedQuad>>();
            for(int slot=0;slot<6;slot++)for(var source:sources){
                var quads=new ArrayList<BakedQuad>(source.size());for(var q:source)quads.add(place(q,facing,slot));slots.add(List.copyOf(quads));
            }
            rotations.put(facing,List.copyOf(slots));
        }
        event.getBakingResult().blockStateModels().replaceAll((state,model)->{
            if(!state.is(Mining.RACK.get()))return model;
            var facing=state.getValue(Rack.FACE);
            var slots=new EnumMap<Direction,List<BlockStateModelPart>>(Direction.class);
            rotations.forEach((dir,quads)->slots.put(dir,quads.stream().map(list->part(model,list)).toList()));
            return new RackBakedModel(model,Map.copyOf(slots));
        });
        fanTextures=sprites;
        ServerCassetteModel.bake(event);
    }

    static TextureAtlasSprite fanTexture(int card) {
        TextureAtlasSprite[] sprites = fanTextures;
        return card > 0 && card <= sprites.length ? sprites[card - 1] : null;
    }

    @Override public void collectParts(BlockAndTintGetter level,BlockPos pos,BlockState state,RandomSource random,List<BlockStateModelPart> parts){
        super.collectParts(level,pos,state,random,parts);
        Integer packed=level.getModelData(pos).get(RackModelData.CARDS);
        if(packed==null||packed==0)return;
        var slots=cardQuads.get(state.getValue(Rack.FACE));
        for(int slot=0;slot<6;slot++){
            int card=RackModelData.card(packed,slot);
            if(card>0&&card<=Rules.GPUS.length)parts.add(slots.get(slot*Rules.GPUS.length+card-1));
        }
    }

    static List<BakedQuad> exposed(List<BakedQuad> quads) {
        var result = new ArrayList<BakedQuad>(quads.size());
        for (BakedQuad face : quads) {
            boolean covered = false;
            for (BakedQuad other : quads) {
                if (face.direction().getOpposite() == other.direction() && sameArea(face, other)) {
                    covered = true;
                    break;
                }
            }
            if (!covered) result.add(face);
        }
        return List.copyOf(result);
    }

    private static boolean sameArea(BakedQuad face,BakedQuad other){
        for(int i=0;i<4;i++){boolean found=false;for(int j=0;j<4;j++)if(face.position(i).equals(other.position(j))){found=true;break;}if(!found)return false;}return true;
    }
    static BakedQuad place(BakedQuad quad,Direction facing,int slot){
        int rackTurn=(-(int)(facing.toYRot()/90))&3,cardTurn=(rackTurn+1)&3;
        float offsetX=(slot%3-1)*5/16f,offsetY=(slot<3?11:4)/16f;
        Vector3fc[] points=new Vector3fc[4];int[] normals=new int[4];
        for(int i=0;i<4;i++){
            var p=quad.position(i);float x=p.x()-.5f,y=p.y()-.5f,z=p.z()-.5f;
            float rx=z+offsetX,rz=-x+1/16f;
            points[i]=new Vector3f(.5f+turnX(rx,rz,rackTurn),y+offsetY,.5f+turnZ(rx,rz,rackTurn));
            int n=quad.bakedNormals().normal(i);normals[i]=n==0?0:BakedNormals.pack(turnX(BakedNormals.unpackX(n),BakedNormals.unpackZ(n),cardTurn),BakedNormals.unpackY(n),turnZ(BakedNormals.unpackX(n),BakedNormals.unpackZ(n),cardTurn));
        }
        Direction direction=rotate(quad.direction(),cardTurn);var m=quad.materialInfo();
        var material=PortModels.tint(m,m.tintIndex(),m.lightEmission(),m.shadeDirectionOverride()==null?null:rotate(m.shadeDirectionOverride(),cardTurn),m.ambientOcclusion());
        return PortModels.transform(quad,points,direction,material,BakedNormals.of(normals[0],normals[1],normals[2],normals[3]));
    }
    private static Direction rotate(Direction d,int turn){return Direction.getApproximateNearest(turnX(d.getStepX(),d.getStepZ(),turn),d.getStepY(),turnZ(d.getStepX(),d.getStepZ(),turn));}
    private static float turnX(float x, float z, int turn) {
        return switch (turn) { case 1 -> z; case 2 -> -x; case 3 -> -z; default -> x; };
    }

    private static float turnZ(float x, float z, int turn) {
        return switch (turn) { case 1 -> -x; case 2 -> -z; case 3 -> x; default -> z; };
    }
}
