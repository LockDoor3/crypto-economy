package com.sss.gambling;

/** Reuse the same angular endpoint between neighbouring segments and all concentric feather bands. */
final class GamblingArcPath {
    private static final double TAU=2*Math.PI;
    @FunctionalInterface interface Segment {
        void emit(double a,double b,double sinA,double cosA,double sinB,double cosB);
    }
    static void walk(double start,double span,int segments,Segment out){
        double a=0, angle=(start+a*span)*TAU;
        double sinA=Math.sin(angle), cosA=Math.cos(angle);
        for(int i=1;i<=segments;i++){
            double b=(double)i/segments;
            angle=(start+b*span)*TAU;
            double sinB=Math.sin(angle),cosB=Math.cos(angle);
            out.emit(a,b,sinA,cosA,sinB,cosB);
            a=b;sinA=sinB;cosA=cosB;
        }
    }
    private GamblingArcPath(){}
}
