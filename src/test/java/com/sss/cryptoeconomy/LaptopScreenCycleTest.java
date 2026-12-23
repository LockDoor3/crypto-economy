package com.sss.cryptoeconomy;

import static com.sss.cryptoeconomy.LaptopScreenCycle.*;

public final class LaptopScreenCycleTest {
    public static void main(String[] args){
        var c=new LaptopScreenCycle();
        check(c.advance(OFF,false,8),OFF,"idle");
        check(c.advance(OFF,true,10),BOOT,"menu opens at once; only screen is booting");
        for(int t=11;t<20;t++)check(c.advance(BOOT,true,t),BOOT,"extra viewers and app changes cannot restart boot");
        check(c.advance(BOOT,true,20),ON,"blue at 0.5 seconds");
        check(c.advance(ON,true,80),ON,"blue with a viewer");
        check(c.advance(ON,false,81),ON,"last viewer leaves");
        check(c.advance(ON,false,90),ON,"blue stays for 0.5 seconds");
        check(c.advance(ON,false,91),SHUTDOWN,"shutdown after blue hold");
        check(c.advance(SHUTDOWN,false,100),SHUTDOWN,"shutdown lasts 0.5 seconds");
        check(c.advance(SHUTDOWN,false,101),OFF,"screen goes dark");
        check(c.advance(OFF,true,102),BOOT,"new power cycle");
        check(c.advance(OFF,false,103),OFF,"closing the lid resets phase");
        check(c.advance(OFF,true,104),BOOT,"new boot is scheduled after lid reopened");
        check(c.advance(BOOT,true,114),ON,"reset boot finishes");
        check(c.advance(ON,false,115),ON,"linger for reopen");
        check(c.advance(ON,true,120),ON,"reopen during blue hold");
        check(c.advance(ON,false,121),ON,"fresh last viewer departure");
        check(c.advance(ON,false,131),SHUTDOWN,"new shutdown deadline");
        check(c.advance(SHUTDOWN,true,135),ON,"reopening while shutting down restores desktop immediately");
        var earlyExit=new LaptopScreenCycle();
        check(earlyExit.advance(OFF,true,200),BOOT,"quick menu open");
        check(earlyExit.advance(BOOT,false,202),ON,"quick close starts blue hold immediately");
        check(earlyExit.advance(ON,false,212),SHUTDOWN,"quick-close blue hold lasts exactly half a second");
        check(earlyExit.advance(SHUTDOWN,false,222),OFF,"quick-close shutdown lasts exactly half a second");
        var loaded=new LaptopScreenCycle();
        check(loaded.advance(SHUTDOWN,false,300),SHUTDOWN,"resumed shutdown gets a bounded deadline");
        check(loaded.advance(SHUTDOWN,false,310),OFF,"resumed shutdown does not stay lit");
        if(progress(-2)!=0||progress(5)!=.5f||progress(13)!=1)throw new AssertionError("progress clamp/easing");
        System.out.println("Laptop screen phases, reopening, cancellation and lid reset passed.");
    }
    private static void check(int actual,int expected,String detail){if(actual!=expected)throw new AssertionError(detail);}
}
