package com.sss.cryptoeconomy;

final class MiningPayoutLayout {
    static final int WIDTH=308,HEIGHT=236,ROWS=9,PAD=LaptopLayoutGrid.PAD,GAP=LaptopLayoutGrid.GAP;
    static final int LIST_TOP=40,ROW_TOP=56,ROW_FACE_HEIGHT=15,ROW_STEP=4*LaptopLayoutGrid.UNIT;
    static final int COIN_SIZE=11,TEXT_HEIGHT=9,SCROLL_HEIGHT=ROWS*ROW_STEP-(ROW_STEP-ROW_FACE_HEIGHT);
    static final int LIST_BOTTOM=ROW_TOP+SCROLL_HEIGHT+GAP,FOOTER_Y=HEIGHT-PAD-18,HEADING_Y=LIST_TOP+GAP;
    static int rowY(int row,int shift){return ROW_TOP+row*ROW_STEP-shift;}
    static int iconY(int rowY){return rowY+(ROW_FACE_HEIGHT-COIN_SIZE)/2;}
    static int textY(int rowY){return rowY+(ROW_FACE_HEIGHT-TEXT_HEIGHT)/2;}
    // Corner radius of the outer ends only, not the tall six-pixel button shape.
    static final int ROW_CORNER=4;
    static int visibleRows(int entries,int offset){return Math.min(9,Math.max(0,entries-offset));}
    static int rowCornerRadius(int row,int count,boolean top){
        return row>=0&&row<count&&(top?row==0:row==count-1)?ROW_CORNER:0;
    }
    private MiningPayoutLayout(){}
}
