package com.sss.mining;

import java.util.*;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.*;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.DelegateBlockStateModel;
import net.neoforged.neoforge.client.model.quad.BakedNormals;
import net.neoforged.neoforge.client.event.ModelEvent;
import com.sss.cryptoeconomy.client.PortModels;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** Each cassette's face stays in the chunk mesh, with the rotors submitted separately. */
final class ServerCassetteModel extends DelegateBlockStateModel {
    private final Map<Direction,List<BlockStateModelPart>> slots;
    private ServerCassetteModel(BlockStateModel base,Map<Direction,List<BlockStateModelPart>> slots){super(base);this.slots=slots;}
    static void bake(ModelEvent.ModifyBakingResult event){
        var off=RackBakedModel.skin(event,"server_cassette_off").quads().getAll().get(0);
        var on=RackBakedModel.skin(event,"server_cassette_on").quads().getAll().get(0);
        var orientations=new EnumMap<Direction,List<BakedQuad>>(Direction.class);
        for(Direction facing:Direction.Plane.HORIZONTAL){var faces=new ArrayList<BakedQuad>(6);
            for(int i=0;i<3;i++){faces.add(place(off,facing,i));faces.add(place(on,facing,i));}orientations.put(facing,List.copyOf(faces));}
        event.getBakingResult().blockStateModels().replaceAll((state,model)->{
            if(!state.is(Mining.SERVER_RACK.get()))return model;
            var parts=new EnumMap<Direction,List<BlockStateModelPart>>(Direction.class);
            orientations.forEach((dir,quads)->parts.put(dir,quads.stream().map(q->RackBakedModel.part(model,List.of(q))).toList()));
            return new ServerCassetteModel(model,Map.copyOf(parts));
        });
    }
    @Override public void collectParts(BlockAndTintGetter level,BlockPos pos,BlockState state,RandomSource random,List<BlockStateModelPart> parts){
        super.collectParts(level,pos,state,random,parts);
        var data=level.getModelData(ServerRack.upper(state)?pos.below():pos);
        Integer packed=data.get(RackModelData.CARDS),running=data.get(RackModelData.RUNNING);
        if(packed==null||packed==0)return;
        int start=ServerRack.upper(state)?0:3;var faces=slots.get(state.getValue(Rack.FACE));
        for(int i=0;i<3;i++){int slot=start+i;if(RackModelData.card(packed,slot)==7)parts.add(faces.get(i*2+(running!=null&&(running&(1<<slot))!=0?1:0)));}
    }
    static BakedQuad place(BakedQuad face,Direction facing,int slot){
        int turn=(2-(int)(facing.toYRot()/90))&3;Vector3fc[] points=new Vector3fc[4];
        for(int i=0;i<4;i++){var p=face.position(i);float x=p.x()-.5f,z=p.z()-.5f;
            float rx=switch(turn){case 1->z;case 2->-x;case 3->-z;default->x;};float rz=switch(turn){case 1->-x;case 2->-z;case 3->x;default->z;};
            points[i]=new Vector3f(rx+.5f,p.y()+(5-5*slot)/16f,rz+.5f);
        }
        var m=face.materialInfo();return PortModels.transform(face,points,facing,PortModels.tint(m,m.tintIndex(),m.lightEmission(),null,false),BakedNormals.of(BakedNormals.pack(facing.getStepX(),facing.getStepY(),facing.getStepZ())));
    }
}
