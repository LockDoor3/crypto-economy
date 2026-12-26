package com.sss.cryptoeconomy;

final class MiningPayoutLayout {
    // Corner radius of the outer ends only, not the tall six-pixel button shape.
    static final int ROW_CORNER=4;
    static int visibleRows(int entries,int offset){return Math.min(9,Math.max(0,entries-offset));}
    static int rowCornerRadius(int row,int count,boolean top){
        return row>=0&&row<count&&(top?row==0:row==count-1)?ROW_CORNER:0;
    }
    private MiningPayoutLayout(){}
}
