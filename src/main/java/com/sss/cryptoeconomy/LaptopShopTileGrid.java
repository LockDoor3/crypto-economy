package com.sss.cryptoeconomy;

/** One catalogue frame anchor drives tile drawing, selection, clipping and the independent scrollbar lane. */
record LaptopShopTileGrid(int x,int y,int width,int tile,int rows,int columns,int gap,int scrollbarX) {
    static final int SCROLLBAR_WIDTH=7, SCROLL_LANE=SCROLLBAR_WIDTH+LaptopLayoutGrid.GAP;
    static final int TARGET_ROWS=4,MAX_TILE=54,MAX_COLUMNS=9;
    static int padding(int available){return LaptopLayoutGrid.fitGap(available-LaptopLayoutGrid.GAP,LaptopLayoutGrid.PAD);}
    static int topGap(int available){return LaptopLayoutGrid.fitGap(available-padding(available),LaptopLayoutGrid.GAP);}
    static LaptopShopTileGrid fit(int frameLeft,int frameTop,int frameRight,int bottom,int padding,int minimum){
        int x=frameLeft+padding,y=frameTop+padding,scrollX=frameRight-padding-SCROLLBAR_WIDTH;
        int width=Math.max(0,scrollX-LaptopLayoutGrid.GAP-x),height=Math.max(0,bottom-y);
        int gap=Math.max(1,LaptopLayoutGrid.fitGap(height-minimum,LaptopLayoutGrid.GAP));
        int rows=width<minimum?0:Math.min(TARGET_ROWS,(height+gap)/(minimum+gap));
        int maxByHeight=rows==0?minimum:(height-(rows-1)*gap)/rows;
        int maxByWidth=Math.max(minimum,(width-2*gap)/3);
        int tile=Math.min(MAX_TILE,Math.min(maxByHeight,maxByWidth));
        int cols=Math.min(MAX_COLUMNS,Math.max(1,(width+gap)/(tile+gap)));
        return new LaptopShopTileGrid(x,y,width,tile,rows,cols,gap,scrollX);
    }
    int tileX(int index){return x+index%columns*(tile+gap);}
    int tileY(int index){return y+index/columns*(tile+gap);}
    int viewportBottom(){return y+Math.max(0,rows*tile+(rows-1)*gap);}
}
