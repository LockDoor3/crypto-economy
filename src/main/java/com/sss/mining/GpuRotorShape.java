package com.sss.mining;

/** Identical five-blade contour for installed and loose GPUs. */
final class GpuRotorShape {
    static final float[] BLADES=create(new float[]{.47f,-.21f,1.77f,-.88f,2.14f,.02f,.60f,.30f});
    // Fixed five-spoke cassette geometry. Only the continuous rotor angle varies per frame.
    static final float[] CASSETTE=create(new float[]{.10f,-.21f,1.37f,-.43f,1.23f,.22f,.13f,.29f});
    private GpuRotorShape(){}
    private static float[] create(float[] blade){
        float[] result=new float[40];
        for(int i=0;i<5;i++){
            double angle=i*Math.PI*2/5,cs=Math.cos(angle),sn=Math.sin(angle);
            for(int j=0;j<8;j+=2){
                result[8*i+j]=(float)(blade[j]*cs-blade[j+1]*sn);
                result[8*i+j+1]=(float)(blade[j]*sn+blade[j+1]*cs);
            }
        }
        return result;
    }
}
