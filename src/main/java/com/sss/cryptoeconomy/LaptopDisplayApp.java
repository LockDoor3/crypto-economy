package com.sss.cryptoeconomy;

/** Ephemeral screen decoration, exposed only by a matching open laptop menu. */
enum LaptopDisplayApp {
    DESKTOP, EXCHANGE, GAMBLING, MINING, SHOP, REALTY,
    CRASH, ROULETTE, UPGRADER, MINES, CASES, SLOTS, LOTTERY, PLINKO;

    private static final int GAME_BUTTON=64;
    private static final LaptopDisplayApp[] GAMES={
            GAMBLING, CRASH, ROULETTE, UPGRADER, MINES, CASES, SLOTS, LOTTERY, PLINKO
    };

    static int gameButton(int section) {
        return GAME_BUTTON+(section>0&&section<GAMES.length?section:0);
    }

    static LaptopDisplayApp forGameButton(int button) {
        return button>=GAME_BUTTON&&button<GAME_BUTTON+GAMES.length?GAMES[button-GAME_BUTTON]:null;
    }

    static LaptopDisplayApp read(String name) {
        if(name==null||name.isEmpty())return DESKTOP;
        try{return valueOf(name);}catch(IllegalArgumentException unknown){return DESKTOP;}
    }
}
