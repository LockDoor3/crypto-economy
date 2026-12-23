package com.sss.gambling;

public final class GamblingArcPathTest {
    public static void main(String[] args){
        int compared=0;
        for(double start:new double[]{-6.1,-.002,0,.26,1,7.4}){
            for(double span:new double[]{.00001,.038,.2,.5,1.0,1.37}){
                for(int n:new int[]{1,3,8,17,100,256}){
                    int[] count={0};
                    GamblingArcPath.walk(start,span,n,(a,b,sinA,cosA,sinB,cosB)->{
                        int i=count[0]++;
                        double first=(double)i/n,last=(double)(i+1)/n;
                        same(a,first);same(b,last);
                        for(double r:new double[]{0,4.5,31,32.2}){
                            same(183.75+r*sinA,183.75+r*Math.sin((start+first*span)*(2*Math.PI)));
                            same(78.25-r*cosA,78.25-r*Math.cos((start+first*span)*(2*Math.PI)));
                            same(183.75+r*sinB,183.75+r*Math.sin((start+last*span)*(2*Math.PI)));
                            same(78.25-r*cosB,78.25-r*Math.cos((start+last*span)*(2*Math.PI)));
                        }
                    });
                    if(count[0]!=n)throw new AssertionError("segment count");
                    compared+=n;
                }
            }
        }
        System.out.println("Arc paths match original positions bit-for-bit across "+compared+" segments.");
    }
    private static void same(double a,double b){
        if(Double.doubleToLongBits(a)!=Double.doubleToLongBits(b))throw new AssertionError(a+" != "+b);
    }
}
