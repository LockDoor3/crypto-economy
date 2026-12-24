package com.sss.cryptoeconomy.client;

public final class CloseGlyphGeometryTest {
    private static int checks;
    private static void check(boolean yes,String reason) { checks++;if(!yes)throw new AssertionError(reason); }
    private static boolean eq(float a,float b) { return Math.abs(a-b)<.0001f; }

    private static boolean inside(CloseGlyphGeometry.Glyph glyph,CloseGlyphGeometry.Point p) {
        boolean result=false;
        for(int i=0,j=11;i<12;j=i++) {
            var a=glyph.vertex(i,true);var b=glyph.vertex(j,true);
            if((a.y()>p.y())!=(b.y()>p.y())&&p.x()<(b.x()-a.x())*(p.y()-a.y())/(b.y()-a.y())+a.x())result=!result;
        }
        return result;
    }

    public static void main(String[] args) {
        // Header, possible drops, lottery/slots modal, even and odd widths/heights, tiny layouts.
        for(int w:new int[]{6,7,12,16,17,18,19,20,25})for(int h:new int[]{6,7,13,16,17,18,19,20})
            for(int d:new int[]{0,1,3})if(d<h)for(float travel:new float[]{0,d*.25f,d*.5f,Math.max(0,d-.5f),d}) {
                int x=-11,y=37;
                var glyph=CloseGlyphGeometry.at(x,y,w,h,d,travel);
                check(eq(glyph.centerX(),x+w*.5f),"exact horizontal face midpoint");
                check(eq(glyph.centerY(),y+travel+(h-d)*.5f),"exact visible face midpoint");
                check(eq(glyph.radius(),CloseGlyphGeometry.at(x,y,w,h,d,0).radius()),"no press-induced resize");
                if(!glyph.visible())continue;
                for(int i=0;i<12;i++) {
                    var outer=glyph.vertex(i,true);var inner=glyph.vertex(i,false);
                    var opposite=glyph.vertex((i+6)%12,true);
                    check(eq(outer.x()+opposite.x(),2*glyph.centerX())&&eq(outer.y()+opposite.y(),2*glyph.centerY()),"outer contour centrally symmetric");
                    check(outer.x()>=x+2-.0001&&outer.x()<=x+w-2+.0001&&outer.y()>=y+travel+2-.0001&&outer.y()<=y+travel+h-d-2+.0001,"keeps face margin even during press");
                    check(inside(glyph,inner),"coverage interior is enclosed by the feather contour");
                }
            }
        var main=CloseGlyphGeometry.at(0,0,19,18,3,0);
        var drops=CloseGlyphGeometry.at(0,0,17,16,3,0);
        var pressed=CloseGlyphGeometry.at(0,0,19,18,3,2.5f);
        check(eq(main.radius(),drops.radius()),"same glyph size across regular header and possible drops");
        check(eq(main.centerX(),9.5f)&&eq(main.centerY(),7.5f),"odd center is not rounded");
        check(eq(pressed.centerY()-main.centerY(),2.5f),"glyph follows actual fractional pressed face offset");
        check(!CloseGlyphGeometry.at(0,0,4,4,3,0).visible(),"no out-of-bounds glyph for tiny face");
        System.out.println("CloseGlyphGeometryTest PASS: "+checks+" checks; symmetric X, actual face midpoint, depths/press and odd sizes.");
    }
}
