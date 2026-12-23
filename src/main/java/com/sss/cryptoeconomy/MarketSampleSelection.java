package com.sss.cryptoeconomy;

import java.util.function.BooleanSupplier;

/** Classifies the existing server-side sample validation without exposing research data. */
enum MarketSampleSelection {
    ACCEPTED, BLOCKED, NO_MARKET_OFFER, UNRESEARCHED;

    static MarketSampleSelection forItem(boolean available,BooleanSupplier researched){
        if(!available)return NO_MARKET_OFFER;
        return researched.getAsBoolean()?ACCEPTED:UNRESEARCHED;
    }
}
