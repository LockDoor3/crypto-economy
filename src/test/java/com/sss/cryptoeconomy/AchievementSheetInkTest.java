package com.sss.cryptoeconomy;

/** Test the exact native mesh contours without requiring a graphics context or an open world. */
public final class AchievementSheetInkTest {
    private static int checked;
    private static void check(boolean yes,String message){checked++;if(!yes)throw new AssertionError(message);}
    private static void visibleFan(AchievementSheetInk.Contour c,float d){
        for(int i=0;i<c.n;i++){
            int j=(i+1)%c.n;
            float ax=c.x[i]+d*c.ix[i],ay=c.y[i]+d*c.iy[i],bx=c.x[j]+d*c.ix[j],by=c.y[j]+d*c.iy[j];
            float cross=(bx-ax)*(c.fanY-ay)-(by-ay)*(c.fanX-ax);
            check(cross>=-.001f,"inverted/overlapping triangle at "+i+" inset "+d);
        }
    }
    public static void main(String[] args){
        var c=new AchievementSheetInk.Contour();
        for(int w:new int[]{48,120,168,240,416,420})for(int h:new int[]{34,48,70,86})
            for(float position=16;position<=w-16;position+=.5f){
                c.sheet(10,40,w,h,10+position);
                check(c.n==39&&c.x[37]==10+position&&c.y[37]==36,"pointer is not on the card center");
                check(c.x[36]>=19&&c.x[38]<=10+w-9,"shoulder enters rounded corner");
                for(float inset:new float[]{-.5f,.5f,1f,1.5f})visibleFan(c,inset);
            }
        for(int size:new int[]{5,7,8})for(int scale=1;scale<=8;scale++){
            c.tick(0,0,size);float f=Math.min(.5f/scale,size*.065f);
            visibleFan(c,-f);visibleFan(c,f);
            for(int i=0;i<c.n;i++)check(c.x[i]>=0&&c.x[i]<=size&&c.y[i]>=0&&c.y[i]<=size,"mark not in reserved status slot");
        }
        System.out.println("Achievement continuous sheet/checkmark: "+checked+" contour checks passed");
    }
}
