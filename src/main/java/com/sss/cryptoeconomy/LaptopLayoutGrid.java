package com.sss.cryptoeconomy;

/** Logical laptop layout pixels, relative to each owning frame (not the screen or animated pose). */
public final class LaptopLayoutGrid {
    public static final int UNIT=4, GAP=UNIT, PAD=2*UNIT;
    private LaptopLayoutGrid() {}
    public static int after(int end){return after(end,GAP);}
    public static int after(int end,int gap){return end+gap;}
    public static int inset(int origin){return origin+PAD;}
    public static int row(int anchor,int row,int height){return anchor+row*(height+GAP);}
    public static int floorToUnit(int value){return Math.max(0,value)/UNIT*UNIT;}
    public static int fitGap(int available,int preferred){return Math.max(0,Math.min(available,preferred));}
}
