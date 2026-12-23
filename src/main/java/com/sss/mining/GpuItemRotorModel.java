package com.sss.mining;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;

/** Bakes the loose GPU's rotors once, for hand, dropped item, inventory and frame rendering. */
final class GpuItemRotorModel extends BakedModelWrapper<BakedModel> {
    private static final float FRONT_Z=10f;
    private static final float CENTER_Y=8.5f;
    private static final float[] HOUSING={
        -2.5f,-1.5f,2.5f,-1.5f,2.5f,1.5f,-2.5f,1.5f,
        -1.5f,-2.5f,1.5f,-2.5f,1.5f,-1.5f,-1.5f,-1.5f,
        -1.5f,1.5f,1.5f,1.5f,1.5f,2.5f,-1.5f,2.5f
    };
    private static final float[] HUB={-.5f,-.5f,.5f,-.5f,.5f,.5f,-.5f,.5f};
    private final List<BakedQuad> rotors;

    private GpuItemRotorModel(BakedModel base){
        super(base);
        var sprite=base.getParticleIcon();
        var quads=new ArrayList<BakedQuad>(18);
        for(float center:new float[]{4.5f,11.5f}){
            for(int q=0;q<HOUSING.length;q+=8)
                quads.add(quad(sprite,HOUSING,q,center,FRONT_Z+.016f,8.375f,8.625f,255,255));
            for(int q=0;q<GpuRotorShape.BLADES.length;q+=8)
                quads.add(quad(sprite,GpuRotorShape.BLADES,q,center,FRONT_Z+.032f,8.625f,8.375f,195,245));
            quads.add(quad(sprite,HUB,0,center,FRONT_Z+.048f,8.625f,8.625f,255,255));
        }
        rotors=List.copyOf(quads);
    }

    private GpuItemRotorModel(BakedModel base,List<BakedQuad> rotors){
        super(base);
        this.rotors=List.copyOf(rotors);
    }

    static void install(Map<ModelResourceLocation,BakedModel> models){
        for(String gpu:Rules.GPUS){
            models.computeIfPresent(ModelResourceLocation.inventory(Mining.id(gpu)),(key,base)->new GpuItemRotorModel(base));
            models.computeIfPresent(ModelResourceLocation.standalone(Mining.id("running/"+gpu)),(key,base)->new GpuItemRotorModel(base));
        }
        var mounted=models.get(ModelResourceLocation.standalone(Mining.id("item/gpu_module_170hx_mounted")));
        if(mounted!=null){
            var moduleKey=ModelResourceLocation.inventory(Mining.id("gpu_module_170hx"));
            models.computeIfPresent(moduleKey,(key,base)->new GpuItemRotorModel(base,cassetteRotors(mounted.getParticleIcon())));
        }
        var asicSprite=RackBakedModel.fanTexture(6);
        if(asicSprite!=null){
            var asicKey=ModelResourceLocation.inventory(Mining.id("asic_rock"));
            models.computeIfPresent(asicKey,(key,base)->new GpuItemRotorModel(base,asicRotors(asicSprite)));
        }
    }

    private static List<BakedQuad> cassetteRotors(TextureAtlasSprite sprite){
        var quads=new ArrayList<BakedQuad>(12);
        float[] blade={.10f,-.21f,1.37f,-.43f,1.23f,.22f,.13f,.29f};
        float[] hub={-.30f,-.30f,.30f,-.30f,.30f,.30f,-.30f,.30f};
        for(float center:new float[]{5.5f,10.5f}){
            for(int i=0;i<5;i++){
                double angle=i*Math.PI*2/5;
                float c=(float)Math.cos(angle),s=(float)Math.sin(angle);
                var turn=new float[8];
                for(int v=0;v<8;v+=2){
                    turn[v]=blade[v]*c-blade[v+1]*s;
                    turn[v+1]=blade[v]*s+blade[v+1]*c;
                }
                quads.add(front(sprite,turn,0,center,8.5f,2.978f,7.5f,6.5f,235,255));
            }
            quads.add(front(sprite,hub,0,center,8.5f,2.958f,7.5f,6.5f,245,245));
        }
        return quads;
    }

