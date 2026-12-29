package com.sss.cryptoeconomy.client;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;

/**
 * Short, visible press for deliberate menu navigation only. No sleeps, game action hooks, or
 * global input delay. Call rendered() after drawing, tick() from the owning screen, and cancel()
 * whenever that screen is initialized, removed, or navigates by an independent path.
 */
public final class MenuNavigationPress {
    static final long PRESS_NANOS=85_000_000L;
    static final long CLOSE_VISIBLE_NANOS=120_000_000L, CLOSE_RAMP_NANOS=65_000_000L;
    private final BooleanSupplier ownerCurrent;
    private final LongSupplier clock;
    private String key;
    private Runnable action;
    private BooleanSupplier valid;
    private long started;
    private boolean shown,visibleClose;
    private long firstShown;
    private int shownFrames;

    public MenuNavigationPress(BooleanSupplier ownerCurrent){this(ownerCurrent,System::nanoTime);}
    MenuNavigationPress(BooleanSupplier ownerCurrent,LongSupplier clock){
        this.ownerCurrent=Objects.requireNonNull(ownerCurrent);
        this.clock=Objects.requireNonNull(clock);
    }

    /** Returns true only for the first valid navigation while no navigation is pending. */
    public boolean request(String key,Runnable action){return request(key,()->true,action);}
    public boolean request(String key,BooleanSupplier stillValid,Runnable action){
        return schedule(key,stillValid,action,false);
    }

    /** Close controls retain a visible animated press even if extraction is delayed. */
    public boolean requestClose(String key,Runnable action){return requestClose(key,()->true,action);}
    public boolean requestClose(String key,BooleanSupplier stillValid,Runnable action){
        return schedule(key,stillValid,action,true);
    }
    private boolean schedule(String key,BooleanSupplier stillValid,Runnable action,boolean close){
        Objects.requireNonNull(key);Objects.requireNonNull(stillValid);Objects.requireNonNull(action);
        if(key.isEmpty())throw new IllegalArgumentException("Empty menu navigation key");
        if(this.action!=null&&!check())cancel();
        if(this.action!=null||!test(ownerCurrent)||!test(stillValid))return false;
        this.key=key;this.valid=stillValid;this.action=action;started=clock.getAsLong();shown=false;visibleClose=close;shownFrames=0;firstShown=0;
        return true;
    }

    public boolean pending(){return action!=null;}
    /** Keep the manually painted button pressed until its navigation actually occurs. */
    public boolean pressed(String key){return action!=null&&this.key.equals(key);}

    /** Same smooth face travel as the native close widget; held only for visible close requests. */
    public float closeDepression(String key,float fallback){
        if(!visibleClose||!pressed(key))return fallback;
        float phase=shown ? (float)Math.max(0,Math.min(1,(clock.getAsLong()-firstShown)/(double)CLOSE_RAMP_NANOS)) : 0f;
        return .25f+.75f*phase;
    }

    /** Called only after the actual screen rendered its pressed control. */
    public void rendered(){
        if(!check())return;
        if(!shown){shown=true;firstShown=clock.getAsLong();shownFrames=1;return;}
        if(visibleClose){
            // On extract-based GUIs this callback is still before presentation. Never navigate
            // from extraction, and do not count time spent waiting for that very first frame.
            if(shownFrames<2)shownFrames++;
            return;
        }
        pump();
    }

    public void tick(){if(check())pump();}

    private void pump(){
        if(!shown)return;
        long now=clock.getAsLong();
        if(visibleClose ? shownFrames<2||now-firstShown<CLOSE_VISIBLE_NANOS : now-started<PRESS_NANOS)return;
        // An action may synchronously install another screen or trigger its removed callback.
        // Consume this exact request BEFORE running it; never run it twice on render+tick.
        Runnable next=action;
        cancel();
        next.run();
    }

    private boolean check(){
        if(action==null)return false;
        if(!test(ownerCurrent)||!test(valid)){cancel();return false;}
        return true;
    }

    private static boolean test(BooleanSupplier guard){
        try{return guard.getAsBoolean();}catch(RuntimeException invalid){return false;}
    }

    public void cancel(){key=null;valid=null;action=null;shown=false;started=0;visibleClose=false;firstShown=0;shownFrames=0;}
}
