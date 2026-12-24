package com.sss.cryptoeconomy.client;

import java.util.List;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.item.*;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.*;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.client.model.geom.builders.UVPair;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.standalone.*;
import net.neoforged.neoforge.client.model.quad.*;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** Resource-reload baked geometry and transforms shared by native block and item models. */
public final class PortModels {
    private PortModels() {}
    public record Skin(QuadCollection quads, ModelRenderProperties properties) {}
    public static StandaloneModelKey<Skin> key(Identifier id){return new StandaloneModelKey<>(id::toString);}
    public static void register(ModelEvent.RegisterStandalone event, StandaloneModelKey<Skin> key, Identifier id){
        event.register(key,new SimpleUnbakedStandaloneModel<>(id,(model,baker,name)->{
            var slots=model.getTopTextureSlots();
            return new Skin(model.bakeTopGeometry(slots,baker,BlockModelRotation.IDENTITY),ModelRenderProperties.fromResolvedModel(baker,model,slots));
        }));
    }
    public static Skin get(ModelEvent.ModifyBakingResult event,StandaloneModelKey<Skin> key){
        return java.util.Objects.requireNonNull(event.getBakingResult().standaloneModels().get(key),"Missing standalone "+key);
    }
    public static QuadCollection quads(List<BakedQuad> list){var b=new QuadCollection.Builder();list.forEach(b::addUnculledFace);return b.build();}
    public static BakedQuad transform(BakedQuad q,Vector3fc[] p,Direction dir,BakedQuad.MaterialInfo mat,BakedNormals n){
        return new BakedQuad(p[0],p[1],p[2],p[3],q.packedUV0(),q.packedUV1(),q.packedUV2(),q.packedUV3(),dir,mat,n,q.bakedColors());
    }
    public static BakedQuad.MaterialInfo tint(BakedQuad.MaterialInfo m,int tint,int emission,Direction shade,boolean ao){
        return new BakedQuad.MaterialInfo(m.sprite(),m.layer(),m.itemRenderType(),m.itemGlintRenderType(),m.itemGlintSpecialRenderType(),tint,shade,emission,ao);
    }
    public static BakedQuad quad(TextureAtlasSprite sprite, Vector3fc[] p, Direction side,float u,float v,int near,int far){
        long uv=UVPair.pack(sprite.getU(u/16f),sprite.getV(v/16f));
        var mat=BakedQuad.MaterialInfo.of(new Material.Baked(sprite,false),sprite.transparency(),-1,side,0,false);
        int a=0xff000000|near*0x010101,b=0xff000000|far*0x010101;
        return new BakedQuad(p[0],p[1],p[2],p[3],uv,uv,uv,uv,side,mat,BakedNormals.UNSPECIFIED,BakedColors.of(a,a,b,b));
    }
}
