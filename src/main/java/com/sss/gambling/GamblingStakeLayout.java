package com.sss.gambling;

import com.sss.cryptoeconomy.LaptopLayoutGrid;

/** Stable geometry of the common stake column relative to the owning game frame. */
record GamblingStakeLayout(int windowTop,int windowHeight) {
    static final int PANEL_TOP=58, FIELD_HEIGHT=4*LaptopLayoutGrid.UNIT, QUICK_HEIGHT=4*LaptopLayoutGrid.UNIT;
    static final int SLIDER_HEIGHT=18, DIFFICULTY_HEIGHT=19, SLOT_ROW_HEIGHT=16;
    int gap(){return windowHeight<240?LaptopLayoutGrid.GAP/2:LaptopLayoutGrid.GAP;}
    int fieldY(){return windowTop+PANEL_TOP+4*LaptopLayoutGrid.UNIT;}
    int fieldCaptionY(int lineHeight){return fieldY()-LaptopLayoutGrid.GAP-lineHeight;}
    int quickY(){return LaptopLayoutGrid.after(fieldY()+FIELD_HEIGHT);}
    int nextY(){return LaptopLayoutGrid.after(quickY()+QUICK_HEIGHT,gap());}
    int nextCaptionY(){return nextY()+gap();}
    int casesDifficultyY(int lineHeight){return LaptopLayoutGrid.after(nextCaptionY()+lineHeight,gap());}
    int difficultyY(){return LaptopLayoutGrid.after(nextY()+SLIDER_HEIGHT,gap());}
    int slotsPaytableY(){return LaptopLayoutGrid.after(nextY()+SLOT_ROW_HEIGHT,gap());}
    int lotteryTypeHeight(){return windowHeight<240?28:36;}
    int lotteryPaytableY(){return LaptopLayoutGrid.after(nextY()+lotteryTypeHeight(),gap());}
    int actionY(){return windowTop+windowHeight-14-6-24;}
    int slotsProgressY(){return Math.min(windowTop+156,actionY()-32-gap());}
    int minePayoutY(){return LaptopLayoutGrid.after(nextY()+SLIDER_HEIGHT,gap());}
    int mineRandomY(){return actionY()-22-LaptopLayoutGrid.GAP;}
    private static final int UPGRADER_COMPACT_HEIGHT = 246;

    record UpgraderShortcuts(int targetTitleY, int targetTitleHeight, int targetY, int targetHeight,
                                     int limitY, int limitHeight, int chanceTitleY, int chanceY,
                                     int multiplierTitleY, int multiplierY, int rowHeight, int titleHeight) {}

    UpgraderShortcuts upgrader() {
        boolean compact = windowHeight < UPGRADER_COMPACT_HEIGHT;
        int targetTitleY = nextCaptionY();
        int targetTitleHeight = compact ? 7 : 9;
        int targetY = LaptopLayoutGrid.after(targetTitleY + targetTitleHeight,compact?1:LaptopLayoutGrid.GAP),targetHeight=16;
        int limitY = LaptopLayoutGrid.after(targetY+targetHeight,gap());
        int room = actionY() - gap() - limitY;
        int limitGap = compact ? 2 : LaptopLayoutGrid.GAP, sectionGap = compact ? room >= 48 ? 2 : 1 : LaptopLayoutGrid.GAP;
        int title = room >= 65 ? 9 : room >= 52 ? 7 : 6, titleGap = room >= 54 ? 1 : 0;
        int minimumLimit = compact ? 9 : 10;
        int preferredLimit = compact ? 15 : windowHeight < 266 ? 20 : 26;
        int preferredRow = room >= 75 ? 18 : room >= 64 ? 15 : room >= 54 ? 12 : 9;
        int row = Math.min(preferredRow, (room - limitGap - sectionGap - minimumLimit) / 2 - title - titleGap);
        int limitHeight = Math.min(preferredLimit, room - 2 * (row + title + titleGap) - sectionGap - limitGap);
        int chanceTitleY = limitY + limitHeight + limitGap, chanceY = chanceTitleY + title + titleGap;
        int multiplierTitleY = chanceY + row + sectionGap, multiplierY = multiplierTitleY + title + titleGap;
        return new UpgraderShortcuts(targetTitleY, targetTitleHeight, targetY, targetHeight, limitY, limitHeight,
                chanceTitleY, chanceY, multiplierTitleY, multiplierY, row, title);
    }

}
