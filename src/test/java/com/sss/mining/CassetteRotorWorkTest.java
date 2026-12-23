package com.sss.mining;

/** Compare the old per-blade rotation with the prebuilt mesh throughout the rotor cycle. */
public final class CassetteRotorWorkTest {
    public static void main(String[] args){
        float[] base={.10f,-.21f,1.37f,-.43f,1.23f,.22f,.13f,.29f};
        int checked=0;
        for(int deg=0;deg<360;deg++){
            double a=Math.toRadians(deg),c=Math.cos(a),s=Math.sin(a);
            for(int i=0;i<5;i++){
                double b=Math.toRadians(deg+72*i);
                for(int j=0;j<8;j+=2){
                    int k=8*i+j;float x=GpuRotorShape.CASSETTE[k],y=GpuRotorShape.CASSETTE[k+1];
                    double ex=Math.cos(b)*base[j]-Math.sin(b)*base[j+1];
                    double ey=Math.sin(b)*base[j]+Math.cos(b)*base[j+1];
                    if(Math.abs(x*c-y*s-ex)>2e-6||Math.abs(x*s+y*c-ey)>2e-6)
                        throw new AssertionError("vertex "+deg+":"+i+":"+j);
                    checked++;
                }
            }
        }
        System.out.println("Cassette geometry preserved for "+checked+" rotor vertices.");
    }
}
