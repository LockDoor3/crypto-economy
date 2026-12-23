package com.sss.cryptoeconomy;

/** The visible lock explains which research route is currently available. */
enum ShopStudyLock {
    BLOCKED, READY, PAYMENT, PREREQUISITE;

    static ShopStudyLock choose(boolean unlocked,boolean cashOnly,boolean funded,boolean sample,boolean fullStack){
        if(!unlocked)return BLOCKED;
        if(cashOnly)return funded?READY:PAYMENT;
        return fullStack||funded&&sample?READY:BLOCKED;
    }
}
