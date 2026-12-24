package com.sss.cryptoeconomy;

import static com.sss.cryptoeconomy.DiagnosticProbe.reject;

import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import net.minecraft.world.item.ItemStack;

/** Bounded server-owned snapshots of actual QUICK_MOVE intents, never a second inventory. */
final class ShopQuickMoves {
    static final int CAPACITY=36;
    static final long TTL_NS=5_000_000_000L;
    private record Observed(ItemStack original,ItemStack expected){
        boolean unchanged(ItemStack held){return held==original&&ItemStack.matches(held,expected);}
    }
    record Request(int index,int sequence,int offer,BigInteger unit,ItemStack original,ItemStack expected,long time){
        boolean unchanged(ItemStack held){return held==original&&ItemStack.matches(held,expected);}
    }
    private final Observed[] published=new Observed[CAPACITY],seen=new Observed[CAPACITY];
    private int publishedState=-1;
    private final ArrayDeque<Request> pending=new ArrayDeque<>(CAPACITY);
    private int state=-1,expectedState=-1,discarded;
    private long observedAt;

    void clear(){
        pending.clear();
        java.util.Arrays.fill(seen,null);
        state=expectedState=-1;
        discarded=0;
    }
    static boolean inventorySlot(int index){return index>=0&&index<CAPACITY;}
    boolean hasRequests(){return !pending.isEmpty();}
    private static boolean expired(long now,long at){return now-at>=TTL_NS;}

    /** Call after vanilla has synchronized the actual inventory (including confirmed client prediction).
        Capture only changes; the previous published identity is never replaced by a packet handler. */
    void publish(int currentState,IntFunction<ItemStack> slots){
        publishedState=currentState;
        for(int i=0;i<CAPACITY;i++){
            ItemStack held=slots.apply(i);
            if(held.isEmpty())published[i]=null;
            else if(published[i]==null||!published[i].unchanged(held))
                published[i]=new Observed(held,held.copy());
        }
    }
    boolean publishedMatches(int currentState,int index,ItemStack held){
        return publishedState==currentState&&inventorySlot(index)&&published[index]!=null
                &&published[index].unchanged(held);
    }

    void prune(long now,IntFunction<ItemStack> slots){
        if(state!=-1&&expired(now,observedAt)){
            java.util.Arrays.fill(seen,null);
            state=expectedState=-1;
        }
        // Never reselect an item that has changed while waiting for the durable sale.
        for(int i=0;i<CAPACITY;i++)
            if(seen[i]!=null&&!seen[i].unchanged(slots.apply(i)))seen[i]=null;
        int before=pending.size();
        pending.removeIf(r->{
            if(expired(now,r.time())){reject("shop","quick_sale","intent_expired");return true;}
            if(!r.unchanged(slots.apply(r.index()))){reject("shop","quick_sale","slot_changed");return true;}
            return false;
        });
        discarded+=before-pending.size();
    }

    /** Reuse one recent, exact server snapshot when earlier quick sales advanced the menu state.
        Arbitrary stale menu IDs and replacements (even identical-looking new stacks) are rejected. */
    boolean observe(int packetState,int currentState,long now,IntFunction<ItemStack> slots,Predicate<ItemStack> eligible){
        prune(now,slots);
        if(packetState<0)return false;
        if(packetState!=currentState)return state==packetState&&expectedState==currentState;
        if(publishedState!=packetState)return false;
        if(state==packetState)return true;
        java.util.Arrays.fill(seen,null);
        state=expectedState=packetState;
        observedAt=now;
        for(int i=0;i<CAPACITY;i++){
            ItemStack held=slots.apply(i);
            if(publishedMatches(currentState,i,held)&&eligible.test(held))seen[i]=published[i];
        }
        return true;
    }

    boolean enqueue(int index,int sequence,int offer,int count,BigInteger unit,ItemStack held,long now){
        if(!inventorySlot(index)||offer<0||count<1||count!=held.getCount()||unit.signum()<=0
                ||pending.size()>=CAPACITY){reject("shop","quick_sale","invalid_or_full_queue");return false;}
        Observed snapshot=seen[index];
        if(snapshot==null||!snapshot.unchanged(held)){
            reject("shop","quick_sale","snapshot_missing_or_changed");return false;
        }
        for(Request existing:pending)if(existing.index()==index){
            reject("shop","quick_sale","slot_already_queued");return false;
        }
        seen[index]=null; // one admission for each exact observed slot; repeated/duplicate events do not resell
        pending.addLast(new Request(index,sequence,offer,unit,snapshot.original(),snapshot.expected(),now));
        return true;
    }
    /** Call only after a successful reservation has been broadcast to the client. */
    void ownReservationBroadcast(int currentState){if(state>=0)expectedState=currentState;}
    boolean takeDiscarded(){boolean value=discarded>0;discarded=0;return value;}

    Request take(long now,IntFunction<ItemStack> slots){
        prune(now,slots);
        return pending.pollFirst();
    }
}
