package com.sss.mining;

import java.util.*;
import net.minecraft.client.renderer.item.*;
import net.minecraft.client.resources.model.geometry.*;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.quad.BakedNormals;
import com.sss.cryptoeconomy.client.PortModels;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** The item casing and the actual installed GPU/cassette parts have identical display transforms. */
final class RackItemContentsModel {
    private static final String BASIC="basic_mining_rig",SERVER="server_mining_rig",CASSETTE="gpu_module_170hx";
    static void install(ModelEvent.ModifyBakingResult event){
        var gpuModels=new ArrayList<List<BakedQuad>>();
        for(String gpu:Rules.GPUS)gpuModels.add(RackBakedModel.exposed(RackBakedModel.skin(event,gpu).quads().getAll()));
        var basic=new ArrayList<List<BakedQuad>>();
        for(int slot=0;slot<6;slot++)for(var source:gpuModels){var quads=new ArrayList<BakedQuad>(source.size());for(var q:source)quads.add(RackBakedModel.place(q,Direction.NORTH,slot));basic.add(List.copyOf(quads));}
        var source=RackBakedModel.skin(event,"server_cassette_off").quads().getAll();
        var server=new ArrayList<List<BakedQuad>>();
        for(int slot=0;slot<6;slot++)server.add(List.of(serverItemFace(ServerCassetteModel.place(source.get(0),Direction.NORTH,slot%3),slot<3)));
        wrap(event,BASIC,false,List.copyOf(basic));wrap(event,SERVER,true,List.copyOf(server));
    }
    private static BakedQuad serverItemFace(BakedQuad face,boolean upper){
        Vector3fc[] vertices=new Vector3fc[4];for(int i=0;i<4;i++){var p=face.position(i);vertices[i]=new Vector3f(.25f+p.x()*.5f,(upper?.5f:0f)+p.y()*.5f,3.75f/16f);}
        return PortModels.transform(face,vertices,face.direction(),face.materialInfo(),face.bakedNormals());
    }
    private static void wrap(ModelEvent.ModifyBakingResult event,String name,boolean server,List<List<BakedQuad>> parts){
        var props=RackBakedModel.skin(event,name).properties();
        event.getBakingResult().itemStackModels().computeIfPresent(Mining.id(name),(id,base)->(output,item,resolver,context,level,owner,seed)->{
            base.update(output,item,resolver,context,level,owner,seed);
            var tag=MiningStackData.blockEntity(item);if(tag==null)return;
            var rows=tag.getCompoundOrEmpty("Items").getListOrEmpty("Items");var contents=new ArrayList<BakedQuad>();int used=0;
            for(int i=0;i<rows.size();i++){
                var row=rows.getCompoundOrEmpty(i);int slot=row.getIntOr("Slot",0);
                if(slot<0||slot>=6||(used&(1<<slot))!=0||(row.contains("count")?row.getIntOr("count",0):row.getIntOr("Count",0))<=0)continue;
                String saved=MiningIds.canonicalSavedItemId(row.getStringOr("id",""));
                if(server){if(!saved.equals(Mining.ID+":"+CASSETTE))continue;contents.addAll(parts.get(slot));}
                else{int model=-1;for(int n=0;n<Rules.GPUS.length;n++)if(saved.equals(Mining.ID+":"+Rules.GPUS[n])){model=n;break;}if(model<0)continue;contents.addAll(parts.get(slot*Rules.GPUS.length+model));}
                used|=1<<slot;
            }
            if(contents.isEmpty())return;
            output.appendModelIdentityElement(List.copyOf(contents));var layer=output.newLayer();
            props.applyToLayer(layer,context);if(item.hasFoil())layer.setFoilType(ItemStackRenderState.FoilType.STANDARD);
            layer.setQuads(ItemQuads.split(contents));var extents=CuboidItemModelWrapper.computeExtents(contents);layer.setExtents(()->extents);
        });
    }
}
