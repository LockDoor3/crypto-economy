package com.sss.mining;

/** Every mining rig trades additional power for the same speed gain above the first 64 cards. */
final class MiningSpeedTiers {
    private static final int NORMAL=64, ORANGE=80, RED=96;
    private MiningSpeedTiers(){}

    static int powerPercent(int installed,int rate){
        int n=Math.max(0,Math.min(RED+32,installed));
        return 100+Math.min(n,NORMAL)*rate
                +Math.max(0,Math.min(n,ORANGE)-NORMAL)*5
                +Math.max(0,n-ORANGE)*10;
    }

    static int effectColor(int installed){
        return installed<=NORMAL?0:installed<=ORANGE?0xffa34d:0xff5961;
    }
}
