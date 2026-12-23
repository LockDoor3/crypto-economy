package com.sss.cryptoeconomy;

/** Both market tiers use the same server-side sample validation. */
public final class MarketSampleSelectionTest {
    public static void main(String[] args){
        check(MarketSampleSelection.ACCEPTED,MarketSampleSelection.forItem(true,()->true));
        check(MarketSampleSelection.UNRESEARCHED,MarketSampleSelection.forItem(true,()->false));
        check(MarketSampleSelection.NO_MARKET_OFFER,MarketSampleSelection.forItem(false,()->{
            throw new AssertionError("An unpriced item must never be treated as unresearched");
        }));
        System.out.println("MarketSampleSelectionTest passed");
    }

    private static void check(MarketSampleSelection expected,MarketSampleSelection actual){
        if(expected!=actual)throw new AssertionError("Expected "+expected+", got "+actual);
    }
}
