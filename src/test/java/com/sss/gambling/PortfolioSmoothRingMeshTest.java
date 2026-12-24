package com.sss.gambling;

import java.util.List;
import java.util.ArrayList;

/** Inspect actual deferred GUI vertices of the shared Upgrader mesh, without a GPU or a game window. */
public final class PortfolioSmoothRingMeshTest {
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    private static void close(double a,double b,String message){check(Math.abs(a-b)<.0001,message+": "+a+" != "+b);}
    public static void main(String[] args)throws Exception {
        record Vertex(float x,float y,int argb){}
        var groups=List.of(List.of(new GamblingMesh.RingSlice(0,1,0x21ff85)),
                List.of(new GamblingMesh.RingSlice(0,.24,0x21ff85),new GamblingMesh.RingSlice(.24,.76,0xeaab44)),
                List.of(new GamblingMesh.RingSlice(0,.002,0x21ff85),new GamblingMesh.RingSlice(.002,.006,0xeaab44),new GamblingMesh.RingSlice(.008,.392,0xabcdee)),
                List.of(new GamblingMesh.RingSlice(.32,0,0x21ff85),new GamblingMesh.RingSlice(.32,.08,0xeaab44)));
        int checked=0;
        for(int radius:new int[]{8,12,24,44,90})for(double scale:new double[]{.5,1,2,3,4,8})for(var slices:groups){
            var band=GamblingMesh.centeredRingBand(radius*.75,radius,scale);
            close(band.inner()-band.feather()/2,radius*.75,"inner 50% coverage");
            close(band.outer()+band.feather()/2,radius,"outer 50% coverage");
            check(band.inner()<band.outer()&&band.feather()>0,"nondegenerate band");
            check(band.segments()>=120&&band.segments()<=384,"adaptive tessellation bound");
            var vertices=new ArrayList<Vertex>();
            // Same sink invoked by native GuiMesh through GamblingMesh.draw, capturing the
            // exact submitted four-vertex representation of each triangle.
            var mesh=new GamblingMesh((x,y,color)->vertices.add(new Vertex(x,y,color)));
            mesh.smoothRing(50,40,band,slices);
            int expected=0,clear=0,solid=0;
            for(var slice:slices)if(slice.span()>0)expected+=Math.max(1,(int)Math.ceil(band.segments()*slice.span()))*24;
            check(vertices.size()==expected,"expected three quads / six native degenerate quads per angular step");
            for(int i=0;i<vertices.size();i++){
                var vertex=vertices.get(i);
                if(i%4==3)check(vertex.equals(vertices.get(i-1)),"native quad preserves original triangle coverage");
                int alpha=vertex.argb()>>>24;double distance=Math.hypot(vertex.x()-50,vertex.y()-40);
                if(alpha==0){clear++;check(Math.abs(distance-(band.inner()-band.feather()))<.0001||Math.abs(distance-(band.outer()+band.feather()))<.0001,"transparent radial edge only");}
                else {solid++;check(alpha==255,"solid mesh vertex");check(Math.abs(distance-band.inner())<.0001||Math.abs(distance-band.outer())<.0001,"solid ring radii");}
                int rgb=vertex.argb()&0xffffff;
                check(slices.stream().anyMatch(slice->slice.span()>0&&slice.color()==rgb),"no invented color or omitted alpha");
            }
            check(clear>0&&solid>0,"feather on both radial edges");
            checked++;
        }
        System.out.println("Actual Upgrader-shared mesh: "+checked+" radius/scale/segment combinations; exact centered radii, full/partial/tiny sectors and feather vertices.");
    }
}
