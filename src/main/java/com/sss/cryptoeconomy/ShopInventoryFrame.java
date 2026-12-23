package com.sss.cryptoeconomy;

/** Decorative frame based on the unchanged player slot coordinates. */
final class ShopInventoryFrame {
    private static final int CELL=18, COLUMNS=9;
    static final int PAD=LaptopMenu.INVENTORY_WIDTH-(cellX(COLUMNS-1)+CELL);
    static final int TOP=cellY(0)-PAD;
    static final int BOTTOM=cellY(3)+CELL+PAD;
    static final int HEIGHT=BOTTOM-TOP;
    private ShopInventoryFrame() {}

    static int cellX(int col){return LaptopMenu.INVENTORY_ITEM_X+CELL*col-1;}
    static int cellY(int row){
        return (row==3?LaptopMenu.INVENTORY_HOTBAR_Y:LaptopMenu.INVENTORY_MAIN_Y+CELL*row)-1;
    }

    static int inventoryTop(int panelBottom,int requestedGap){
        // Keep the decorative frame inside the main panel, even in the shortest shop layout.
        int gap=Math.max(requestedGap, BOTTOM-LaptopMenu.INVENTORY_HEIGHT+PAD);
        return panelBottom-LaptopMenu.INVENTORY_HEIGHT-gap;
    }
}
