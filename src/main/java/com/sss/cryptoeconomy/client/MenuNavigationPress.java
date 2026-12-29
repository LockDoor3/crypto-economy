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
    static final long CLOSE_RAMP_NANOS=46_000_000L;
    private final BooleanSupplier ownerCurrent;
    private final LongSupplier clock;
    private final BooleanSupplier pointerHeld;
    private String key;
    private Runnable action;
    private BooleanSupplier valid;
    private long started;
    private boolean shown,visibleClose;

    /** Pure default for non-pointer navigation; screens with X controls supply their native held state. */
    public MenuNavigationPress(BooleanSupplier ownerCurrent){this(ownerCurrent,System::nanoTime,()->true);}
    public MenuNavigationPress(BooleanSupplier ownerCurrent,BooleanSupplier pointerHeld){this(ownerCurrent,System::nanoTime,pointerHeld);}
    MenuNavigationPress(BooleanSupplier ownerCurrent,LongSupplier clock){this(ownerCurrent,clock,()->true);}
    MenuNavigationPress(BooleanSupplier ownerCurrent,LongSupplier clock,BooleanSupplier pointerHeld){
        this.ownerCurrent=Objects.requireNonNull(ownerCurrent);
        this.clock=Objects.requireNonNull(clock);
        this.pointerHeld=Objects.requireNonNull(pointerHeld);
    }

    /** Returns true only for the first valid navigation while no navigation is pending. */
    public boolean request(String key,Runnable action){return request(key,()->true,action);}
    public boolean request(String key,BooleanSupplier stillValid,Runnable action){
        return schedule(key,stillValid,action,false);
    }

    /** Arm a close on pointer-down. The owning screen must releaseClose on the actual mouse-up. */
    public boolean requestClose(String key,Runnable action){return requestClose(key,()->true,action);}
    public boolean requestClose(String key,BooleanSupplier stillValid,Runnable action){
        return schedule(key,stillValid,action,true);
    }
    private boolean schedule(String key,BooleanSupplier stillValid,Runnable action,boolean close){
        Objects.requireNonNull(key);Objects.requireNonNull(stillValid);Objects.requireNonNull(action);
        if(key.isEmpty())throw new IllegalArgumentException("Empty menu navigation key");
        if(this.action!=null&&!check())cancel();
        if(!test(ownerCurrent)||!test(stillValid))return false;
        if(this.action!=null){if(!close||visibleClose)return false;cancel();}
        this.key=key;this.valid=stillValid;this.action=action;started=clock.getAsLong();shown=false;visibleClose=close;
        return true;
    }

    public boolean pending(){return action!=null;}
    /** Keep the manually painted button pressed until its navigation actually occurs. */
    public boolean pressed(String key){return action!=null&&this.key.equals(key);}

    /** Animate only while the physical press is armed, never delay a completed click. */
    public float closeDepression(String key,float fallback){
        if(!visibleClose||!pressed(key))return fallback;
        float phase=(float)Math.max(0,Math.min(1,(clock.getAsLong()-started)/(double)CLOSE_RAMP_NANOS));
        return .25f+.75f*phase;
    }

    /** Left release consumes the exact pending action before it runs; dragging away cancels. */
    public boolean releaseClose(boolean inside){
        if(!visibleClose||action==null)return false;
        Runnable next=action;
        boolean execute=inside&&check();
        cancel();
        if(execute)next.run();
        return true;
    }

    /** Keyboard activation has no pointer hold and no artificial delay. */
    public boolean closeNow(String key,Runnable action){return closeNow(key,()->true,action);}
    public boolean closeNow(String key,BooleanSupplier stillValid,Runnable action){
        Objects.requireNonNull(key);Objects.requireNonNull(stillValid);Objects.requireNonNull(action);
        if(key.isEmpty())throw new IllegalArgumentException("Empty menu navigation key");
        if(this.action!=null&&!check())cancel();
        if(!test(ownerCurrent)||!test(stillValid))return false;
        cancel();action.run();return true;
    }

    /** Only ordinary menu navigation waits for its historical visual press. */
    public void rendered(){
        if(!check()||visibleClose)return;
        if(!shown){shown=true;return;}
        pump();
    }

    public void tick(){
        if(!check())return;
        if(visibleClose){
            // Lost release/window focus: discard the armed action, never close on a timer.
            if(!test(pointerHeld))cancel();
            return;
        }
        pump();
    }

    private void pump(){
        if(!shown||clock.getAsLong()-started<PRESS_NANOS)return;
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

    public void cancel(){key=null;valid=null;action=null;shown=false;started=0;visibleClose=false;}
}
