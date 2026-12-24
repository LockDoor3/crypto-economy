package com.sss.cryptoeconomy.client;

import java.util.function.IntBinaryOperator;

/** Opt-in marker for native item supersampling in Crypto Economy screens.
 * Only deliberately enlarged model blits use the additional atlas; inventory and overlay
 * icons at their regular size still use the vanilla renderer and sampler. */
public interface ShopIconResolution {
    int MAX_ATLAS_SIDE=2048;
    double ENLARGED=1.0625; // Ignore fractional matrix/animation noise near one GUI slot.
    int MAX_MULTIPLIER=8;

    /** Largest singular value of the linear transform: correct for scale, rotation and shear. */
    static double displayedScale(float xx,float xy,float yx,float yy){
        double a=(double)xx*xx+(double)xy*xy,b=(double)yx*yx+(double)yy*yy,
                c=(double)xx*yx+(double)xy*yy;
        double scale=Math.sqrt(Math.max(0,(a+b+Math.hypot(a-b,2*c))*.5));
        return Double.isFinite(scale)?scale:1;
    }

    /** Discrete quality tiers avoid rebuilding on each animation frame. A little extra
     * raster density allows downsampling real model geometry without filtering its textures. */
    static int desiredMultiplier(double scale){
        if(!Double.isFinite(scale)||scale<=ENLARGED)return 1;
        double want=scale*1.5;
        if(want<=3)return 3;
        if(want<=4)return 4;
        if(want<=6)return 6;
        return MAX_MULTIPLIER;
    }

    record Plan(int slot,int side){
        static final Plan NATIVE=new Plan(0,0);
        public boolean improved(){return slot>0;}
    }

    /** The new color and depth textures together never exceed 32 MiB at 2048 squared.
     * Count only enlarged identities, not the unrelated ordinary inventory/JEI atlas. */
    static Plan choose(int normal,int count,int desired,IntBinaryOperator nativeSide){
        if(normal<=0||count<=0||desired<=1)return Plan.NATIVE;
        for(int multiplier=Math.min(MAX_MULTIPLIER,desired);multiplier>=2;multiplier--){
            long slot=(long)normal*multiplier;
            if(slot>MAX_ATLAS_SIDE)continue;
            long rows=MAX_ATLAS_SIDE/slot,needed=(long)count+count/2L;
            if(rows*rows<needed)continue;
            int side=nativeSide.applyAsInt((int)slot,count);
            if(side<=0||side>MAX_ATLAS_SIDE)continue;
            rows=side/slot;
            if(rows*rows>=needed)return new Plan((int)slot,side);
        }
        return Plan.NATIVE;
    }

    /** Retain the peak tier/identity count while the page is active (including reveal animations).
     * This prevents repeated invalidation due to per-frame scaling and hover/scroll changes. */
    final class Demand {
        private int normal,largest=1,count;
        private Plan plan=Plan.NATIVE;
        public Plan observe(int normalSlot,int identities,int preferred,IntBinaryOperator nativeSide){
            if(normalSlot!=normal){reset();normal=normalSlot;}
            if(identities<=0)return Plan.NATIVE;
            if(preferred>largest||identities>count){
                largest=Math.max(largest,preferred);count=Math.max(count,identities);
                plan=choose(normal,count,largest,nativeSide);
            }
            return plan;
        }
        public void reset(){normal=0;largest=1;count=0;plan=Plan.NATIVE;}
    }

    static boolean smoothModel(boolean blockLight,int slot,int normal,double scale){
        // Near-1:1 or upsampled sprite: keep the original crisp nearest filter.
        return blockLight&&scale>ENLARGED&&slot>=1.25*normal*scale;
    }
}
