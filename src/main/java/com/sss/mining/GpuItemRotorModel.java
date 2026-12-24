package com.sss.mining;

import java.util.*;
import net.minecraft.client.renderer.item.*;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.client.event.ModelEvent;
import com.sss.cryptoeconomy.client.PortModels;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Matrix4f;

/** Bakes the loose GPU's rotors once, for hand, dropped item, inventory and frame rendering. */
final class GpuItemRotorModel  {
    private static final float FRONT_Z=10f;
    private static final float CENTER_Y=8.5f;
    private static final float[] HOUSING={
        -2.5f,-1.5f,2.5f,-1.5f,2.5f,1.5f,-2.5f,1.5f,
        -1.5f,-2.5f,1.5f,-2.5f,1.5f,-1.5f,-1.5f,-1.5f,
        -1.5f,1.5f,1.5f,1.5f,1.5f,2.5f,-1.5f,2.5f
    };
    private static final float[] HUB={-.5f,-.5f,.5f,-.5f,.5f,.5f,-.5f,.5f};
    private static List<BakedQuad> rotors(TextureAtlasSprite sprite){
        var quads=new ArrayList<BakedQuad>(18);
        for(float center:new float[]{4.5f,11.5f}){
            for(int q=0;q<HOUSING.length;q+=8)quads.add(quad(sprite,HOUSING,q,center,FRONT_Z+.016f,8.375f,8.625f,255,255));
            for(int q=0;q<GpuRotorShape.BLADES.length;q+=8)quads.add(quad(sprite,GpuRotorShape.BLADES,q,center,FRONT_Z+.032f,8.625f,8.375f,195,245));
            quads.add(quad(sprite,HUB,0,center,FRONT_Z+.048f,8.625f,8.625f,255,255));
        }
        return List.copyOf(quads);
    }
    private static void install(ModelEvent.ModifyBakingResult event,String item,List<BakedQuad> quads){
        var props=RackBakedModel.skin(event,item).properties();
        var extra=new CuboidItemModelWrapper(List.of(),PortModels.quads(quads),props,new Matrix4f());
        event.getBakingResult().itemStackModels().computeIfPresent(Mining.id(item),(key,base)->(output,stack,resolver,context,level,owner,seed)->{
            base.update(output,stack,resolver,context,level,owner,seed);extra.update(output,stack,resolver,context,level,owner,seed);
        });
    }
    static void install(ModelEvent.ModifyBakingResult event){
        for(String gpu:Rules.GPUS)install(event,gpu,rotors(RackBakedModel.skin(event,gpu).properties().particleMaterial().sprite()));
        install(event,"gpu_module_170hx",cassetteRotors(RackBakedModel.skin(event,"gpu_module_170hx_mounted").properties().particleMaterial().sprite()));
        var asicSprite=RackBakedModel.skin(event,Rules.GPUS[5]).properties().particleMaterial().sprite();if(asicSprite!=null)install(event,"asic_rock",asicRotors(asicSprite));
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
        var vertices=new Vector3fc[4];
        for(int i=0;i<4;i++){int j=start+i*2;vertices[i]=new Vector3f((centerX-points[j])/16f,(centerY+points[j+1])/16f,z/16f);}
        return PortModels.quad(sprite,vertices,Direction.NORTH,u,v,shadeNear,shadeFar);
    }
    private static BakedQuad quad(TextureAtlasSprite sprite,float[] points,int start,float center,float z,
                                  float u,float v,int shadeNear,int shadeFar){
        var vertices=new Vector3fc[4];
        for(int i=0;i<4;i++){int j=start+i*2;vertices[i]=new Vector3f((center+points[j])/16f,(CENTER_Y+points[j+1])/16f,z/16f);}
        return PortModels.quad(sprite,vertices,Direction.SOUTH,u,v,shadeNear,shadeFar);
    }
}
