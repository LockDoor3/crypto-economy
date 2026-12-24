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
    private final BooleanSupplier ownerCurrent;
    private final LongSupplier clock;
    private String key;
    private Runnable action;
    private BooleanSupplier valid;
    private long started;
    private boolean shown;

    public MenuNavigationPress(BooleanSupplier ownerCurrent){this(ownerCurrent,System::nanoTime);}
    MenuNavigationPress(BooleanSupplier ownerCurrent,LongSupplier clock){
        this.ownerCurrent=Objects.requireNonNull(ownerCurrent);
        this.clock=Objects.requireNonNull(clock);
    }

    /** Returns true only for the first valid navigation while no navigation is pending. */
    public boolean request(String key,Runnable action){return request(key,()->true,action);}
    public boolean request(String key,BooleanSupplier stillValid,Runnable action){
        Objects.requireNonNull(key);Objects.requireNonNull(stillValid);Objects.requireNonNull(action);
        if(key.isEmpty())throw new IllegalArgumentException("Empty menu navigation key");
        if(this.action!=null&&!check())cancel();
        if(this.action!=null||!test(ownerCurrent)||!test(stillValid))return false;
        this.key=key;this.valid=stillValid;this.action=action;started=clock.getAsLong();shown=false;
        return true;
    }

    public boolean pending(){return action!=null;}
    /** Keep the manually painted button pressed until its navigation actually occurs. */
    public boolean pressed(String key){return action!=null&&this.key.equals(key);}

    /** Called only after the actual screen rendered its pressed control. */
    public void rendered(){
        if(!check())return;
        if(!shown){shown=true;return;}
        pump();
    }

    public void tick(){if(check())pump();}

    private void pump(){
        if(!shown||clock.getAsLong()-started<PRESS_NANOS)return;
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

    public void cancel(){key=null;valid=null;action=null;shown=false;started=0;}
}
