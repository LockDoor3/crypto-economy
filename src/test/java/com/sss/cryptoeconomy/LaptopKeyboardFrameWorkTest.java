package com.sss.cryptoeconomy;

import net.minecraft.util.Mth;

/** Compare the prior per-laptop strip calculation at every sampled tick, with 16 visible laptops. */
public final class LaptopKeyboardFrameWorkTest {
    public static void main(String[] args){
        var cache=new LaptopKeyboardStrips();
        float[] rowX={2.38f,2.62f,2.25f},rowZ={8.05f,9.08f,10.11f};
        float[] frontX={2.28f,3.77f,4.92f,10.32f,11.45f,12.59f},frontWidth={1.25f,.92f,5.16f,.90f,.90f,1.12f};
        if(cache.size()!=36)throw new AssertionError("strip count");
        int palettes=0;
        for(int tick=0;tick<160;tick++)for(int sub=0;sub<8;sub++){
            float phase=(tick+sub/8f)/160f;
            for(int laptop=0;laptop<16;laptop++)if(cache.update(phase))palettes++;
            for(int i=0;i<36;i++){
                float x=i<30?rowX[i/10]+1.10f*(i%10):frontX[i-30],z=i<30?rowZ[i/10]:6.99f;
                float w=i<30?.86f:frontWidth[i-30];var key=cache.key(i);
                if(key.left()!=(x+.065f)/16||key.right()!=(x+w-.065f)/16||
                        key.nearKey()!=(z+.012f)/16||key.outer()!=(z-.26f)/16||
                        cache.rgb(i)!=Mth.hsvToRgb((phase+(x+w/2)*.050f+(z-6.99f)*.055f)%1f,.78f,1f))
                    throw new AssertionError("RGB/geometry mismatch "+i+" at "+phase);
            }
        }
        if(palettes!=1280)throw new AssertionError("unexpected palette computations: "+palettes);
        System.out.println("36 keys, 1280 phases, 16 laptops: 1280 rather than 20480 palettes, no color/geometry changes.");
    }
}
