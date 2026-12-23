package com.sss.cryptoeconomy.realty;

/** Catalog card only; does not change order history or purchase interaction. */
record RealtyCardLayout(int previewWidth,int previewHeight,int titleY,int dimensionsY,int priceY,int buyY) {
    static int height(int viewport,int width,int gap) {
        int wanted=54+Math.max(52,Math.min(108,(width-8)*4/5));
        int available=viewport<82?Math.max(viewport,viewport>=32?82:50)
                :Math.min(viewport,Math.max(132,(viewport-gap)/2));
        return Math.max(0,Math.min(wanted,available));
    }

    static RealtyCardLayout fit(int width,int height,int fontHeight) {
        if(height<fontHeight+4)return new RealtyCardLayout(0,0,-1,-1,-1,-1);
        int pitch=fontHeight+2;
        int lines=Math.min(4,Math.max(1,(height-8+2)/pitch));
        int textHeight=(lines-1)*pitch+fontHeight;
        int room=height-textHeight-15;
        int imageHeight=lines==4&&room>=22?Math.min(room,(width-8)*6/7):0;
        int imageWidth=imageHeight==0?0:Math.min(width-8,imageHeight*4/3);
        int start=imageHeight>0?height-6-textHeight:Math.max(2,(height-textHeight)/2);
        return new RealtyCardLayout(imageWidth,imageHeight,start,lines>=2?start+pitch:-1,
                lines>=3?start+2*pitch:-1,lines>=4?start+3*pitch:-1);
    }
}
