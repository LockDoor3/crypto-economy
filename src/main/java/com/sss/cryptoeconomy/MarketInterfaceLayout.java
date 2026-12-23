package com.sss.cryptoeconomy;

/** Presentation relative to the real container slots, whose hitboxes are not moved. */
record MarketInterfaceLayout(int inputCenter,int outputCenter,int gridBottom,int inventoryTop) {
    static final int WIDTH=216, BUTTON_HEIGHT=15, STOCK_WIDTH=16;
    static final int TOGGLE_WIDTH=(WIDTH-2*8-12)/2;
    private static final int ROW_GAP=4;

    static MarketInterfaceLayout fromSlots(int inputFirstX,int inputLastX,int outputFirstX,int outputLastX,
            int lastGridSlotY,int firstInventorySlotY){
        // Item cells are 16 px square inside 18 px outlines.
        return new MarketInterfaceLayout((inputFirstX+inputLastX)/2+8,(outputFirstX+outputLastX)/2+8,
                lastGridSlotY+17,firstInventorySlotY-1);
    }

    int lessX(){return inputCenter-STOCK_WIDTH/2;}
    int moreX(){return outputCenter-STOCK_WIDTH/2;}
    int stockY(){return gridBottom+ROW_GAP;}
    int toggleY(){return stockY()+BUTTON_HEIGHT+ROW_GAP;}
    int sellX(){return 8;}
    int buyX(){return WIDTH-sellX()-TOGGLE_WIDTH;}
    int hintY(int textHeight){
        int top=toggleY()+BUTTON_HEIGHT;
        return top+(inventoryTop-top-textHeight)/2;
    }
}
