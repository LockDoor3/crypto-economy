package com.sss.cryptoeconomy;

/** Fixed payout table geometry; the rendered rows and tooltip/scroll hitboxes share these boundaries. */
final class MiningPayoutLayout {
    static final int WIDTH=308,HEIGHT=218,PAD=LaptopLayoutGrid.PAD,GAP=LaptopLayoutGrid.GAP;
    static final int ROWS=9,LIST_TOP=40,LIST_BOTTOM=185,HEADING_Y=LIST_TOP+GAP;
    static final int ROW_TOP=57,ROW_HEIGHT=12,ROW_STEP=ROW_HEIGHT+GAP/2,FIRST_TEXT_Y=ROW_TOP+2;
    static final int CARD_WIDTH=(WIDTH-2*PAD-GAP)/2;
    static final int LEFT_CARD=PAD,RIGHT_CARD=LEFT_CARD+CARD_WIDTH+GAP;
    static final int LEFT_ROW=LEFT_CARD+GAP,RIGHT_ROW=RIGHT_CARD+GAP,ROW_WIDTH=CARD_WIDTH-2*GAP;
    static final int HISTORY_RIGHT=WIDTH-PAD-GAP,SCROLL_WIDTH=com.sss.cryptoeconomy.client.EconomyScrollbar.WIDTH,SCROLL_X=HISTORY_RIGHT-SCROLL_WIDTH;
    static final int SCROLL_HEIGHT=ROWS*ROW_STEP-(ROW_STEP-ROW_HEIGHT),FOOTER_Y=HEIGHT-PAD-18;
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
