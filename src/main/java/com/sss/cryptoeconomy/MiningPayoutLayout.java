package com.sss.cryptoeconomy;

/** Fixed payout table geometry; the rendered rows and tooltip/scroll hitboxes share these boundaries. */
final class MiningPayoutLayout {
    static final int WIDTH=308,HEIGHT=236,PAD=LaptopLayoutGrid.PAD,GAP=LaptopLayoutGrid.GAP;
    static final int ROWS=9,LIST_TOP=40,HEADING_Y=LIST_TOP+GAP;
    // A four-pixel grid pitch leaves room for the original 11px coin and a full 2px above/below it.
    static final int ROW_TOP=56,ROW_HEIGHT=15,ROW_STEP=4*LaptopLayoutGrid.UNIT;
    static final int COIN_SIZE=11,TEXT_HEIGHT=9;
    static final int SCROLL_HEIGHT=ROWS*ROW_STEP-(ROW_STEP-ROW_HEIGHT);
    static final int LIST_BOTTOM=ROW_TOP+SCROLL_HEIGHT+GAP,FOOTER_Y=HEIGHT-PAD-18;
    static int rowY(int row,int shift){return ROW_TOP+row*ROW_STEP-shift;}
    static int iconY(int rowY){return rowY+(ROW_HEIGHT-COIN_SIZE)/2;}
    static int textY(int rowY){return rowY+(ROW_HEIGHT-TEXT_HEIGHT)/2;}
    static final int CARD_WIDTH=(WIDTH-2*PAD-GAP)/2;
    static final int LEFT_CARD=PAD,RIGHT_CARD=LEFT_CARD+CARD_WIDTH+GAP;
    static final int LEFT_ROW=LEFT_CARD+GAP,RIGHT_ROW=RIGHT_CARD+GAP,ROW_WIDTH=CARD_WIDTH-2*GAP;
    static final int HISTORY_RIGHT=WIDTH-PAD-GAP,SCROLL_WIDTH=com.sss.cryptoeconomy.client.EconomyScrollbar.WIDTH,SCROLL_X=HISTORY_RIGHT-SCROLL_WIDTH;
    static int historyRight(boolean scrollbar){return scrollbar?SCROLL_X-GAP:HISTORY_RIGHT;}
    static boolean rowX(int x,int left,int right){return x>=left&&x<right;}
    static int rowIndex(int y){int relative=y-ROW_TOP;return relative>=0&&relative<SCROLL_HEIGHT&&relative%ROW_STEP<ROW_HEIGHT?relative/ROW_STEP:-1;}
    // Corner radius of the outer ends only, not the tall six-pixel button shape.
    static final int ROW_CORNER=4;
    static int visibleRows(int entries,int offset){return Math.min(ROWS,Math.max(0,entries-offset));}
    static int rowCornerRadius(int row,int count,boolean top){
        return row>=0&&row<count&&(top?row==0:row==count-1)?ROW_CORNER:0;
    }
    private MiningPayoutLayout(){}
}
