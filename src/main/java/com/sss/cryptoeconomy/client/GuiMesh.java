package com.sss.cryptoeconomy.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2f;

import java.util.Arrays;

/** Submits immutable geometry to the native deferred GUI pipeline. No immediate GL calls. */
public final class GuiMesh {
    private final GuiGraphicsExtractor graphics;
    private final Matrix3x2f pose;
    private final ScreenRectangle scissor;
    private final RenderPipeline pipeline;
    private final TextureSetup texture;
    private final boolean textured;
    private float[] coordinates;
    private int[] colors;
    private int size;
    private float minX=Float.POSITIVE_INFINITY,minY=Float.POSITIVE_INFINITY;
    private float maxX=Float.NEGATIVE_INFINITY,maxY=Float.NEGATIVE_INFINITY;
    private boolean submitted;

    private GuiMesh(GuiGraphicsExtractor graphics,RenderPipeline pipeline,TextureSetup texture,boolean textured,int initialVertices) {
        this.graphics=graphics; this.pose=new Matrix3x2f(graphics.pose()); this.scissor=graphics.peekScissorStack();
        this.pipeline=pipeline; this.texture=texture; this.textured=textured;
        int capacity=Math.max(4,initialVertices);this.coordinates=new float[Math.multiplyExact(capacity,4)];this.colors=new int[capacity];
    }
    public static GuiMesh colored(GuiGraphicsExtractor g){return colored(g,32);}
    public static GuiMesh colored(GuiGraphicsExtractor g,int vertices){return new GuiMesh(g,RenderPipelines.GUI,TextureSetup.noTexture(),false,vertices);}
    public static GuiMesh textured(GuiGraphicsExtractor g,TextureSetup texture){return textured(g,texture,32);}
    public static GuiMesh textured(GuiGraphicsExtractor g,TextureSetup texture,int vertices){return new GuiMesh(g,RenderPipelines.GUI_TEXTURED,texture,true,vertices);}
    public void vertex(float x,float y,int color){vertex(x,y,0,0,color);}
    public void vertex(float x,float y,float u,float v,int color){
        if(submitted)throw new IllegalStateException("GUI mesh already submitted");
        if(!Float.isFinite(x)||!Float.isFinite(y)||!Float.isFinite(u)||!Float.isFinite(v))throw new IllegalArgumentException("Non-finite GUI quad");
        if(size==colors.length){colors=Arrays.copyOf(colors,size*2);coordinates=Arrays.copyOf(coordinates,size*8);}
        int offset=size*4;coordinates[offset]=x;coordinates[offset+1]=y;coordinates[offset+2]=u;coordinates[offset+3]=v;colors[size++]=color;
        minX=Math.min(minX,x); minY=Math.min(minY,y); maxX=Math.max(maxX,x); maxY=Math.max(maxY,y);
    }
    /** Native GUI uses quads; duplicate the final vertex for a triangle without changing coverage. */
    public void triangle(float ax,float ay,int ac,float bx,float by,int bc,float cx,float cy,int cc){
        vertex(ax,ay,ac);vertex(bx,by,bc);vertex(cx,cy,cc);vertex(cx,cy,cc);
    }
    public void quad(float ax,float ay,int ac,float bx,float by,int bc,float cx,float cy,int cc,float dx,float dy,int dc){
        vertex(ax,ay,ac);vertex(bx,by,bc);vertex(cx,cy,cc);vertex(dx,dy,dc);
    }
    public void draw(){
        if(submitted)throw new IllegalStateException("GUI mesh already submitted");submitted=true;
        if(size==0)return;if((size&3)!=0)throw new IllegalStateException("Incomplete GUI quad");
        int left=(int)Math.floor(minX),top=(int)Math.floor(minY),right=(int)Math.ceil(maxX),bottom=(int)Math.ceil(maxY);
        var transformed=new ScreenRectangle(left,top,Math.max(1,right-left),Math.max(1,bottom-top)).transformMaxBounds(pose);
        ScreenRectangle bounds=scissor==null?transformed:scissor.intersection(transformed);
        if(bounds==null)return;
        graphics.submitGuiElementRenderState(new MeshState(pose,scissor,bounds,pipeline,texture,textured,coordinates,colors,size));
    }
    private record MeshState(Matrix3x2f pose,ScreenRectangle scissorArea,ScreenRectangle bounds,RenderPipeline pipeline,
                             TextureSetup textureSetup,boolean textured,float[] coordinates,int[] colors,int size) implements GuiElementRenderState {
        @Override public void buildVertices(VertexConsumer out){
            for(int i=0;i<size;i++){
                int p=i*4;var vertex=out.addVertexWith2DPose(pose,coordinates[p],coordinates[p+1]);
                if(textured)vertex.setUv(coordinates[p+2],coordinates[p+3]);
                vertex.setColor(colors[i]);
            }
        }
    }
}
