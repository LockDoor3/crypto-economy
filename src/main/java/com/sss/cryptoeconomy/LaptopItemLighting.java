package com.sss.cryptoeconomy;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Reuses the baked laptop keycaps, adding an animated light layer only to RGB items. */
@Mod.EventBusSubscriber(modid=CryptoEconomy.ID,bus=Mod.EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class LaptopItemLighting extends BakedModelWrapper<BakedModel> {
    private static final int FIRST_LIGHT_TINT=1000, HUE_STEPS=360;
    private static final long CYCLE_MILLIS=8000L;
    private final List<BakedModel> litPasses;

    private LaptopItemLighting(BakedModel base,List<BakedQuad> lights){
        super(base);
        litPasses=List.of(new Lit(base,lights));
    }

    @SubscribeEvent public static void onModelBake(ModelEvent.ModifyBakingResult event){
        var key=new ModelResourceLocation(CryptoEconomy.LAPTOP.getId(),"inventory");
        event.getModels().computeIfPresent(key,(id,base)->{
            var lights=new ArrayList<BakedQuad>();
            for(var face:base.getQuads(null,null,RandomSource.create(0))){
                int tint=face.getTintIndex();
                if(face.getDirection()==Direction.UP&&(tint==LaptopFinishColors.KEYCAP_FACE||
                        tint==LaptopFinishColors.ACCENT_KEYCAP_FACE)){
                    lights.add(makeLight(face));
                }
            }
            return lights.isEmpty()?base:new LaptopItemLighting(base,List.copyOf(lights));
        });
    }

    private static BakedQuad makeLight(BakedQuad face){
        var data=face.getVertices().clone();
        int stride=data.length/4;
        float centerX=0,centerZ=0;
        for(int i=0;i<data.length;i+=stride){
            centerX+=Float.intBitsToFloat(data[i])*.25f;
            centerZ+=Float.intBitsToFloat(data[i+2])*.25f;
        }
        // Keep a visible rim around the light so gold and painted finishes still read as such.
        for(int i=0;i<data.length;i+=stride){
            data[i]=Float.floatToRawIntBits(Mth.lerp(.83f,centerX,Float.intBitsToFloat(data[i])));
            data[i+1]=Float.floatToRawIntBits(Float.intBitsToFloat(data[i+1])+.001f);
            data[i+2]=Float.floatToRawIntBits(Mth.lerp(.70f,centerZ,Float.intBitsToFloat(data[i+2])));
            data[i+3]=0xffffffff;
            data[i+6]=LightTexture.FULL_BRIGHT;
        }
        // Encode the keyboard gradient in the tint index; no per-item mutable animation state.
        float hue=centerX*16*.050f+(centerZ*16-7.35f)*.055f;
        int tint=FIRST_LIGHT_TINT+Math.floorMod(Math.round(hue*HUE_STEPS),HUE_STEPS);
        return new BakedQuad(data,tint,Direction.UP,face.getSprite(),false,false);
    }

    static boolean isLightTint(int index){return index>=FIRST_LIGHT_TINT&&index<FIRST_LIGHT_TINT+HUE_STEPS;}
    static int lightTint(int index){
        float phase=(Util.getMillis()%CYCLE_MILLIS)/(float)CYCLE_MILLIS;
        return Mth.hsvToRgb((phase+(index-FIRST_LIGHT_TINT)/(float)HUE_STEPS)%1f,.78f,1f);
    }

    @Override public BakedModel applyTransform(ItemDisplayContext context,PoseStack pose,boolean leftHand){
        var transformed=originalModel.applyTransform(context,pose,leftHand);
        return transformed==originalModel?this:new LaptopItemLighting(transformed,((Lit)litPasses.get(0)).lights);
    }

    @Override public List<BakedModel> getRenderPasses(ItemStack stack,boolean fabulous){
        return LaptopFinish.rgbFromItem(stack)?litPasses:originalModel.getRenderPasses(stack,fabulous);
    }

    private static final class Lit extends BakedModelWrapper<BakedModel> {
        private final List<BakedQuad> lights, itemQuads;
        Lit(BakedModel base,List<BakedQuad> lights){
            super(base);
            this.lights=lights;
            var quads=new ArrayList<>(base.getQuads(null,null,RandomSource.create(0)));
            quads.addAll(lights);
            itemQuads=List.copyOf(quads);
        }
        @Override public List<BakedQuad> getQuads(BlockState state,Direction face,RandomSource random){
            return state==null&&face==null?itemQuads:originalModel.getQuads(state,face,random);
        }
        @Override public List<BakedQuad> getQuads(BlockState state,Direction face,RandomSource random,ModelData data,
                                                  RenderType layer){
            return state==null&&face==null?itemQuads:originalModel.getQuads(state,face,random,data,layer);
        }
    }
}
