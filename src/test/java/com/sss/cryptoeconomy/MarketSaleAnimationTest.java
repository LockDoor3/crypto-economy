package com.sss.cryptoeconomy;

import java.math.BigInteger;

/** Standalone checks for the amount shown by the advanced market sale animation. */
public final class MarketSaleAnimationTest {
    public static void main(String[] args) {
        var animation = new MarketSaleAnimation();
        var first = new BigInteger("10000000000000000000000000001");
        var second = BigInteger.valueOf(239);
        animation.add(BigInteger.ZERO, 999);
        check(!animation.active(999), "no popup for zero");
        animation.add(first, 1000);
        check(animation.cents(1000).signum() == 0, "starts at zero");
        check(animation.alpha(1000)==0&&animation.alpha(1001)==0,"starts transparent with an eased ramp");
        check(animation.alpha(1090)>0&&animation.alpha(1090)<255,"genuine gradual fade-in");
        var visible = animation.cents(1170);
        check(visible.signum() > 0 && visible.compareTo(first) < 0, "counts up");
        int beforeBurst=animation.alpha(1170);
        animation.add(second, 1170);
        check(animation.cents(1170).equals(visible), "burst has no jump");
        check(animation.alpha(1170)==beforeBurst&&animation.alpha(1180)==255,"burst does not restart the fade-in");
        check(animation.cents(1610).equals(first.add(second)), "full exact amount");
        check(animation.alpha(4220)==255, "original hold plus two seconds");
        check(animation.alpha(4470)==127, "unchanged 500 ms fade-out");
        check(!animation.active(4720), "expires");
        animation.add(second, 4800);
        check(animation.cents(5240).equals(second), "next sale starts a fresh popup");
        check(MarketSaleAnimation.label(BigInteger.valueOf(99999),false).equals("+$999.99"), "unabbreviated amount");
        check(MarketSaleAnimation.label(BigInteger.valueOf(125000),true).equals("-$1.25K"), "compact debit");
        check(MarketSaleAnimation.label(BigInteger.valueOf(240000000),false).equals("+$2.4M"), "compact millions");
        check(MarketSaleAnimation.label(new BigInteger("100000000000000"),false).equals("+$1T"), "compact trillions");
        var repeated = new MarketSaleAnimation();
        repeated.add(second,0);
        repeated.add(second,45);
        repeated.add(second,90);
        check(repeated.alpha(180)==255, "frequent receipts do not delay fade-in");
        int fading = repeated.alpha(3350);
        check(fading>0&&fading<255, "fade reached");
        repeated.add(second,3350);
        check(repeated.alpha(3350)==fading&&repeated.alpha(3530)==255, "receipt revives an in-progress fade smoothly");
        int compactTop=(240-232)/2;
        int compactY=MarketTradePlateLayout.plateY(compactTop);
        check(compactY==compactTop+17, "compact receipt keeps its original fixed header lane");
        check(compactY>=compactTop+MarketTradePlateLayout.titleOffset(compactTop)+9, "no compact title overlap");
        check(compactY+MarketTradePlateLayout.HEIGHT<=compactTop+30, "no compact slot-label overlap");
        for(int top:new int[]{15,19,30,50}) {
            int y=MarketTradePlateLayout.plateY(top);
            check(y==Math.max(1,top-15), "regular receipt appears at its old final Y");
            check(y>=1&&y+MarketTradePlateLayout.HEIGHT<=top, "large GUI keeps plate above window");
        }
        System.out.println("MarketSaleAnimationTest passed");
    }

    private static void check(boolean condition, String title) {
        if (!condition) throw new AssertionError(title);
    }
}
