package com.sss.cryptoexchange.client;

/** The trade direction is semantic, not an accent of the selected theme. */
record TradeActionColors(int shadow, int face, int hoverFace, int edge, int ink) {
    private static final TradeActionColors BUY = new TradeActionColors(0xff102b1c,0xff24684a,0xff357d58,0xff62be92,0xffffffff);
    private static final TradeActionColors BUY_IDLE = new TradeActionColors(0xff102b1c,0xff1a4a33,0xff357d58,0xff408964,0xffffffff);
    private static final TradeActionColors BUY_DISABLED = new TradeActionColors(0xff102b1c,0xff274638,0xff274638,0xff3d6c53,0xffd3dad6);
    private static final TradeActionColors SELL = new TradeActionColors(0xff37191f,0xff852e40,0xffa43f53,0xffe38798,0xffffffff);
    private static final TradeActionColors SELL_IDLE = new TradeActionColors(0xff37191f,0xff632731,0xffa43f53,0xffb05d6a,0xffffffff);
    private static final TradeActionColors SELL_DISABLED = new TradeActionColors(0xff37191f,0xff5d333b,0xff5d333b,0xff875159,0xffd3dad6);

    static TradeActionColors of(boolean positive, boolean selected, boolean enabled){
        return positive ? !enabled ? BUY_DISABLED : selected ? BUY : BUY_IDLE
                : !enabled ? SELL_DISABLED : selected ? SELL : SELL_IDLE;
    }
}
