package com.sss.cryptoeconomy;

/** With too little headroom, reserve the header lane between the title and slot labels. */
final class MarketTradePlateLayout {
    static final int HEIGHT=13;
    private static final int HEADROOM=HEIGHT+2;
    private MarketTradePlateLayout(){}
    static boolean compact(int windowTop){return windowTop<HEADROOM;}
    static int titleOffset(int windowTop){return compact(windowTop)?7:10;}
    static int plateY(int windowTop){
        return compact(windowTop)?windowTop+17:Math.max(1,windowTop-HEIGHT-2);
    }
}
