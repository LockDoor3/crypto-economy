package com.sss.cryptoeconomy;

import net.minecraft.util.Mth;

/** Fixed geometry; nearby keyboards with the same world phase share one exact color evaluation. */
final class LaptopKeyboardStrips {
    record Key(float left,float right,float nearKey,float outer,float hueX,float hueZ){}
    private static final Key[] KEYS=create();
    private final int[] colors=new int[KEYS.length];
    private float lastPhase=Float.NaN;

    private static Key[] create(){
        float[] rowX={2.38f,2.62f,2.25f},rowZ={8.05f,9.08f,10.11f};
        float[] frontX={2.28f,3.77f,4.92f,10.32f,11.45f,12.59f};
        float[] frontWidth={1.25f,.92f,5.16f,.90f,.90f,1.12f};
        var keys=new Key[36];
        int i=0;
        for(int r=0;r<3;r++)for(int c=0;c<10;c++)keys[i++]=key(rowX[r]+1.10f*c,rowZ[r],.86f);
        for(int c=0;c<frontX.length;c++)keys[i++]=key(frontX[c],6.99f,frontWidth[c]);
        return keys;
    }
    private static Key key(float x,float z,float width){
        return new Key((x+.065f)/16,(x+width-.065f)/16,(z+.012f)/16,(z-.26f)/16,
                (x+width/2)*.050f,(z-6.99f)*.055f);
    }
    int size(){return KEYS.length;}
    Key key(int index){return KEYS[index];}
    int rgb(int index){return colors[index];}
    boolean update(float phase){
        if(phase==lastPhase)return false;
        for(int i=0;i<KEYS.length;i++){
            Key k=KEYS[i];
            colors[i]=Mth.hsvToRgb((phase+k.hueX+k.hueZ)%1f,.78f,1f);
        }
        lastPhase=phase;
        return true;
    }
}
