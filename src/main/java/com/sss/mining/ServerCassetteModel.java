package com.sss.mining;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;

/** A single opaque face per cassette, compiled with the chunk instead of emitted every frame. */
final class ServerCassetteModel extends BakedModelWrapper<BakedModel> {
    private final Map<Direction,List<BakedQuad>> slots;
    private ServerCassetteModel(BakedModel base,Map<Direction,List<BakedQuad>> slots) {
        super(base);
        this.slots=slots;
    }

    static void bake(Map<ModelResourceLocation,BakedModel> models,RandomSource random) {
        var orientations=new EnumMap<Direction,List<BakedQuad>>(Direction.class);
        var off=source(models,random,"off");
        var on=source(models,random,"on");
        for(Direction facing:Direction.Plane.HORIZONTAL){
            var faces=new ArrayList<BakedQuad>(6);
            for(int i=0;i<3;i++){
                faces.add(place(off,facing,i));
                faces.add(place(on,facing,i));
            }
            orientations.put(facing,List.copyOf(faces));
        }
        var immutable=Map.copyOf(orientations);
        models.replaceAll((key,model)->true
            && Mining.ID.equals(key.id().getNamespace()) && "server_mining_rig".equals(key.id().getPath())
            && !"inventory".equals(key.getVariant()) ? new ServerCassetteModel(model,immutable) : model);
    }

    private static BakedQuad source(Map<ModelResourceLocation,BakedModel> models,RandomSource random,String status){
        var id=Mining.id("block/server_cassette_"+status);
        return Objects.requireNonNull(models.get(ModelResourceLocation.standalone(id)),"Missing "+id).getQuads(null,null,random).get(0);
    }

    @Override public ModelData getModelData(BlockAndTintGetter level,BlockPos pos,BlockState state,ModelData data){
        if(ServerRack.upper(state) && level.getBlockEntity(pos.below()) instanceof Rig lower && lower.serverRack())
            return lower.getModelData();
        return data;
    }

    @Override public List<BakedQuad> getQuads(BlockState state,Direction side,RandomSource random,ModelData data,RenderType layer){
        var frame=super.getQuads(state,side,random,data,layer);
        if(state==null || side!=null || (layer!=null && layer!=RenderType.solid()))return frame;
        Integer packed=data.get(RackModelData.CARDS);
        if(packed==null || packed==0)return frame;
        Integer running=data.get(RackModelData.RUNNING);
        int start=ServerRack.upper(state)?0:3;
        var faces=slots.get(state.getValue(Rack.FACE));
        ArrayList<BakedQuad> result=null;
        for(int i=0;i<3;i++){
            int slot=start+i;
            if(RackModelData.card(packed,slot)!=7)continue;
            if(result==null)result=new ArrayList<>(frame);
            result.add(faces.get(i*2+(running!=null && (running&(1<<slot))!=0?1:0)));
        }
        return result==null?frame:result;
    }

    static BakedQuad place(BakedQuad face,Direction facing,int slot){
        int turn=(2-(int)(facing.toYRot()/90))&3;
        int[] vertices=face.getVertices().clone();
        int stride=vertices.length/4;
        for(int i=0;i<vertices.length;i+=stride){
            float x=Float.intBitsToFloat(vertices[i])-.5f;
            float z=Float.intBitsToFloat(vertices[i+2])-.5f;
            float rx=switch(turn){case 1->z;case 2->-x;case 3->-z;default->x;};
            float rz=switch(turn){case 1->-x;case 2->-z;case 3->x;default->z;};
            vertices[i]=Float.floatToRawIntBits(rx+.5f);
            vertices[i+1]=Float.floatToRawIntBits(Float.intBitsToFloat(vertices[i+1])+(5-5*slot)/16f);
            vertices[i+2]=Float.floatToRawIntBits(rz+.5f);
            int k=i+stride-1;
            vertices[k]=(vertices[k]&0xFF00FF00)|((facing.getStepX()*127)&255)|(((facing.getStepZ()*127)&255)<<16);
        }
        return new BakedQuad(vertices,face.getTintIndex(),facing,face.getSprite(),false,false);
    }
}
