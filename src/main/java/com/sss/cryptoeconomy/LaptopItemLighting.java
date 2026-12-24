package com.sss.cryptoeconomy;

import java.util.ArrayList;
import java.util.List;
import com.sss.cryptoeconomy.client.PortModels;
import net.minecraft.util.Util;
import net.minecraft.client.resources.model.geometry.*;
import net.minecraft.client.renderer.item.*;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;
import net.neoforged.neoforge.client.model.quad.BakedNormals;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** Retains the exact keycap geometry and animated full-bright RGB layer on laptop items. */
@EventBusSubscriber(modid=CryptoEconomy.ID,value=Dist.CLIENT)
public final class LaptopItemLighting {
    private static final int FIRST_LIGHT_TINT=1000,HUE_STEPS=360;
    private static final long CYCLE_MILLIS=8000L;
    private static final Identifier MODEL=Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"item/laptop");
    private static final StandaloneModelKey<PortModels.Skin> KEY=PortModels.key(MODEL);
    @SubscribeEvent public static void register(ModelEvent.RegisterStandalone event){PortModels.register(event,KEY,MODEL);}
    @SubscribeEvent public static void onModelBake(ModelEvent.ModifyBakingResult event){
        var skin=PortModels.get(event,KEY);var lights=new ArrayList<BakedQuad>();var hues=new ArrayList<Integer>();
        for(var face:skin.quads().getAll()){
            int tint=face.materialInfo().tintIndex();if(face.direction()!=Direction.UP||(tint!=LaptopFinishColors.KEYCAP_FACE&&tint!=LaptopFinishColors.ACCENT_KEYCAP_FACE))continue;
            float cx=0,cz=0;for(int i=0;i<4;i++){cx+=face.position(i).x()*.25f;cz+=face.position(i).z()*.25f;}
            float hue=cx*16*.050f+(cz*16-7.35f)*.055f;int hueIndex=FIRST_LIGHT_TINT+Math.floorMod(Math.round(hue*HUE_STEPS),HUE_STEPS);
            Vector3fc[] points=new Vector3fc[4];for(int i=0;i<4;i++){var p=face.position(i);points[i]=new Vector3f(Mth.lerp(.83f,cx,p.x()),p.y()+.001f,Mth.lerp(.70f,cz,p.z()));}
            var m=PortModels.tint(face.materialInfo(),hues.size(),15,null,false);hues.add(hueIndex);
            lights.add(PortModels.transform(face,points,Direction.UP,m,BakedNormals.UNSPECIFIED));
        }
        if(lights.isEmpty())return;
        var quads=ItemQuads.split(List.copyOf(lights));var extents=CuboidItemModelWrapper.computeExtents(lights);
        var frozen=List.copyOf(hues);
        event.getBakingResult().itemStackModels().computeIfPresent(CryptoEconomy.LAPTOP.getId(),(id,base)->(output,stack,resolver,context,level,owner,seed)->{
            base.update(output,stack,resolver,context,level,owner,seed);
            if(!LaptopFinish.rgbFromItem(stack))return;
            output.setAnimated();output.appendModelIdentityElement(KEY);var layer=output.newLayer();skin.properties().applyToLayer(layer,context);
            layer.setQuads(quads);layer.setExtents(()->extents);
            for(int index:frozen){int color=net.minecraft.util.ARGB.opaque(lightTint(index));layer.tintLayers().add(color);output.appendModelIdentityElement(color);}
        });
    }
    static boolean isLightTint(int index){return index>=FIRST_LIGHT_TINT&&index<FIRST_LIGHT_TINT+HUE_STEPS;}
    static int lightTint(int index){float phase=(Util.getMillis()%CYCLE_MILLIS)/(float)CYCLE_MILLIS;return Mth.hsvToRgb((phase+(index-FIRST_LIGHT_TINT)/(float)HUE_STEPS)%1f,.78f,1f);}
}
