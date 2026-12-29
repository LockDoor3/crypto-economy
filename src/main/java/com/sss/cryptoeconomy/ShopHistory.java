package com.sss.cryptoeconomy;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Display-only projection. Neither evidence nor the groups can authorize wallet operations. */
public final class ShopHistory {
    public static final int LIMIT=100;
    static final int MAX_OPEN_RECEIPTS=65_536, MAX_TOMBS=4096;
    static final long WINDOW_MS=60_000L;
    private ShopHistory(){}
    public record Detail(String item,long quantity) {}
    public record Stamp(UUID receipt,UUID owner,boolean purchase,BigInteger cents,long time) {}
    public record Row(boolean purchase,String item,BigInteger quantity,BigInteger cents,long time) {}
    public record Result(List<Row> purchases,List<Row> sales,boolean partial) {
        public Result { purchases=List.copyOf(purchases); sales=List.copyOf(sales); }
    }
    public record Snapshot(Result current,long sinceBuy,long sinceSell,Map<UUID,Detail> legacy) {}

    /** Only recent committed shop receipts; no per-tick work and no reads of unsynchronized ledger maps. */
    public static final class StampCache {
        private static final int MAX=65_536;
        private final LinkedHashMap<UUID,Stamp> stamps=new LinkedHashMap<>();
        public synchronized void add(Stamp stamp){
            stamps.put(stamp.receipt(),stamp);
            if(stamps.size()>MAX)stamps.remove(stamps.keySet().iterator().next());
        }
        public synchronized Stamp get(UUID receipt){return stamps.get(receipt);}
    }

    static final class Group {
        final String item;
        final long first;
        BigInteger quantity=BigInteger.ZERO,cents=BigInteger.ZERO;
        boolean sealed,incomplete;
        Set<UUID> members=new HashSet<>();
        Group(String item,long first){this.item=item;this.first=first;}
        long end(){return first>Long.MAX_VALUE-WINDOW_MS?Long.MAX_VALUE:first+WINDOW_MS;}
        Row row(boolean buy){return new Row(buy,item,quantity,cents,first);}
    }

    /** Active receipts are exact; a finalized aggregate never accepts a late historical replay. */
    static final class State {
        final boolean purchase;
        final List<Group> groups=new ArrayList<>();
        final Set<UUID> active=new HashSet<>();
        final Map<String,Long> tombs=new HashMap<>();
        long watermark=-1,since=-1,blockedUntil=-1;
        boolean partial;
        State(boolean purchase){this.purchase=purchase;}

        void accept(Stamp stamp,String item,long quantity){
            if(stamp==null||stamp.purchase()!=purchase||stamp.cents().signum()<=0||stamp.time()<0
                    ||quantity<1||item.isBlank()||item.length()>256)return;
            long time=stamp.time();
            if(since<0)since=time;
            if(active.contains(stamp.receipt()))return;
            long oldWatermark=watermark;
            if(time>watermark){
                watermark=time;
                for(Group group:groups)if(!group.sealed&&group.end()<=watermark)seal(group);
                tombs.entrySet().removeIf(t->t.getValue()<=watermark);
            }
            Group target=null;
            for(Group group:groups){
                if(!group.item.equals(item))continue;
                if(time>=group.first&&time<group.end()){
                    // Old valid receipts can reappear through crash recovery. Never count them twice.
                    if(group.sealed||group.incomplete){partial=true;return;}
                    target=group;break;
                }
                if(time<group.first){partial=true;return;}
            }
            if(target==null){
                // A replay of an old event cannot start a second group after its summary was evicted.
                if(time<oldWatermark||time<blockedUntil||time<tombs.getOrDefault(item,-1L)){partial=true;return;}
                target=new Group(item,time);
                groups.add(0,target);
                if(groups.size()>LIMIT){
                    Group evicted=groups.remove(groups.size()-1);
                    if(!evicted.sealed){
                        if(tombs.size()<MAX_TOMBS)tombs.put(evicted.item,evicted.end());
                        else blockedUntil=Math.max(blockedUntil,evicted.end());
                        seal(evicted);
                    }
                }
            }
            if(active.size()>=MAX_OPEN_RECEIPTS){
                // Never publish truncated totals as complete. Financial processing continues.
                target.incomplete=true;partial=true;seal(target);return;
            }
            active.add(stamp.receipt());target.members.add(stamp.receipt());
            target.quantity=target.quantity.add(BigInteger.valueOf(quantity));
            target.cents=target.cents.add(stamp.cents());
        }
        private void seal(Group group){
            active.removeAll(group.members);group.members=Set.of();group.sealed=true;
        }
        List<Row> rows(){
            return groups.stream().filter(g->!g.incomplete&&g.quantity.signum()>0&&g.cents.signum()>0)
                    .map(g->g.row(purchase)).toList();
        }
    }

    /** Older worlds have only sparse item details. Group just proven ledger rows, oldest first. */
    public static Result legacyGroups(List<StampDetail> evidence){
        State buys=new State(true),sales=new State(false);
        var sorted=evidence.stream().sorted(java.util.Comparator.comparingLong(v->v.stamp().time())).toList();
        for(var value:sorted)(value.stamp().purchase()?buys:sales).accept(value.stamp(),value.detail().item(),value.detail().quantity());
        return new Result(buys.rows(),sales.rows(),!evidence.isEmpty()||buys.partial||sales.partial);
    }
    public record StampDetail(Stamp stamp,Detail detail){}
}
