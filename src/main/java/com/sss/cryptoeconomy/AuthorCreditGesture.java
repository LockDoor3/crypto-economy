package com.sss.cryptoeconomy;

/** Small client gesture; unrelated clicks reset the next group without interrupting an active animation. */
final class AuthorCreditGesture {
    private static final long MAX_GESTURE_MS=1_200;
    private int count;
    private long started;

    boolean click(long now){
        if(count==0||now<started||now-started>MAX_GESTURE_MS){started=now;count=0;}
        if(++count<3)return false;
        count=0;
        return true;
    }

    void reset(){count=0;}
}
