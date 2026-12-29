package com.sss.cryptoeconomy;
import java.math.BigInteger;
import java.util.UUID;
public final class ShopHistoryGroupingTest {
    private static final UUID OWNER=new UUID(7,8);
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    private static ShopHistory.Stamp stamp(long id,long time,boolean buy,BigInteger cents){return new ShopHistory.Stamp(new UUID(9,id),OWNER,buy,cents,time);}
    public static void main(String[] args){
        var state=new ShopHistory.State(true);
        var one=BigInteger.ONE;
        state.accept(stamp(1,1000,true,one),"stone",1);
        state.accept(stamp(2,31_000,true,one),"stone",2);
        state.accept(stamp(3,60_999,true,one),"stone",3);
        state.accept(stamp(3,60_999,true,one),"stone",3);
        check(state.rows().size()==1&&state.rows().get(0).quantity().intValueExact()==6,"Fixed minute includes 59.999 sec, duplicate ignored");
        state.accept(stamp(4,61_000,true,one),"stone",4);
        check(state.rows().size()==2&&state.rows().get(0).quantity().intValueExact()==4,"Exactly 60 sec starts new non-sliding group");
        state.accept(stamp(1,1000,true,one),"stone",1);
        check(state.rows().get(1).quantity().intValueExact()==6,"Late replay cannot alter finalized sum");
        state.accept(stamp(5,61_000,false,one),"stone",5);
        check(state.rows().size()==2,"Opposite direction cannot merge");
        state.accept(stamp(6,61_001,true,one),"dirt",1);
        check(state.rows().size()==3,"Distinct item cannot merge");
        state.accept(stamp(7,9_000_000,true,one),"stone",1);
        check(state.rows().size()==4,"Large time gap starts new group");
        var large=new ShopHistory.State(true);
        large.accept(stamp(1,0,true,one),"stone",Long.MAX_VALUE);
        large.accept(stamp(2,1,true,one),"stone",Long.MAX_VALUE);
        check(large.rows().get(0).quantity().equals(BigInteger.valueOf(Long.MAX_VALUE).multiply(BigInteger.TWO)),"Aggregate quantity never wraps long");
        var dense=new ShopHistory.State(false);
        for(int i=0;i<60_000;i++)dense.accept(stamp(i,i,false,one),"stone",1);
        check(dense.rows().size()==1&&dense.rows().get(0).cents().intValueExact()==60_000,"60,000 sales exact, no raw 100 cap");
        var over=new ShopHistory.State(false);
        for(int i=0;i<=ShopHistory.MAX_OPEN_RECEIPTS;i++)over.accept(stamp(i,1,false,one),"stone",1);
        check(over.partial&&over.rows().isEmpty(),"Extreme overflow explicitly suppresses incomplete total, never misstates it");
        var bounded=new ShopHistory.State(true);
        for(int i=0;i<101;i++)bounded.accept(stamp(i,i,true,one),"item"+i,1);
        check(bounded.rows().size()==100,"100 newest groups");
        bounded.accept(stamp(102,102,true,one),"item0",1);
        check(bounded.rows().stream().noneMatch(r->r.item().equals("item0")),"Evicted active window cannot restart before minute");
        check(bounded.partial,"Dropped active-window evidence acknowledged");
        System.out.println("Fixed-window grouping, idempotency, exact large totals, 60k transactions, limits and late receipt handling passed.");
    }
}
