package com.sss.cryptoeconomy.realty;

/** Shared positions for the live controls and their per-block price labels. */
record RealtySpeedLayout(int x, int y, int width, int height) {
    static final int HEIGHT=174, PADDING=8, OPTION_HEIGHT=22, BACK_HEIGHT=18;
    private static final int OPTION_Y=20;
    static RealtySpeedLayout of(int screenWidth,int screenHeight){
        int width=Math.min(254,screenWidth-16);
        int height=Math.min(HEIGHT,screenHeight-16);
        return new RealtySpeedLayout((screenWidth-width)/2,(screenHeight-height)/2,width,height);
    }
    static int labelTop(int height,int rows,int stride,int ink){return Math.max(0,(height-(rows-1)*stride-ink)/2);}
    int innerX(){return x+PADDING;}
    int innerWidth(){return width-2*PADDING;}
    int optionHeight(){return Math.min(OPTION_HEIGHT,(height-54)/5-2);}
    int optionY(int i){return y+OPTION_Y+i*(optionHeight()+2);}
    int backY(){return y+height-PADDING-BACK_HEIGHT;}
}
