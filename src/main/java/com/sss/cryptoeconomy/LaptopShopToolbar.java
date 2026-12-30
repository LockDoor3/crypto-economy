package com.sss.cryptoeconomy;

/** The catalogue's top two rows share one actual icon lane and exact right edge. */
record LaptopShopToolbar(int searchX,int searchWidth,int sortX,int sortWidth,int balanceRight,int gap) {
    /** Same moving face as native close/menu icons; integer pixel bars stay crisp at small GUI scales. */
    record Glyph(int x,int y,int w,int h){int right(){return x+w;}}
    static Glyph categoryGlyph(int x,int y,int width,int height,int depth,int faceOffset){
        int w=6,h=5,faceHeight=height-depth;
        return new Glyph(x+(width-w)/2,y+(faceHeight-h)/2+faceOffset,w,h);
    }
    static LaptopShopToolbar fit(int left,int iconX,int panelWidth,int gap,int minSearch){
        int available=iconX-left-2*gap-minSearch;
        int sortWidth=Math.max(1,Math.min(available,Math.min(115,Math.max(40,panelWidth/3))));
        int sortX=iconX-gap-sortWidth;
        return new LaptopShopToolbar(left,Math.max(1,sortX-gap-left),sortX,sortWidth,sortX+sortWidth,gap);
    }
}
