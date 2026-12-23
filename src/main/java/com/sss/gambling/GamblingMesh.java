package com.sss.gambling;

import java.util.function.DoubleToIntFunction;
import java.util.List;
import net.minecraft.client.Minecraft;
import java.util.function.Consumer;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

public final class GamblingMesh {
    private static final int SEGMENTS = 256;
    private static final double TAU = 2 * Math.PI;
    private final BufferBuilder buffer;
    private final Matrix4f pose;

    private GamblingMesh(BufferBuilder buffer, Matrix4f pose) {
        this.buffer = buffer;
        this.pose = pose;
    }

    static void draw(GuiGraphics g, Consumer<GamblingMesh> drawing) {
        g.flush();
        var buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        drawing.accept(new GamblingMesh(buffer, g.pose().last().pose()));
        var batch = buffer.endOrDiscardIfEmpty();
        if (batch == null) return;
        var shader = RenderSystem.getShader();
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        int srcRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), dstRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        int srcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), dstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        try {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferUploader.drawWithShader(batch);
        } finally {
            RenderSystem.setShader(() -> shader);
            RenderSystem.blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            if (!blend) RenderSystem.disableBlend();
        }
    }

    /** Constant-color angular slices of a ring; angles use clockwise turns, zero at the top. */
    public record RingSlice(double start, double span, int color) {}
    record RingBand(double inner, double outer, double feather, int segments) {}

    static RingBand centeredRingBand(double inner,double outer,double pixelsPerUnit) {
        double feather=Math.min((outer-inner)*.45,GamblingVisualLayout.dialFeather(pixelsPerUnit));
        // Preserve the original boundaries at 50% coverage, not an enlarged opaque ring.
        return new RingBand(inner+feather/2,outer-feather/2,feather,
                GamblingVisualLayout.dialSegments(outer*pixelsPerUnit));
    }

    /** Same screen-pixel feather and mesh/GL-state handling as the Upgrader dial. */
    public static void drawSmoothRing(GuiGraphics g,double x,double y,double inner,double outer,List<RingSlice> slices) {
        if(outer<=inner||inner<=0||slices.stream().noneMatch(slice->slice.span()>0))return;
        var matrix=g.pose().last().pose();
        double pixelsPerUnit=Minecraft.getInstance().getWindow().getGuiScale()*Math.hypot(matrix.m00(),matrix.m01());
        RingBand band=centeredRingBand(inner,outer,pixelsPerUnit);
        draw(g, mesh->mesh.smoothRing(x,y,band,slices));
    }

    void smoothRing(double x,double y,RingBand band,List<RingSlice> slices) {
        // Every slice has exactly the same radial coverage; no feather between adjacent colors.
        for(RingSlice slice:slices)arc(x,y,band.inner(),band.outer(),slice.start(),slice.span(),
                band.feather(),band.segments(),phase->alpha(slice.color(),255));
    }

    record Point(double x, double y) {}

    private record Vertex(Point point, int color) {}

    static int alpha(int color, int opacity) {
        return color & 0xFFFFFF | opacity << 24;
    }

    static Point polar(double cx, double cy, double radius, double turn) {
        return new Point(cx + radius * Math.sin(turn * TAU), cy - radius * Math.cos(turn * TAU));
    }

    private void vertex(Vertex v) {
        int color = v.color();
        buffer.vertex(pose, (float) v.point().x(), (float) v.point().y(), 0)
                .color(color >> 16 & 255, color >> 8 & 255, color & 255, color >>> 24).endVertex();
    }

    private void triangle(Vertex a, Vertex b, Vertex c) {
        double cross = (b.point().x() - a.point().x()) * (c.point().y() - a.point().y())
                - (b.point().y() - a.point().y()) * (c.point().x() - a.point().x());
        vertex(a);
        vertex(cross > 0 ? c : b);
        vertex(cross > 0 ? b : c);
    }

    void triangle(Point a, Point b, Point c, int color) {
        triangle(new Vertex(a, color), new Vertex(b, color), new Vertex(c, color));
    }

    /** Screen-pixel alpha coverage centered on the unmodified triangle outline. */
    void smoothTriangle(Point a, Point b, Point c, int color, double pixel) {
        double cross=(b.x()-a.x())*(c.y()-a.y())-(b.y()-a.y())*(c.x()-a.x());
        double perimeter=length(a,b)+length(b,c)+length(c,a);
        if (!Double.isFinite(pixel)||pixel<=0||Math.abs(cross)<1e-6) {
            triangle(a,b,c,color);
            return;
        }
        // Keep the inner triangle nondegenerate even at small sizes.
        double half=Math.copySign(Math.min(.60*pixel,.45*Math.abs(cross)/perimeter),cross);
        Point ia=offsetCorner(c,a,b,half), ib=offsetCorner(a,b,c,half), ic=offsetCorner(b,c,a,half);
        Point oa=offsetCorner(c,a,b,-half), ob=offsetCorner(a,b,c,-half), oc=offsetCorner(b,c,a,-half);
        int clear=alpha(color,0);
        triangle(ia,ib,ic,color);
        quad(ia,color,ib,color,ob,clear,oa,clear);
        quad(ib,color,ic,color,oc,clear,ob,clear);
        quad(ic,color,ia,color,oa,clear,oc,clear);
    }

    private static double length(Point a,Point b) {
        return Math.hypot(b.x()-a.x(),b.y()-a.y());
    }

    static Point offsetCorner(Point previous,Point vertex,Point next,double offset) {
        double l1=length(previous,vertex), l2=length(vertex,next);
        double x1=(previous.y()-vertex.y())/l1, y1=(vertex.x()-previous.x())/l1;
        double x2=(vertex.y()-next.y())/l2, y2=(next.x()-vertex.x())/l2;
        double miter=offset/Math.max(1e-6,1+x1*x2+y1*y2);
        return new Point(vertex.x()+(x1+x2)*miter,vertex.y()+(y1+y2)*miter);
    }

    void quad(Point a, int ac, Point b, int bc, Point c, int cc, Point d, int dc) {
        var va = new Vertex(a, ac);
        var vb = new Vertex(b, bc);
        var vc = new Vertex(c, cc);
        triangle(va, vb, vc);
        triangle(va, vc, new Vertex(d, dc));
    }

    void arc(double cx, double cy, double inner, double outer, double start, double span,
             double feather, DoubleToIntFunction color) {
        arc(cx, cy, inner, outer, start, span, feather, SEGMENTS, color);
    }

    void arc(double cx, double cy, double inner, double outer, double start, double span,
             double feather, int fullCircleSegments, DoubleToIntFunction color) {
        if (span <= 0) return;
        int segments = Math.max(1, (int) Math.ceil(fullCircleSegments * span));
        GamblingArcPath.walk(start,span,segments,(a,b,sinA,cosA,sinB,cosB)->{
            int ca=color.applyAsInt(a), cb=color.applyAsInt(b);
            Point ia=new Point(cx+inner*sinA,cy-inner*cosA), ib=new Point(cx+inner*sinB,cy-inner*cosB);
            Point oa=new Point(cx+outer*sinA,cy-outer*cosA), ob=new Point(cx+outer*sinB,cy-outer*cosB);
            quad(ia,ca,ib,cb,ob,cb,oa,ca);
            if(feather>0){
                int clearA=alpha(ca,0),clearB=alpha(cb,0);
                if(inner>0){
                    double r=Math.max(0,inner-feather);
                    quad(new Point(cx+r*sinA,cy-r*cosA),clearA,new Point(cx+r*sinB,cy-r*cosB),clearB,ib,cb,ia,ca);
                }
                double r=outer+feather;
                quad(oa,ca,ob,cb,new Point(cx+r*sinB,cy-r*cosB),clearB,new Point(cx+r*sinA,cy-r*cosA),clearA);
            }
        });
    }

    void radialQuad(double cx, double cy, double inner, double outer, double from, double to,
                    int a, int b, int c, int d) {
        quad(polar(cx, cy, inner, from), a, polar(cx, cy, inner, to), b,
                polar(cx, cy, outer, to), c, polar(cx, cy, outer, from), d);
    }
}

