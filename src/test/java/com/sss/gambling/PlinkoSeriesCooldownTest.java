package com.sss.gambling;
import net.minecraft.nbt.CompoundTag;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
/** Exercise the same post-settlement queue decision used to start the shared cooldown. */
final class PlinkoSeriesCooldownTest {
    static void verify() {
        for(boolean mass:new boolean[]{false,true}){
            var state=new CompoundTag(); var rng=new Random(13);
            long start=10_000; var first=PlinkoState.create(start,100,8,0,mass,rng);
            PlinkoState.start(state,first); long last=PlinkoState.ends(first);
            if(!mass){
                for(int i=1;i<30;i++){
                    long t=start+i*200;
                    check(!PlinkoState.canStart(state,t-1,100,8,0,false));
                    check(PlinkoState.canStart(state,t,100,8,0,false));
                    var round=PlinkoState.create(t,100,8,0,false,rng);
                    PlinkoState.start(state,round); last=PlinkoState.ends(round);
                }
                check(!PlinkoState.canStart(state,start+30*200,100,8,0,false));
                var partial=new AtomicInteger();
                check(PlinkoState.settle(state,PlinkoState.ends(first),r->partial.incrementAndGet()));
                check(partial.get()==1 && !PlinkoState.finishesPaidSeries(state,partial.get()));
            }
            var completed=new AtomicInteger();
            check(PlinkoState.settle(state,last,r->completed.incrementAndGet()));
            check(completed.get()==(mass?1:29));
            check(PlinkoState.finishesPaidSeries(state,completed.get()));
            check(!PlinkoState.finishesPaidSeries(state,0));  // unpaid/duplicate cleanup must not start a delay
        }
    }
    private static void check(boolean ok){if(!ok)throw new AssertionError("Plinko series cooldown");}
    public static void main(String[] args){verify();System.out.println("Plinko paid series verified: 200ms spacing, 30 singles, mass, final settlement and empty retry.");}
}