    private static List<BakedQuad> asicRotors(TextureAtlasSprite sprite){
        var quads=new ArrayList<BakedQuad>(18);
        for(float center:new float[]{4.5f,11.5f}){
            for(int q=0;q<HOUSING.length;q+=8)
                quads.add(front(sprite,HOUSING,q,center,8f,-.032f,8.375f,8.625f,255,255));
            for(int q=0;q<GpuRotorShape.BLADES.length;q+=8)
                quads.add(front(sprite,GpuRotorShape.BLADES,q,center,8f,-.048f,8.625f,8.375f,195,245));
            quads.add(front(sprite,HUB,0,center,8f,-.064f,8.625f,8.625f,255,255));
        }
        return quads;
    }

    private static BakedQuad front(TextureAtlasSprite sprite,float[] points,int start,float centerX,float centerY,
                                  float z,float u,float v,int shadeNear,int shadeFar){
        int[] data=new int[32];
        for(int i=0;i<4;i++){
            int p=i*8,j=start+i*2,shade=i<2?shadeNear:shadeFar;
            // Mirror x so the winding and normal face north, like the front of the item JSON.
            data[p]=Float.floatToRawIntBits((centerX-points[j])/16f);
            data[p+1]=Float.floatToRawIntBits((centerY+points[j+1])/16f);
            data[p+2]=Float.floatToRawIntBits(z/16f);
            data[p+3]=0xff000000|shade*0x010101;
            data[p+4]=Float.floatToRawIntBits(sprite.getU(u/16f));
            data[p+5]=Float.floatToRawIntBits(sprite.getV(v/16f));
            data[p+7]=0x00810000;
        }
        return new BakedQuad(data,-1,Direction.NORTH,sprite,true,false);
    }

    private static BakedQuad quad(TextureAtlasSprite sprite,float[] points,int start,float center,float z,
                                  float u,float v,int shadeNear,int shadeFar){
        int[] data=new int[32]; // BLOCK format: xyz, color, uv, light, normal.
        for(int i=0;i<4;i++){
            int p=i*8,j=start+i*2,shade=i<2?shadeNear:shadeFar;
            data[p]=Float.floatToRawIntBits((center+points[j])/16f);
            data[p+1]=Float.floatToRawIntBits((CENTER_Y+points[j+1])/16f);
            data[p+2]=Float.floatToRawIntBits(z/16f);
            data[p+3]=0xff000000|shade*0x010101;
            data[p+4]=Float.floatToRawIntBits(sprite.getU(u/16f));
            data[p+5]=Float.floatToRawIntBits(sprite.getV(v/16f));
            data[p+7]=0x007f0000; // +Z
        }
        return new BakedQuad(data,-1,Direction.SOUTH,sprite,true,false);
    }

    private List<BakedQuad> addRotors(List<BakedQuad> body,BlockState state,Direction face){
        if(state!=null||face!=null)return body;
        var quads=new ArrayList<BakedQuad>(body.size()+rotors.size());
        quads.addAll(body);
        quads.addAll(rotors);
        return quads;
    }

    @Override public List<BakedQuad> getQuads(BlockState state,Direction face,RandomSource random){
        return addRotors(originalModel.getQuads(state,face,random),state,face);
    }
    @Override public List<BakedQuad> getQuads(BlockState state,Direction face,RandomSource random,ModelData modelData,RenderType layer){
        return addRotors(originalModel.getQuads(state,face,random,modelData,layer),state,face);
    }
    @Override public BakedModel applyTransform(ItemDisplayContext context,PoseStack pose,boolean leftHand){
        var transformed=originalModel.applyTransform(context,pose,leftHand);
        return transformed==originalModel?this:transformed;
    }
    @Override public List<BakedModel> getRenderPasses(ItemStack stack,boolean fabulous){
        return List.of(this);
    }
}
