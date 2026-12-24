package com.sss.cryptoeconomy.realty;

import java.util.ArrayList;

/** Verifies the exact glow vertices emitted by both real speed-card rendering paths. */
public final class RealtySpeedGlowTest {
    private record Vertex(float x,float y,int ink){}
    static void check(boolean yes,String why){if(!yes)throw new AssertionError(why);}
    static ArrayList<Vertex> geometry(RealtySpeedLayout.Card v,boolean selected,float hover){
        var points=new ArrayList<Vertex>();
        RealtySpeedGlow.visit(v,selected,hover,0xff784dbd,(ax,ay,ai,bx,by,bi,cx,cy,ci,dx,dy,di)->{
            points.add(new Vertex(ax,ay,ai));points.add(new Vertex(bx,by,bi));
            points.add(new Vertex(cx,cy,ci));points.add(new Vertex(dx,dy,di));
        });
        return points;
    }
    static int peak(ArrayList<Vertex> vertices){return vertices.stream().mapToInt(v->v.ink()>>>24).max().orElse(0);}
    public static void main(String[] args){
        for(var size:new int[][]{{112,78},{66,30},{30,29},{28,15},{16,11}}){
            var v=new RealtySpeedLayout.Card(13,17,size[0],size[1]);
            var vertices=geometry(v,false,1);
            check(vertices.size()==288,"two bounded strips");
            float r=RealtySpeedGlow.radius(v.width(),v.height());
            for(var p:vertices){
                // Clamp to the central rounded rectangle. Every halo vertex must stay inside
                // the one-pixel inset rounded contour, including the corner arc.
                float centerX=Math.max(v.x()+r,Math.min(v.right()-r,p.x()));
                float centerY=Math.max(v.y()+r,Math.min(v.bottom()-r,p.y()));
                check(Math.hypot(centerX-p.x(),centerY-p.y())<=r-1+.001,"vertex leaked into rounded corner");
                check(p.x()>=v.x()+1&&p.x()<=v.right()-1&&p.y()>=v.y()+1&&p.y()<=v.bottom()-1,"vertex leaked beyond inset");
                check((p.ink()&0xffffff)==0x784dbd,"theme accent preserved");
            }
            check(vertices.stream().anyMatch(p->(p.ink()>>>24)==0),"transparent feather");
            check(peak(vertices)==52,"hover opacity preserved");
            check(peak(geometry(v,true,0))>0&&peak(geometry(v,true,0))<52,"subtle selected halo");
            check(geometry(v,false,0).isEmpty(),"no unselected idle overhead");
            check(peak(geometry(v,true,1))==52,"selected plus hover does not double opacity");
        }
        check(geometry(new RealtySpeedLayout.Card(0,0,10,20),true,1).isEmpty(),"compact minimum");
        for(int w:new int[]{240,320,480,640,1024})for(int h:new int[]{150,200,300,480}){
            var layout=RealtySpeedLayout.of(w,h);
            for(int index=0;index<5;index++){
                var preview=RealtySpeedLayout.preview(layout.option(index),3);
                for(var p:geometry(preview,true,.5f))
                    check(p.x()>=preview.x()+1&&p.x()<=preview.right()-1&&p.y()>=preview.y()+1&&p.y()<=preview.bottom()-1,"actual layout containment");
            }
        }
        System.out.println("PASS: curved theme-colored inner glow, bounded selected/hover, all responsive speed-card sizes.");
    }
}