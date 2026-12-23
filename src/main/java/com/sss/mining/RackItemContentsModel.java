package com.sss.mining;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;

/** Reuses the stopped block's parts, positioned inside the block item's existing casing. */
final class RackItemContentsModel extends BakedModelWrapper<BakedModel> {
    private static final String BASIC="basic_mining_rig", SERVER="server_mining_rig", CASSETTE="gpu_module_170hx";
    private final boolean server;
    private final List<List<BakedQuad>> parts;

    private RackItemContentsModel(BakedModel base,boolean server,List<List<BakedQuad>> parts){
        super(base);
        this.server=server;
        this.parts=parts;
    }

    static void install(Map<ModelResourceLocation,BakedModel> models){
        var random=RandomSource.create(0);
        var gpuModels=new ArrayList<List<BakedQuad>>();
        for(String gpu:Rules.GPUS){
            var model=models.get(key(gpu));
            var source=new ArrayList<BakedQuad>();
            if(model!=null){
                source.addAll(model.getQuads(null,null,random));
                for(var direction:Direction.values())source.addAll(model.getQuads(null,direction,random));
            }
            gpuModels.add(RackBakedModel.exposed(source));
        }
        var gpuParts=new ArrayList<List<BakedQuad>>();
        for(int slot=0;slot<6;slot++){
            for(var source:gpuModels){
                var quads=new ArrayList<BakedQuad>(source.size());
                for(var face:source)quads.add(RackBakedModel.place(face,Direction.NORTH,slot));
                gpuParts.add(List.copyOf(quads));
            }
        }
        List<List<BakedQuad>> basic=List.copyOf(gpuParts);
        models.computeIfPresent(key(BASIC),(id,base)->new RackItemContentsModel(base,false,basic));
        var cassette=models.get(ModelResourceLocation.standalone(Mining.id("block/server_cassette_off")));
        if(cassette==null)return;
        var source=cassette.getQuads(null,null,random);
        if(source.isEmpty())return;
        var bands=new ArrayList<List<BakedQuad>>(6);
        for(int slot=0;slot<6;slot++){
            var face=ServerCassetteModel.place(source.get(0),Direction.NORTH,slot%3);
            bands.add(List.of(serverItemFace(face,slot<3)));
        }
        List<List<BakedQuad>> server=List.copyOf(bands);
        models.computeIfPresent(key(SERVER),(id,base)->new RackItemContentsModel(base,true,server));
    }

    private static ModelResourceLocation key(String path){return ModelResourceLocation.inventory(Mining.id(path));}

    private static BakedQuad serverItemFace(BakedQuad face,boolean upper){
        int[] points=face.getVertices().clone();
        for(int i=0,stride=points.length/4;i<points.length;i+=stride){
            points[i]=Float.floatToRawIntBits(.25f+Float.intBitsToFloat(points[i])*.5f);
            points[i+1]=Float.floatToRawIntBits((upper?.5f:0f)+Float.intBitsToFloat(points[i+1])*.5f);
            // The item is half-height; its front bays are behind the rails but ahead of the front panel.
            points[i+2]=Float.floatToRawIntBits(3.75f/16f);
        }
        return new BakedQuad(points,face.getTintIndex(),face.getDirection(),face.getSprite(),face.isShade(),face.hasAmbientOcclusion());
    }

    @Override public BakedModel applyTransform(ItemDisplayContext context,PoseStack pose,boolean leftHand){
        var transformed=originalModel.applyTransform(context,pose,leftHand);
        return transformed==originalModel?this:new RackItemContentsModel(transformed,server,parts);
    }

    @Override public List<BakedModel> getRenderPasses(ItemStack stack,boolean fabulous){
        var tag=MiningStackData.blockEntity(stack);
        if(tag==null)return originalModel.getRenderPasses(stack,fabulous);
        var rows=tag.getCompound("Items").getList("Items",Tag.TAG_COMPOUND);
        var contents=new ArrayList<BakedQuad>();
        int used=0;
        for(int i=0;i<rows.size();i++){
            var row=rows.getCompound(i);
            int slot=row.getInt("Slot");
            if(slot<0||slot>=6||(used&(1<<slot))!=0||(row.contains("count")?row.getInt("count"):row.getInt("Count"))<=0)continue;
            String id=MiningIds.canonicalSavedItemId(row.getString("id"));
            if(server){
                if(!id.equals(Mining.ID+":"+CASSETTE))continue;
                contents.addAll(parts.get(slot));
            }else{
                int model=-1;
                for(int n=0;n<Rules.GPUS.length;n++)if(id.equals(Mining.ID+":"+Rules.GPUS[n])){model=n;break;}
                if(model<0)continue;
                contents.addAll(parts.get(slot*Rules.GPUS.length+model));
            }
            used|=1<<slot;
        }
        return contents.isEmpty()?originalModel.getRenderPasses(stack,fabulous):
                List.of(new Filled(originalModel,contents));
    }

    private static final class Filled extends BakedModelWrapper<BakedModel> {
        private final List<BakedQuad> contents;
        Filled(BakedModel base,List<BakedQuad> contents){super(base);this.contents=contents;}

        private List<BakedQuad> merge(List<BakedQuad> frame,BlockState state,Direction face){
            if(state!=null||face!=null)return frame;
            var quads=new ArrayList<BakedQuad>(frame.size()+contents.size());
            quads.addAll(frame);
            quads.addAll(contents);
            return quads;
        }

        @Override public List<BakedQuad> getQuads(BlockState state,Direction face,RandomSource random){
            return merge(originalModel.getQuads(state,face,random),state,face);
        }

        @Override public List<BakedQuad> getQuads(BlockState state,Direction face,RandomSource random,ModelData modelData,RenderType layer){
            return merge(originalModel.getQuads(state,face,random,modelData,layer),state,face);
        }
    }
}
