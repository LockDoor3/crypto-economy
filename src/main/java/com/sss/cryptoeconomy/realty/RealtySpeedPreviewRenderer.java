package com.sss.cryptoeconomy.realty;

import com.mojang.blaze3d.systems.RenderSystem;
import com.sss.cryptoeconomy.client.EconomyStyle;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

/** A single local textured batch, referencing the game's themed terracotta sprite at runtime. No game blocks
 * or textures copied into the mod; no render targets, world rendering, particles, or quote work. */
final class RealtySpeedPreviewRenderer {
    private static final ResourceLocation STONE=new ResourceLocation("minecraft:block/stone");
    private static final ResourceLocation BLUE=new ResourceLocation(RealtySpeedPreview.themeSpritePath("BLUE"));
    private static final ResourceLocation GRAY=new ResourceLocation(RealtySpeedPreview.themeSpritePath("GRAY"));
    private static final ResourceLocation PURPLE=new ResourceLocation(RealtySpeedPreview.themeSpritePath("PURPLE"));
    private static final ResourceLocation GREEN=new ResourceLocation(RealtySpeedPreview.themeSpritePath("GREEN"));
    private static ResourceLocation themeSprite(){
        return switch(EconomyStyle.currentTheme()){
            case BLUE -> BLUE;
            case GRAY -> GRAY;
            case PURPLE -> PURPLE;
            case GREEN -> GREEN;
            case NETHERITE -> PURPLE;
        };
    }
    private RealtySpeedPreviewRenderer(){}
    static void draw(GuiGraphics g,RealtySpeedLayout.Card view,int rate,long elapsed){
        float scale=RealtySpeedPreview.scale(view.width(),view.height());
        if(scale<=0||view.width()<5||view.height()<5)return;
        var atlas=Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS);
        var sprite=atlas.apply(themeSprite());
        var floor=atlas.apply(STONE);
        if(sprite==null||floor==null)return;
        // Exact edge UVs can pick neighboring atlas texels during minification; inset both
        // endpoints without shrinking the geometry or changing the painter/depth ordering.
        float u0=RealtySpeedPreview.insetUv(sprite.getU0(),sprite.getU1());
        float u1=RealtySpeedPreview.insetUv(sprite.getU1(),sprite.getU0());
        float v0=RealtySpeedPreview.insetUv(sprite.getV0(),sprite.getV1());
        float v1=RealtySpeedPreview.insetUv(sprite.getV1(),sprite.getV0());
        float floorU=(floor.getU0()+floor.getU1())*.5f,floorV=(floor.getV0()+floor.getV1())*.5f;
        float ox=view.x()+view.width()/2f,oy=view.y()+view.height()/2f+scale;
        Matrix4f pose=g.pose().last().pose();
        g.flush();
        var buffer=Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.TRIANGLES,DefaultVertexFormat.POSITION_TEX_COLOR);
        RealtySpeedPreview.visit(rate,elapsed,(f,drop)->{
            float y=oy-drop*scale;
            int shade=f.shade();
            // Keep the floor independent of the selected theme: sample a neutral stone texel.
            float a=f.floor()?floorU:u0,b=f.floor()?floorU:u1,c=f.floor()?floorV:v0,d=f.floor()?floorV:v1;
            vertex(buffer,pose,ox+f.ax()*scale,y+f.ay()*scale,a,c,shade);
            vertex(buffer,pose,ox+f.bx()*scale,y+f.by()*scale,b,c,shade);
            vertex(buffer,pose,ox+f.cx()*scale,y+f.cy()*scale,b,d,shade);
            vertex(buffer,pose,ox+f.ax()*scale,y+f.ay()*scale,a,c,shade);
            vertex(buffer,pose,ox+f.cx()*scale,y+f.cy()*scale,b,d,shade);
            vertex(buffer,pose,ox+f.dx()*scale,y+f.dy()*scale,a,d,shade);
        });
        var batch=buffer.endOrDiscardIfEmpty();
        if(batch==null)return;
        var shader=RenderSystem.getShader();int texture=RenderSystem.getShaderTexture(0);
        float[] colors=RenderSystem.getShaderColor();float red=colors[0],green=colors[1],blue=colors[2],alpha=colors[3];
        boolean depth=GL11.glIsEnabled(GL11.GL_DEPTH_TEST),cull=GL11.glIsEnabled(GL11.GL_CULL_FACE);
        try{
            RenderSystem.disableDepthTest();RenderSystem.disableCull();
            RenderSystem.setShaderColor(1,1,1,1);
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0,TextureAtlas.LOCATION_BLOCKS);
            BufferUploader.drawWithShader(batch);
        }finally{
            RenderSystem.setShaderTexture(0,texture);RenderSystem.setShader(()->shader);
            RenderSystem.setShaderColor(red,green,blue,alpha);
            if(depth)RenderSystem.enableDepthTest();else RenderSystem.disableDepthTest();
            if(cull)RenderSystem.enableCull();else RenderSystem.disableCull();
        }
    }
    private static void vertex(BufferBuilder buffer,Matrix4f pose,float x,float y,float u,float v,int shade){
        buffer.vertex(pose,x,y,0).uv(u,v).color(shade,shade,shade,255).endVertex();
    }
}
