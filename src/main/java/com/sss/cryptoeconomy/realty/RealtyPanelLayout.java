package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.LaptopLayoutGrid;

/** Geometry shared by rendering and click targets. Measured in Minecraft GUI pixels. */
record RealtyPanelLayout(int height, int moveTop, int moveHeight, int moveGap,
                         int actionsTop, int buttonHeight, int gap, int diagnosticHeight, boolean compact, int cardHeight) {
    static final int MIN_GUI_HEIGHT=190;
    static final int CAMERA_HINT_TOP=5;
    static final int TITLE_Y=5;
    static final int CONTENT_INSET=LaptopLayoutGrid.PAD, CARD_GAP=LaptopLayoutGrid.GAP/2; // Information cards are intentionally dense.
    private static final int CARD_TOP=16, FRAME_GAP=2;
    private static final int MOVE_WIDTH=22, MOVE_X_GAP=LaptopLayoutGrid.GAP;

    record Card(int x,int y,int width,int height) {
        boolean contains(int mx,int my){return mx>=x&&mx<x+width&&my>=y&&my<y+height;}
    }

    Card infoCard(int left,int top,int width,int index){
        if(index<0||index>=6)throw new IllegalArgumentException("Invalid placement card");
        int x=left+CONTENT_INSET, available=width-2*CONTENT_INSET;
        int y=top+CARD_TOP+Math.min(index,4)*(cardHeight+CARD_GAP);
        if(index<4)return new Card(x,y,available,cardHeight);
        int pair=available-CARD_GAP, half=pair/2;
        return index==4?new Card(x,y,half,cardHeight)
                :new Card(x+half+CARD_GAP,y,pair-half,cardHeight);
    }

    Card moveCell(int left,int top,int width,int index){
        int columns=compact?5:3,row=index/columns,column=index%columns;
        int rowLength=Math.min(columns,9-row*columns);
        int span=rowLength*MOVE_WIDTH+(rowLength-1)*MOVE_X_GAP;
        return new Card(left+(width-span)/2+column*(MOVE_WIDTH+MOVE_X_GAP),
                top+moveTop+row*(moveHeight+moveGap),MOVE_WIDTH,moveHeight);
    }
    private static final int PANEL_TOP_INSET=15, PANEL_BOTTOM_INSET=3, DIAGNOSTIC_HEIGHT=12;

    static RealtyPanelLayout forHeight(int screenHeight){
        if(screenHeight<MIN_GUI_HEIGHT)throw new IllegalArgumentException("GUI too short");
        int h=Math.min(294,screenHeight-PANEL_TOP_INSET-PANEL_BOTTOM_INSET);
        boolean compact=h<250;
        int cards=h<190?14:16;
        int button=compact?(h<190?13:15):17, gap=compact?LaptopLayoutGrid.GAP/2:LaptopLayoutGrid.GAP;
        int rows=compact?3:5, moveRows=compact?2:3, mg=compact?2:3;
        int actions=h-7-rows*button-(rows-1)*gap, top=CARD_TOP+5*cards+4*CARD_GAP+FRAME_GAP;
        int space=actions-top-(moveRows-1)*mg-3;
        // Reserve a warning line above Build only when all movement controls still fit.
        int diagnostic=space-moveRows*12>=DIAGNOSTIC_HEIGHT?DIAGNOSTIC_HEIGHT:0;
        actions-=diagnostic;
        int mh=Math.min(20,(space-diagnostic)/moveRows);
        return new RealtyPanelLayout(h,top,mh,mg,actions,button,gap,diagnostic,compact,cards);
    }

    int panelTop(int screenHeight){return Math.max(PANEL_TOP_INSET,(screenHeight-height)/2);}
    int row(int index){
        int actual=compact?switch(index){case 0,4->0;case 1,2->1;case 3->2;default->throw new IllegalArgumentException();}:index;
        boolean belowWarning=compact?index==3:index>=3;
        return actionsTop+actual*(buttonHeight+gap)+(belowWarning?diagnosticHeight:0);
    }
    int diagnosticY(int lineHeight){
        return diagnosticHeight==0?-1:row(2)+buttonHeight+(gap+diagnosticHeight-lineHeight)/2;
    }
}
