package com.sss.cryptoeconomy;

/** View-only laptop screen phases. Timers are transient and never gate a menu action. */
final class LaptopScreenCycle {
    static final int OFF=0, BOOT=1, ON=2, SHUTDOWN=3;
    static final int PHASE_TICKS=10;
    private static final long NONE=Long.MIN_VALUE;
    private int phase=OFF;
    private long deadline=NONE;

    int advance(int current,boolean viewer,long now){
        if(current!=phase){
            phase=current;
            deadline=NONE;
        }
        switch(phase){
            case OFF -> {
                if(viewer){phase=BOOT;deadline=now+PHASE_TICKS;}
            }
            case BOOT -> {
                if(deadline==NONE)deadline=now+PHASE_TICKS;
                if(!viewer||now>=deadline){
                    // Even an immediate close starts the blue hold at exit, not at the end of boot.
                    phase=ON;
                    deadline=viewer?NONE:now+PHASE_TICKS;
                }
            }
            case ON -> {
                if(viewer)deadline=NONE;
                else if(deadline==NONE)deadline=now+PHASE_TICKS;
                else if(now>=deadline){phase=SHUTDOWN;deadline=now+PHASE_TICKS;}
            }
            case SHUTDOWN -> {
                if(viewer){phase=ON;deadline=NONE;}
                else if(deadline==NONE)deadline=now+PHASE_TICKS;
                else if(now>=deadline){phase=OFF;deadline=NONE;}
            }
            default -> throw new IllegalArgumentException("Invalid laptop screen phase");
        }
        return phase;
    }

    static float progress(float elapsed){
        float t=Math.max(0,Math.min(1,elapsed/PHASE_TICKS));
        return t*t*(3-2*t);
    }
}
