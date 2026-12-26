package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.client.GuiMesh;
import com.sss.cryptoeconomy.client.UiEditBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** One continuous contour for the inspector and pointer. At no point is a triangle painted over
 * a straight border. The same coverage feather smooths the tiny completion mark at any GUI scale. */
final class AchievementSheetInk {
    private AchievementSheetInk() {}
    private static final int ARC=8, CORNERS=4*(ARC+1), POINTS=CORNERS+3;
    private static final float[] NX=new float[CORNERS], NY=new float[CORNERS];
    private static final float[] TICK_X={.05f,1.22f,2.88f,5.93f,7f,2.97f};
    private static final float[] TICK_Y={3.55f,2.38f,4.07f,.62f,1.58f,6.42f};
    private static final float[] TICK_IX=new float[6], TICK_IY=new float[6];
    static {
        for(int i=0;i<CORNERS;i++){
            double angle=(i/(ARC+1)-1+i%(ARC+1)/(double)ARC)*Math.PI*.5;
            NX[i]=(float)Math.cos(angle); NY[i]=(float)Math.sin(angle);
        }
        // Inset the clockwise screen-space contour by a true signed distance, including the elbow.
        for(int i=0;i<6;i++){
            int p=(i+5)%6,n=(i+1)%6;
            float ax=TICK_X[i]-TICK_X[p],ay=TICK_Y[i]-TICK_Y[p],bx=TICK_X[n]-TICK_X[i],by=TICK_Y[n]-TICK_Y[i];
            float al=(float)Math.hypot(ax,ay),bl=(float)Math.hypot(bx,by);
            ax/=al;ay/=al;bx/=bl;by/=bl;
            float m=1f/(1f+ax*bx+ay*by);
            TICK_IX[i]=-(ay+by)*m;TICK_IY[i]=(ax+bx)*m;
        }
    }

    /** Scratch coordinates are copied into a new immutable native GuiMesh at submission time. */
    private static final ThreadLocal<Contour> BUFFER=ThreadLocal.withInitial(Contour::new);
    static final class Contour {
        final float[] x=new float[POINTS],y=new float[POINTS],ix=new float[POINTS],iy=new float[POINTS];
        int n; float fanX,fanY;
        void at(int i,float px,float py,float dx,float dy){x[i]=px;y[i]=py;ix[i]=dx;iy[i]=dy;}
        void sheet(float left,float top,float w,float h,float desired){
            float r=Math.min(9,Math.min(w,h)*.5f),half=5, rise=4;
            float tip=Math.clamp(desired,left+r+half+1,left+w-r-half-1);
            // Keeping the fan at the pointer's own X makes the shoulders visible even at the end cards.
            n=POINTS;fanX=tip;fanY=top+h*.5f;
            for(int i=0;i<CORNERS;i++){
                int c=i/(ARC+1);
                float cx=left+(c<2?w-r:r),cy=top+(c==0||c==3?r:h-r);
                at(i,cx+r*NX[i],cy+r*NY[i],-NX[i],-NY[i]);
            }
            float hyp=(float)Math.hypot(half,rise),join=rise/(hyp+half);
            at(CORNERS,tip-half,top,join,1);
            at(CORNERS+1,tip,top-rise,0,hyp/half);
            at(CORNERS+2,tip+half,top,-join,1);
        }
        void tick(float left,float top,float size){
            float k=size/7f;n=6;fanX=left+2.93f*k;fanY=top+5.25f*k;
            for(int i=0;i<6;i++)at(i,left+TICK_X[i]*k,top+TICK_Y[i]*k,TICK_IX[i],TICK_IY[i]);
        }
        void vertex(GuiMesh m,int i,float d,int color){m.vertex(x[i]+d*ix[i],y[i]+d*iy[i],color);}
        void ring(GuiMesh m,float outer,int oc,float inner,int ic){
            for(int i=0;i<n;i++){
                int j=(i+1)%n;
                vertex(m,i,outer,oc);vertex(m,i,inner,ic);vertex(m,j,inner,ic);vertex(m,j,outer,oc);
            }
        }
        void fill(GuiMesh m,float d,int color){
            for(int i=0;i<n;i++){
                m.vertex(fanX,fanY,color);vertex(m,(i+1)%n,d,color);vertex(m,i,d,color);vertex(m,i,d,color);
            }
        }
    }
    private static float halfFeather(GuiGraphicsExtractor g){
        float scale=(float)Minecraft.getInstance().getWindow().getGuiScale()*Math.abs(g.pose().m00());
        return .5f/Math.max(1f,scale);
    }
    static void panel(GuiGraphicsExtractor g,int x,int y,int w,int h,float pointer,int face,int edge){
        if(UiEditBridge.observing()){
            UiEditBridge.paintBox(g,"panel",x,y,w,h,()->surface(g,x,y,w,h,pointer,face,edge)); return;
        }
        surface(g,x,y,w,h,pointer,face,edge);
    }
    private static void surface(GuiGraphicsExtractor g,int x,int y,int w,int h,float pointer,int face,int edge){
        var c=BUFFER.get();c.sheet(x,y,w,h,pointer);
        float f=halfFeather(g);
        var mesh=GuiMesh.colored(g,c.n*16);
        c.ring(mesh,-f,edge&0xffffff,f,edge);
        c.ring(mesh,f,edge,1-f,edge);
        c.ring(mesh,1-f,edge,1+f,face);
        c.fill(mesh,1+f,face);mesh.draw();
    }
    static void check(GuiGraphicsExtractor g,float x,float y,float size,int ink){
        var c=BUFFER.get();c.tick(x,y,size);
        float f=Math.min(halfFeather(g),size*.065f);
        var mesh=GuiMesh.colored(g,c.n*8);
        c.ring(mesh,-f,ink&0xffffff,f,ink);
        c.fill(mesh,f,ink);mesh.draw();
    }
}
