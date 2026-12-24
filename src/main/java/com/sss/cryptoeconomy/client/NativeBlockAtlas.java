package com.sss.cryptoeconomy.client;

import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.AtlasManager;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;

/** Minecraft's 26.3 atlas definition ID is distinct from its GPU texture location. */
public final class NativeBlockAtlas {
    private NativeBlockAtlas(){}

    public static TextureAtlas blocks(AtlasManager manager){
        return manager==null?null:manager.getAtlasOrThrow(AtlasIds.BLOCKS);
    }

    /** Missing sprites and an atlas between reload stages are expected, not render failures. */
    public static TextureAtlasSprite sprite(TextureAtlas atlas,Identifier id){
        if(atlas==null)return null;
        try{
            var sprite=atlas.getSprite(id);
            return sprite==atlas.missingSprite()?null:sprite;
        }catch(IllegalStateException unavailable){return null;}
    }

    public static TextureSetup texture(TextureAtlas atlas){
        if(atlas==null)return null;
        try{return TextureSetup.singleTexture(atlas.getTextureView(),atlas.getSampler());}
        catch(IllegalStateException unavailable){return null;}
    }
}
