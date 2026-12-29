package com.sss.cryptoeconomy;

/** Pixel scroll target and rendered position. Wheel easing never changes click coordinates independently. */
final class GuideScrollMotion {
    private double position,target;
    private long frame;

    int jump(int value,int max){
        position=target=clamp(value,max);
        frame=0;
        return (int)position;
    }
    void wheel(int delta,int max,long now){
        target=clamp(target,max);
        if(position==target)frame=now;
        target=clamp(target+delta,max);
    }
    int step(int max,long now){
        position=clamp(position,max);target=clamp(target,max);
        if(frame==0)frame=now;
        long elapsed=Math.max(0,now-frame);frame=now;
        if(position!=target){
            position+=(target-position)*-Math.expm1(-elapsed/46_000_000.0);
            if(Math.abs(position-target)<.5)position=target;
        }
        return (int)Math.round(position);
    }
    private static double clamp(double value,int max){return Math.max(0,Math.min(value,Math.max(0,max)));}
}
