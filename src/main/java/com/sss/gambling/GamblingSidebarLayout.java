package com.sss.gambling;

import com.sss.cryptoeconomy.LaptopLayoutGrid;

/** Sidebar buttons are inset from their owning frame, with a bottom-anchored utility group. */
record GamblingSidebarLayout(int x,int y,int width,int height) {
    static final int INSET=LaptopLayoutGrid.GAP, UTILITIES=3, TOP_ROWS=9;
    int gap(){return height<210?LaptopLayoutGrid.GAP/2:LaptopLayoutGrid.GAP;}
    int buttonX(){return x+INSET;}
    int buttonWidth(){return Math.max(1,width-2*INSET);}
    int bottom(){return y+height;}
    int buttonHeight(){return Math.max(1,Math.min(22,(height-2*INSET-(TOP_ROWS+UTILITIES)*gap()-1)/(TOP_ROWS+UTILITIES)));}
    int pitch(){return buttonHeight()+gap();}
    int utilityTop(){return bottom()-INSET-UTILITIES*buttonHeight()-(UTILITIES-1)*gap();}
    int gameY(int row){return y+INSET+row*pitch();}
    int utilityY(int row){return utilityTop()+row*pitch();}
    int dividerY(){return utilityTop()-gap()-1;}
}