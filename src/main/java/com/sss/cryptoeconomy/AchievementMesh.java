package com.sss.cryptoeconomy;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;

/** Legacy native GUI quads. Uses the caller's transform and Minecraft-owned
 * buffer/state pipeline; flush once per surface and never per particle. */
final class AchievementMesh {
    private final GuiGraphics g;
    private final VertexConsumer out;
    private final Matrix4f pose;
    private AchievementMesh(GuiGraphics g) {
        this.g=g;this.pose=g.pose().last().pose();
        this.out=g.bufferSource().getBuffer(RenderType.gui());
    }
    static AchievementMesh colored(GuiGraphics g,int vertexBudget){return new AchievementMesh(g);}
    void vertex(float x,float y,int c){out.vertex(pose,x,y,0).color(c).endVertex();}
    void quad(float ax,float ay,int a,float bx,float by,int b,float cx,float cy,int c,float dx,float dy,int d){
        vertex(ax,ay,a);vertex(bx,by,b);vertex(cx,cy,c);vertex(dx,dy,d);
    }
    void triangle(float ax,float ay,int a,float bx,float by,int b,float cx,float cy,int c){quad(ax,ay,a,bx,by,b,cx,cy,c,cx,cy,c);}
    void draw(){g.flush();}
}