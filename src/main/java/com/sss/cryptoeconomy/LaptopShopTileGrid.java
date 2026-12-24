package com.sss.cryptoeconomy;

/** One catalogue frame anchor drives tile drawing, selection, clipping and the independent scrollbar lane. */
record LaptopShopTileGrid(int x,int y,int width,int tile,int rows,int columns,int gap,int scrollbarX) {
    static final int SCROLLBAR_WIDTH=7, SCROLL_LANE=SCROLLBAR_WIDTH+LaptopLayoutGrid.GAP;
    static final int TARGET_ROWS=4,MAX_TILE=56,MAX_COLUMNS=9;
    // At 35px even the raised face fits the normal item icon and its price band comfortably.
    private static final int READABLE_TILE=35;
    static int padding(int available){return LaptopLayoutGrid.fitGap(available-LaptopLayoutGrid.GAP,LaptopLayoutGrid.PAD);}
    static int topGap(int available){return LaptopLayoutGrid.fitGap(available-padding(available),LaptopLayoutGrid.GAP);}

    static LaptopShopTileGrid fit(int frameLeft,int frameTop,int frameRight,int bottom,int padding,int minimum){
        int x=frameLeft+padding,y=frameTop+padding,scrollX=frameRight-padding-SCROLLBAR_WIDTH;
        int width=Math.max(0,scrollX-LaptopLayoutGrid.GAP-x),height=Math.max(0,bottom-y);
        int gap=LaptopLayoutGrid.GAP;
        if(width<minimum||height<minimum)return new LaptopShopTileGrid(x,y,width,minimum,0,1,gap,scrollX);

        // Choose square size/columns from horizontal space first, then fit complete rows.
        // On tall standard screens this remains 9 x 4; a short panel no longer squeezes
        // four rows into tiny icons and leaves half the horizontal lane unused.
        int floor=Math.max(minimum,Math.min(READABLE_TILE,Math.min(width,height)));
        int maxCols=Math.min(MAX_COLUMNS,(width+gap)/(floor+gap));
        int maxSize=Math.min(MAX_TILE,height);
        int bestSlack=Integer.MAX_VALUE;
        for(int cols=1;cols<=maxCols;cols++){
            int size=Math.min(maxSize,(width-(cols-1)*gap)/cols);
            if(size>=floor)bestSlack=Math.min(bestSlack,width-cols*size-(cols-1)*gap);
        }
        int tile=minimum,columns=1,selectedSlack=Integer.MAX_VALUE;
        // Prefer visibly larger cards between near-equal width fits. The normal 8px
        // frame inset is also the maximum extra slack tolerated for that preference.
        for(int cols=1;cols<=maxCols;cols++){
            int size=Math.min(maxSize,(width-(cols-1)*gap)/cols);
            int slack=width-cols*size-(cols-1)*gap;
            if(size<floor||slack>bestSlack+LaptopLayoutGrid.PAD)continue;
            if(size>tile||size==tile&&slack<selectedSlack){tile=size;columns=cols;selectedSlack=slack;}
        }
        int rows=Math.min(TARGET_ROWS,(height+gap)/(tile+gap));
        return new LaptopShopTileGrid(x,y,width,tile,rows,columns,gap,scrollX);
    }

    int horizontalSlack(){return Math.max(0,width-columns*tile-(columns-1)*gap);}
    // Preserve the established equal top/left inset for normal/near-full layouts.
    // Only center the group when an extremely short viewport cannot use its full lane.
    int firstTileX(){int slack=horizontalSlack();return x+(slack>LaptopLayoutGrid.PAD?slack/2:0);}
    int tileX(int index){return firstTileX()+index%columns*(tile+gap);}
    int tileY(int index){return y+index/columns*(tile+gap);}
    int viewportBottom(){return y+Math.max(0,rows*tile+(rows-1)*gap);}

    /** Price and icon share a square face without overlapping even at the compact fallback minimum. */
    record Content(int faceHeight,int priceBand,int iconSize,int iconX,int iconY){
        boolean priceVisible(){return priceBand>0;}
    }
    static Content content(int tile,int depth,int lineHeight){
        int faceHeight=Math.max(0,tile-depth);
        int priceBand=tile<34?lineHeight+1:lineHeight+2;
        if(Math.min(tile-5,faceHeight-priceBand-3)<6)priceBand=0;
        int size=Math.max(1,Math.min(28,Math.min(tile-5,faceHeight-priceBand-(priceBand>0?3:2))));
        return new Content(faceHeight,priceBand,size,(tile-size)/2,Math.max(1,(faceHeight-priceBand-size)/2));
    }
}
