package com.sss.gambling;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import static com.sss.gambling.SlotsRules.*;

/** Genuine deterministic server spin checkpoints drive cosmetic scatter flights, not client guesses. */
public final class SlotsBonusFlightTest {
    private static int checks;
    private static final long START = 12500L;

    private static void require(boolean condition, String reason) {
        ++checks;
        if (!condition) throw new AssertionError(reason);
    }
    private static int[] grid(int stars, int hearts) {
        int[] cells = new int[CELLS];
        for (int i = 0; i < CELLS; i++) cells[i] = (i % ROWS + i / ROWS * 2) % 8;
        for (int n = 0; n < stars; n++) cells[n * 10] = SCATTER;
        for (int n = 0; n < hearts; n++) cells[n * 10 + 3] = SUPER_SCATTER;
        return cells;
    }
    private static Spin play(Round round, int mode, int[] grid) {
        var tickets = new ArrayList<Integer>();
        for (int cell = 0; cell < CELLS; cell++) {
            if (sticky(round.board[cell], mode)) continue;
            int ticket = 0;
            for (int j = 0; j < grid[cell]; j++) ticket += WEIGHTS[mode][j];
            tickets.add(ticket);
        }
        return spin(round, new Random(26961) {
            private int index;
            @Override public int nextInt(int bound) { return index < tickets.size() ? tickets.get(index++) : super.nextInt(bound); }
        }, true);
    }
    private static CompoundTag purchase(Round r, UUID id) {
        return SlotsState.save(id, r, new Spin(List.of(), BASE, r.mode, 0));
    }
    private static SlotsBonusFlight.Activation award(SlotsBonusFlight tracker, CompoundTag before, CompoundTag after, boolean low) {
        tracker.accept(before, after, SlotsState.steps(after), true, START, low);
        var events = tracker.active(START);
        require(events.size() == 1, "one confirmed activation");
        return events.get(0);
    }
    private static void natural() {
        for (int code : new int[]{SCATTER, SUPER_SCATTER}) {
            var r = new Round(100, 100, initialBoard(), 0);
            var id = UUID.randomUUID();
            var before = new CompoundTag();
            var result = SlotsState.save(id, r, play(r, BASE, grid(code == SCATTER ? 3 : 0, code == SUPER_SCATTER ? 3 : 0)));
            var orig = result.copy();
            var tracker = new SlotsBonusFlight();
            var e = award(tracker, before, result, false);
            require(e.mode() == (code == SCATTER ? BONUS : SUPER), "correct destination");
            int offset = code == SCATTER ? 0 : 3;
            require(e.symbols().equals(List.of(new SlotsBonusFlight.Symbol(offset,code),
                    new SlotsBonusFlight.Symbol(10+offset,code),new SlotsBonusFlight.Symbol(20+offset,code))),"only three real cells");
            require(e.travel(0,START-1) == 0 && e.travel(0,START) == 0, "smooth start");
            require(e.travel(0,START+e.travelMs()/2) > .49 && e.travel(0,START+e.travelMs()/2) < .51, "midway easing");
            require(e.travel(0,START+e.travelMs()) == 1, "exact endpoint");
            require(e.hiddenMask(START-1)==0 && e.hiddenMask(START)==1<<offset, "no static copy once first icon departs");
            require(e.hiddenMask(e.arrival())==(1<<offset|1<<(offset+10)|1<<(offset+20)),"all three consumed visually");
            require(e.glow(e.arrival()-1)==0 && e.glow(e.arrival())==0,"no premature frame glow");
            require(e.glow(e.arrival()+150)==1f && e.glow(e.arrival()+1300)>0 && e.glow(e.arrival()+1650)==0, "smooth 1.65s glow");
            tracker.accept(before,result,SlotsState.steps(result),true,START+100,false);
            require(tracker.active(START+100).size()==1,"duplicate packet cannot double animate");
            require(tracker.active(e.arrival()+1650).isEmpty(),"expires without frame dependency");
            tracker.accept(before,result,SlotsState.steps(result),true,START+5000,false);
            require(tracker.active(START+5000).isEmpty(),"replay after expiration ignored");
            var reopened = new SlotsBonusFlight();
            reopened.accept(before,result,SlotsState.steps(result),false,START,false);
            reopened.accept(before,result,SlotsState.steps(result),true,START+100,false);
            require(reopened.active(START+100).isEmpty(),"initial/reconnect packet cannot replay old trigger");
            require(orig.equals(result),"visual code never modifies the paid checkpoint");
        }
        var both = new Round(100,100,initialBoard(),0);
        var after = SlotsState.save(UUID.randomUUID(),both,play(both,BASE,grid(3,3)));
        var e = award(new SlotsBonusFlight(),new CompoundTag(),after,false);
        require(e.mode()==SUPER && e.symbols().size()==3 && e.symbols().stream().allMatch(s->s.code()==SUPER_SCATTER),
                "simultaneous triple upgrades once, not fake ordinary bonus");
    }
    private static void boughtAndExtended() {
        var id = UUID.randomUUID();
        var r = new Round(10_000,cost(10_000,2),initialBoard(),2);
        var before = purchase(r,id);
        require(before.getIntOr("remaining",0)==25,"real 25-spin offer");
        var tracker = new SlotsBonusFlight();
        tracker.accept(new CompoundTag(), before, List.of(),true,START,false);
        require(tracker.active(START).isEmpty(),"purchase alone has no collected symbols");
        var first = SlotsState.save(id,r,play(r,BONUS,grid(3,0)));
        require(first.getIntOr("remaining",0)==29 && first.getIntOr("granted",0)==30, "actual retrigger");
        var e = award(tracker,before,first,true);
        require(e.mode()==BONUS && e.symbols().size()==3 && e.travelMs()==320 && e.staggerMs()==0,"low effects shorten honest bought-Bonus flights");
        var second = SlotsState.save(id,r,play(r,BONUS,grid(0,3)));
        tracker.accept(first,second,SlotsState.steps(second),true,START+500,false);
        require(tracker.active(START+500).size()==2,"new round does not erase existing glow/flight");
        var superFlight = tracker.active(START+500).get(1);
        require(superFlight.mode()==SUPER && superFlight.symbols().stream().allMatch(s->s.code()==SUPER_SCATTER),"real hearts upgrade to Super");
        tracker.leave();
        require(tracker.active(START+501).isEmpty(),"navigation clears flights");
        tracker.accept(first,second,SlotsState.steps(second),true,START+600,false);
        require(tracker.active(START+600).isEmpty(),"opening same spin after leave cannot repeat");
        var cap = new Round(100,100,initialBoard(),2);
        cap.grantedBonus=MAX_BONUS_SPINS;
        var capId=UUID.randomUUID();
        var capBefore=purchase(cap,capId);
        var capAfter=SlotsState.save(capId,cap,play(cap,BONUS,grid(3,0)));
        require(capAfter.getIntOr("granted",0)==MAX_BONUS_SPINS,"cap fixture");
        var capTracker=new SlotsBonusFlight();
        capTracker.accept(capBefore,capAfter,SlotsState.steps(capAfter),true,START,false);
        require(capTracker.active(START).isEmpty(),"no fictitious retrigger at award cap");
        var few = new Round(100,100,initialBoard(),0);
        var fewAfter=SlotsState.save(UUID.randomUUID(),few,play(few,BASE,grid(2,2)));
        var partial=new SlotsBonusFlight();
        partial.accept(new CompoundTag(),fewAfter,SlotsState.steps(fewAfter),true,START,false);
        require(partial.active(START).isEmpty(),"two symbols do not activate either mode");
        var missing = new SlotsBonusFlight();
        missing.accept(first,second,List.of(),true,START,false);
        require(missing.active(START).isEmpty(),"missing server trace cannot fabricate origins");
    }
    public static void main(String[] args) {
        natural();
        boughtAndExtended();
        System.out.println("SlotsBonusFlightTest: " + checks + " checks, genuine server spins, replay, animations, paid 25-spin retrigger.");
    }
}
