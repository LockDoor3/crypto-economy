package com.sss.gambling;

import java.util.Arrays;

/** Bounded, independent timelines for the silent settings-screen celebration. */
final class AuthorGlowLayers {
    static final int LIMIT=5;
    static final long DURATION=3_000;
    private final long[] starts=new long[LIMIT];

    AuthorGlowLayers(){clear();}
    void clear(){Arrays.fill(starts,-1);}

    int add(long now){
        for(int i=0;i<LIMIT;i++)if(age(i,now)<0){starts[i]=now;return i;}
        return -1;
    }

    long age(int slot,long now){
        long start=starts[slot];
        long age=now-start;
        return start<0||age<0||age>=DURATION?-1:age;
    }

    int count(long now){
        int count=0;
        for(int i=0;i<LIMIT;i++)if(age(i,now)>=0)count++;
        return count;
    }

    int newest(long now){
        int latest=-1;
        for(int i=0;i<LIMIT;i++)if(age(i,now)>=0&&(latest<0||starts[i]>starts[latest]))latest=i;
        return latest;
    }

    float energy(long now){
        float energy=0;
        for(int i=0;i<LIMIT;i++){
            long age=age(i,now);
            if(age>=0)energy+=fade(age);
        }
        return energy;
    }

    static float fade(long age){return ease(age/200f)*ease((DURATION-age)/850f);}
    private static float ease(float t){
        float tail=1-Math.max(0,Math.min(1,t));
        return 1-tail*tail*tail;
    }
}
