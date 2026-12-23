package com.sss.cryptoeconomy;

public final class ShopInventoryFrameTest {
    public static void main(String[] args) {
        int pad=ShopInventoryFrame.PAD, last=ShopInventoryFrame.cellX(8)+18;
        if(pad<=0 || ShopInventoryFrame.cellX(0)!=pad || LaptopMenu.INVENTORY_WIDTH-last!=pad
                || ShopInventoryFrame.cellY(0)-ShopInventoryFrame.TOP!=pad
                || ShopInventoryFrame.BOTTOM-ShopInventoryFrame.cellY(3)-18!=pad)
            throw new AssertionError("all four gaps must match the right-hand gap");
        for(int panelBottom=160;panelBottom<=520;panelBottom++)for(int gap=0;gap<=20;gap++){
            int top=ShopInventoryFrame.inventoryTop(panelBottom,gap);
            if(top+ShopInventoryFrame.BOTTOM>panelBottom-pad)
                throw new AssertionError("inventory frame escaped the shop in a compact layout");
            for(int row=0;row<4;row++)for(int col=0;col<9;col++){
                int y=row==3?LaptopMenu.INVENTORY_HOTBAR_Y:LaptopMenu.INVENTORY_MAIN_Y+18*row;
                if(ShopInventoryFrame.cellX(col)+1!=LaptopMenu.INVENTORY_ITEM_X+col*18
                        || ShopInventoryFrame.cellY(row)+1!=y)
                    throw new AssertionError("a drawn slot lost alignment with its actual click area");
            }
        }
        System.out.println("Shop frame: four equal 7-pixel gaps and all 36 real slot positions preserved.");
    }
}
