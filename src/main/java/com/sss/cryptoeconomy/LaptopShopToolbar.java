package com.sss.cryptoeconomy;

/** The catalogue's top two rows share one actual icon lane and exact right edge. */
record LaptopShopToolbar(int searchX,int searchWidth,int sortX,int sortWidth,int balanceRight,int gap) {
    static LaptopShopToolbar fit(int left,int iconX,int panelWidth,int gap,int minSearch){
        int available=iconX-left-2*gap-minSearch;
        int sortWidth=Math.max(1,Math.min(available,Math.min(115,Math.max(40,panelWidth/3))));
        int sortX=iconX-gap-sortWidth;
        return new LaptopShopToolbar(left,Math.max(1,sortX-gap-left),sortX,sortWidth,sortX+sortWidth,gap);
    }
}
