package com.sss.cryptoeconomy;

/** Logical laptop GUI pixels, relative to each panel's own anchor (not the screen or animation). */
public final class LaptopLayoutGrid {
    public static final int UNIT=4, GAP=4, PAD=8;
    private LaptopLayoutGrid() {}
    public static int after(int end){return after(end,GAP);}
    public static int after(int end,int gap){return end+gap;}
    public static int inset(int origin){return origin+PAD;}
    public static int row(int anchor,int row,int height){return anchor+row*(height+GAP);}
    public static int floorToUnit(int value){return Math.max(0,value)/UNIT*UNIT;}
    public static int fitGap(int available,int preferred){return Math.max(0,Math.min(available,preferred));}

    /** Square inventory tiles keep a dedicated scrollbar lane, and anchor their first tile at the frame inset. */
    public record TileGrid(int columns,int rows,int cell,int gap) {
        public int step(){return cell+gap;}
        public int span(){return columns*step()-gap;}
        public int height(){return rows==0?0:rows*step()-gap;}
    }
    public static TileGrid fitTiles(int width,int height,int minimum,int maximum,int targetRows,int maxColumns,boolean compact){
        int gap=compact?Math.max(1,GAP/2):GAP;
        int rows=Math.max(0,Math.min(targetRows,(Math.max(0,height)+gap)/(minimum+gap)));
        int byHeight=rows==0?minimum:(height-(rows-1)*gap)/rows;
        int byWidth=Math.max(minimum,(width-2*gap)/3);
        int raw=Math.min(maximum,Math.min(byHeight,byWidth));
        int cell=Math.max(minimum,floorToUnit(raw));
        int columns=Math.max(1,Math.min(maxColumns,(Math.max(0,width)+gap)/(cell+gap)));
        return new TileGrid(columns,rows,cell,gap);
    }
}