package com.sss.cryptoeconomy.realty;

/** Pure animation and screen fitting for the construction completion notification. */
final class RealtyPurchaseMotion {
    static final long DURATION_MS = 7_000;
    private static final long COUNT_START_MS = 450, COUNT_DURATION_MS = 250;
    private static final float MAX_SCALE = 4, HUD_SCALE = .5f;
    private static final int MAX_SPAN = 420, PRICE_DRIFT = 4;
    private RealtyPurchaseMotion() {}

    record Frame(float alpha, float line, float priceAlpha, int priceOffset) {}
    record Layout(int centerX, float y, float scale) {}
    record TitleLine(float titleScale,float halfLength,float verticalScale) {}

    static Frame frame(long age) {
        float alpha = smooth(age / 650f) * smooth((DURATION_MS - age) / 1_000f);
        float line = smooth((age - 140) / 610f);
        float price = smooth((age - 260) / 540f);
        return new Frame(alpha, line, price, Math.round((1 - price) * PRICE_DRIFT));
    }

    static long animatedCents(long cents,long age) {
        if (age <= COUNT_START_MS) return 0;
        if (age >= COUNT_START_MS + COUNT_DURATION_MS) return cents;
        // Gambling debits use a 250 ms cubic ease-out with an exact final value.
        double t = (age - COUNT_START_MS) / (double) COUNT_DURATION_MS;
        long n = (long)((1 - Math.pow(1 - t, 3)) * 1000);
        return (cents / 1000) * n + ((cents % 1000) * n) / 1000;
    }

    static Layout layout(int width, int height, int fontHeight, int priceWidth) {
        int usableWidth = Math.min(MAX_SPAN, width - 18);
        int bottom = height - Math.min(74, Math.max(33, height * 2 / 5));
        int availableHeight = bottom - 8;
        if (usableWidth < 24 || availableHeight < 16 || fontHeight < 1)
            return new Layout(width / 2, 0, 0);
        int frameHeight = 2 * fontHeight + 8 + PRICE_DRIFT;
        float scale = Math.min(MAX_SCALE, Math.min(usableWidth / (float) Math.max(1, priceWidth + 3),
                Math.min(usableWidth / 30f, availableHeight / (float) frameHeight)));
        float displayScale = scale * HUD_SCALE;
        return new Layout(width / 2, bottom - displayScale * frameHeight, displayScale);
    }

    private static final long MILLION_CENTS=100_000_000L;
    static int priceColor(long cents,long age) {
        return cents>MILLION_CENTS&&age>=COUNT_START_MS+COUNT_DURATION_MS ? 0xffd36a : 0x76efa3;
    }
    static float millionGlow(long cents,long age) {
        long settledAt=COUNT_START_MS+COUNT_DURATION_MS;
        if(cents<=MILLION_CENTS||age<=settledAt||age>=DURATION_MS)return 0;
        long elapsed=age-settledAt;
        float pulse=(float)(.8+.2*Math.sin(elapsed*Math.PI/850));
        return smooth(elapsed/240f)*pulse;
    }
    static float glowSweep(long age) {
        long elapsed=Math.max(0,age-COUNT_START_MS-COUNT_DURATION_MS);
        float phase=(elapsed%4800L)/4800f;
        return phase<.5f ? phase*4-1 : 3-phase*4;
    }

    static final int MAX_TITLE_CHARACTERS=40;
    static String title(String name) {
        if(name.codePointCount(0,name.length())<=MAX_TITLE_CHARACTERS)return name;
        // Count the ellipsis as one of the visible characters; never split a surrogate pair.
        return name.substring(0,name.offsetByCodePoints(0,MAX_TITLE_CHARACTERS-1))+"\u2026";
    }

    /** Displayed font width plus 15 physical pixels, centered. Reserve the extension
     * before fitting the title so neither element is cut off on a narrow viewport. */
    static TitleLine titleLine(int titleWidth,Layout layout,int viewportWidth,double guiScale) {
        if(layout.scale()<=0||!Double.isFinite(guiScale)||guiScale<=0||viewportWidth<=18)
            return new TitleLine(0,0,0);
        float pixel=(float)(1/(layout.scale()*guiScale));
        float safeWidth=(viewportWidth-18)/layout.scale();
        float extra=Math.min(15*pixel,safeWidth*.8f);
        float fitted=Math.min(1f,(safeWidth-extra)/Math.max(1,titleWidth));
        // Tiny layouts can shrink the line further so the three-pixel feather never crosses the title.
        return new TitleLine(fitted,(titleWidth*fitted+extra)*.5f,Math.min(1f,pixel));
    }

    private static float smooth(float x) {
        x = Math.max(0, Math.min(1, x));
        return x * x * (3 - 2 * x);
    }
}