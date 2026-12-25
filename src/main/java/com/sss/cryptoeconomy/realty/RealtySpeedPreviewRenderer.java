package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.client.EconomyStyle;
import com.sss.cryptoeconomy.client.GuiMesh;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import com.sss.cryptoeconomy.client.NativeBlockAtlas;
import net.minecraft.resources.Identifier;

/** A single local textured batch, referencing the game's themed terracotta sprite at runtime. No game blocks
 * or textures copied into the mod; no render targets, world rendering, particles, or quote work. */
final class RealtySpeedPreviewRenderer {
    private static final Identifier STONE=Identifier.parse("minecraft:block/stone");
    private static final Identifier BLUE=Identifier.parse(RealtySpeedPreview.themeSpritePath("BLUE"));
    private static final Identifier GRAY=Identifier.parse(RealtySpeedPreview.themeSpritePath("GRAY"));
    private static final Identifier PURPLE=Identifier.parse(RealtySpeedPreview.themeSpritePath("PURPLE"));
    private static final Identifier GREEN=Identifier.parse(RealtySpeedPreview.themeSpritePath("GREEN"));
    private static Identifier themeSprite(){
        return switch(EconomyStyle.currentTheme()){
            case BLUE -> BLUE;
            case GRAY -> GRAY;
            case PURPLE -> PURPLE;
            case GREEN -> GREEN;
            case NETHERITE -> PURPLE;
        };
    }
    private RealtySpeedPreviewRenderer(){}
    static void draw(GuiGraphicsExtractor g,RealtySpeedLayout.Card view,int rate,long elapsed){
        float scale=RealtySpeedPreview.scale(view.width(),view.height());
        if(scale<=0||view.width()<5||view.height()<5)return;
        var atlas=NativeBlockAtlas.blocks(Minecraft.getInstance().getAtlasManager());
        var sprite=NativeBlockAtlas.sprite(atlas,themeSprite());
        var floor=NativeBlockAtlas.sprite(atlas,STONE);
        var texture=NativeBlockAtlas.texture(atlas);
        if(sprite==null||floor==null||texture==null){drawFallback(g,view,rate,elapsed,scale);return;}
        // Exact edge UVs can pick neighboring atlas texels during minification; inset both
        // endpoints without shrinking the geometry or changing the painter/depth ordering.
        float u0=RealtySpeedPreview.insetUv(sprite.getU0(),sprite.getU1());
        float u1=RealtySpeedPreview.insetUv(sprite.getU1(),sprite.getU0());
        float v0=RealtySpeedPreview.insetUv(sprite.getV0(),sprite.getV1());
        float v1=RealtySpeedPreview.insetUv(sprite.getV1(),sprite.getV0());
        float floorU=(floor.getU0()+floor.getU1())*.5f,floorV=(floor.getV0()+floor.getV1())*.5f;
        float ox=view.x()+view.width()/2f,oy=view.y()+view.height()/2f+scale;
        var mesh=GuiMesh.textured(g,texture);
        VertexSink sink=mesh::vertex;
        RealtySpeedPreview.visit(rate,elapsed,(f,drop)->{
            float y=oy-drop*scale;
            int shade=f.shade();
            // Keep the floor independent of the selected theme: sample a neutral stone texel.
            float a=f.floor()?floorU:u0,b=f.floor()?floorU:u1,c=f.floor()?floorV:v0,d=f.floor()?floorV:v1;
            int color=0xff000000|shade*0x010101;
            emitFace(sink,f,ox,y,scale,a,b,c,d,color);
        });
        mesh.draw();
    }
    /** During resource reload, keep the same cached animation with neutral floor and theme colors. */
    private static void drawFallback(GuiGraphicsExtractor g,RealtySpeedLayout.Card view,int rate,long elapsed,float scale){
        int base=switch(EconomyStyle.currentTheme()){
            case BLUE -> 0x4A3B5B;
            case GRAY -> 0x392A24;
            case PURPLE -> 0x774756;
            case GREEN -> 0x4C532A;
            case NETHERITE -> 0x382346;
        };
        float ox=view.x()+view.width()/2f,oy=view.y()+view.height()/2f+scale;
        var mesh=GuiMesh.colored(g);
        VertexSink sink=mesh::vertex;
        RealtySpeedPreview.visit(rate,elapsed,(f,drop)->{
            float y=oy-drop*scale;
            int color=shaded(f.floor()?0xAAAAAA:base,f.shade());
            emitFace(sink,f,ox,y,scale,0,0,0,0,color);
        });
        mesh.draw();
    }
    @FunctionalInterface interface VertexSink {void vertex(float x,float y,float u,float v,int color);}

    /** Native GUI pipelines cull backfaces. Match vanilla BlitRenderState's negative signed
     * screen-space winding (top-left, bottom-left, bottom-right, top-right). The old immediate
     * renderer disabled culling, so its projected X, Z and top/floor faces had mixed winding.
     * Reverse only the vertex order, never their paired UVs, colors or painter order. */
    static void emitFace(VertexSink out,RealtySpeedPreview.Face f,float ox,float oy,float scale,
                         float u0,float u1,float v0,float v1,int color){
        float ax=ox+f.ax()*scale,ay=oy+f.ay()*scale;
        float bx=ox+f.bx()*scale,by=oy+f.by()*scale;
        float cx=ox+f.cx()*scale,cy=oy+f.cy()*scale;
        float dx=ox+f.dx()*scale,dy=oy+f.dy()*scale;
        float winding=(f.bx()-f.ax())*(f.cy()-f.ay())-(f.by()-f.ay())*(f.cx()-f.ax());
        out.vertex(ax,ay,u0,v0,color);
        if(winding>0){
            out.vertex(dx,dy,u0,v1,color);
            out.vertex(cx,cy,u1,v1,color);
            out.vertex(bx,by,u1,v0,color);
        }else{
            out.vertex(bx,by,u1,v0,color);
            out.vertex(cx,cy,u1,v1,color);
            out.vertex(dx,dy,u0,v1,color);
        }
    }
    static int shaded(int rgb,int shade){
        return 0xff000000|(((rgb>>>16)&255)*shade/255)<<16|(((rgb>>>8)&255)*shade/255)<<8|(rgb&255)*shade/255;
    }
}
