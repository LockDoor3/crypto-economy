package com.sss.cryptoeconomy.realty;

/** New construction terms. The original size-based prices and paces only apply to legacy orders. */
enum RealtySpeed {
    SLOW(500, 4), NORMAL(1_500, 10), FAST(3_500, 50), VERY_FAST(7_500, 200), INSTANT(15_000, 0);

    private final long cents;
    private final int blocksPerSecond;

    RealtySpeed(long cents, int blocksPerSecond) {
        this.cents = cents;
        this.blocksPerSecond = blocksPerSecond;
    }

    static final long PREVIOUS_FAST_CENTS = 3_000;

    long cents() { return cents; }
    long cents(boolean perk){return perk?switch(this){case SLOW->200;case NORMAL->500;case FAST->2500;case VERY_FAST->6500;case INSTANT->14000;}:cents;}
    static boolean perk(net.minecraft.server.level.ServerPlayer player){return com.sss.cryptoeconomy.AchievementProgress.hasNetherite(player,com.sss.cryptoeconomy.achievement.AchievementRules.Category.REALTY);}
    long cents(net.minecraft.server.level.ServerPlayer player){return cents(perk(player));}
    long clientCents(){return cents(com.sss.cryptoeconomy.AchievementClientState.hasNetherite(com.sss.cryptoeconomy.achievement.AchievementRules.Category.REALTY));}
    boolean matchesFrozenRate(long rate){return rate==cents||rate==cents(true)||this==FAST&&rate==PREVIOUS_FAST_CENTS;}

    /** Zero means immediately eligible bounded dispatches, not a rate of zero. */
    int blocksPerSecond() { return blocksPerSecond; }
}
