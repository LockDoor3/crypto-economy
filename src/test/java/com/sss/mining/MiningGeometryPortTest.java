package com.sss.mining;

import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.client.model.quad.BakedColors;
import net.neoforged.neoforge.client.model.quad.BakedNormals;
import org.joml.Vector3f;

/** Exercises actual native 26.3 model transforms. No texture atlas, GL, or game world needed. */
public final class MiningGeometryPortTest {
    private static void near(float v,float expected){if(Math.abs(v-expected)>.00001f)throw new AssertionError(v+" != "+expected);}
    private static float turnX(float x,float z,int turn){return switch(turn){case 1->z;case 2->-x;case 3->-z;default->x;};}
    private static float turnZ(float x,float z,int turn){return switch(turn){case 1->-x;case 2->-z;case 3->x;default->z;};}
    public static void main(String[] args){
        var mat=new BakedQuad.MaterialInfo(null,null,null,null,null,-1,Direction.SOUTH,0,false);
        var base=new BakedQuad(new Vector3f(.125f,.25f,.625f),new Vector3f(.75f,.25f,.625f),new Vector3f(.75f,.625f,.625f),new Vector3f(.125f,.625f,.625f),1L,2L,3L,4L,Direction.SOUTH,mat,BakedNormals.of(BakedNormals.pack(0,0,1)),BakedColors.of(0xffc3c3c3,0xffeeeeee,0xffeeeeee,0xffc3c3c3));
        int checks=0;
        for(Direction facing:Direction.Plane.HORIZONTAL){
            for(int slot=0;slot<6;slot++){
                var out=RackBakedModel.place(base,facing,slot);int rackTurn=(-(int)(facing.toYRot()/90))&3,cardTurn=(rackTurn+1)&3;
                for(int v=0;v<4;v++){var p=base.position(v);var q=out.position(v);float rx=p.z()-.5f+(slot%3-1)*5/16f,rz=-(p.x()-.5f)+1/16f;
                    near(q.x(),.5f+turnX(rx,rz,rackTurn));near(q.y(),p.y()-.5f+(slot<3?11:4)/16f);near(q.z(),.5f+turnZ(rx,rz,rackTurn));
                    if(out.packedUV(v)!=base.packedUV(v)||out.bakedColors().color(v)!=base.bakedColors().color(v))throw new AssertionError("UV/tints changed");
                    near(BakedNormals.unpackX(out.bakedNormals().normal(v)),turnX(0,1,cardTurn));near(BakedNormals.unpackZ(out.bakedNormals().normal(v)),turnZ(0,1,cardTurn));checks++;
                }
            }
            for(int slot=0;slot<3;slot++){
                var out=ServerCassetteModel.place(base,facing,slot);if(out.direction()!=facing)throw new AssertionError("cassette orientation");
                for(int v=0;v<4;v++){near(out.position(v).y(),base.position(v).y()+(5-5*slot)/16f);if(out.packedUV(v)!=base.packedUV(v))throw new AssertionError("cassette UV changed");checks++;}
            }
        }
        System.out.println("26.3 native rack and cassette positions/normals/UVs preserved: "+checks+" vertex checks.");
    }
}
