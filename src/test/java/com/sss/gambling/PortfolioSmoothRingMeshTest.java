package com.sss.gambling;

import com.mojang.blaze3d.vertex.*;
import java.util.List;
import org.joml.Matrix4f;

/** Inspect actual POSITION_COLOR vertices of the shared Upgrader mesh, without OpenGL or a game window. */
public final class PortfolioSmoothRingMeshTest {
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    private static void close(double a,double b,String message){check(Math.abs(a-b)<.0001,message+": "+a+" != "+b);}
    public static void main(String[] args)throws Exception {
        var ctor=GamblingMesh.class.getDeclaredConstructor(BufferBuilder.class,Matrix4f.class);ctor.setAccessible(true);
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
            {
                var builder=new BufferBuilder(16384);
                builder.begin(VertexFormat.Mode.TRIANGLES,DefaultVertexFormat.POSITION_COLOR);
                var mesh=ctor.newInstance(builder,new Matrix4f());mesh.smoothRing(50,40,band,slices);
                var data=builder.end();
                try {
                    var vertices=data.vertexBuffer();int stride=DefaultVertexFormat.POSITION_COLOR.getVertexSize();
                    int count=data.drawState().vertexCount();
                    int expected=0,clear=0,solid=0;
                    for(var slice:slices)if(slice.span()>0)expected+=Math.max(1,(int)Math.ceil(band.segments()*slice.span()))*18;
                    check(count==expected,"expected three quads per angular step");
                    for(int i=0;i<count;i++){
                        int pos=i*stride;double x=vertices.getFloat(pos),y=vertices.getFloat(pos+4);
                        int alpha=Byte.toUnsignedInt(vertices.get(pos+15));double distance=Math.hypot(x-50,y-40);
                        if(alpha==0){clear++;check(Math.abs(distance-(band.inner()-band.feather()))<.0001||Math.abs(distance-(band.outer()+band.feather()))<.0001,"transparent radial edge only");}
                        else {solid++;check(alpha==255,"solid mesh vertex");check(Math.abs(distance-band.inner())<.0001||Math.abs(distance-band.outer())<.0001,"solid ring radii");}
                        int rgb=Byte.toUnsignedInt(vertices.get(pos+12))<<16|Byte.toUnsignedInt(vertices.get(pos+13))<<8|Byte.toUnsignedInt(vertices.get(pos+14));
                        check(slices.stream().anyMatch(slice->slice.span()>0&&slice.color()==rgb),"no invented color or omitted alpha");
                    }
                    check(clear>0&&solid>0,"feather on both radial edges");
                } finally {data.release();}
            }
            checked++;
        }
        System.out.println("Actual Upgrader-shared mesh: "+checked+" radius/scale/segment combinations; exact centered radii, full/partial/tiny sectors and feather vertices.");
    }
}
