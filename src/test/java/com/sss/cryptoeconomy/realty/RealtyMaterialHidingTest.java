package com.sss.cryptoeconomy.realty;

import java.util.List;
import java.util.Set;
import java.util.ArrayList;

/** Pure regression: actual selection state shared by place/quote, not just visibility of list rows. */
public final class RealtyMaterialHidingTest {
    private static int assertions;
    static void check(boolean ok,String message){assertions++;if(!ok)throw new AssertionError(message);}
    public static void main(String[] args) {
        for(Long cents:new Long[]{null,0L,12L})for(boolean locked:new boolean[]{false,true}){
            boolean unavailable=cents==null||locked;
            check(RealtyMaterialHiding.unavailable(cents,locked)==unavailable,"price OR research; zero is priced");
            for(boolean selectable:new boolean[]{false,true})for(boolean hidden:new boolean[]{false,true}){
                check(RealtyMaterialHiding.bulkEligible(cents,locked,selectable,hidden)==(unavailable&&selectable&&!hidden),
                        "unknown/protected rows never selectable; existing manual hides not owned");
            }
        }
        var state=new RealtyMaterialHiding<String>();
        var authoritative=state.hidden(); // Same live read-only view as placement quote and encode.
        state.toggle("manual",1024);state.toggle("old",1024);
        var candidates=List.of("manual","pot+plant","pot+plant","stone","heads");
        check(state.toggleBulk(candidates,1024)&&state.bulk(),"click on");
        check(authoritative.equals(Set.of("manual","old","pot+plant","stone","heads")),"dedup matching parts and keep manual");
        check(state.toggleBulk(List.of(),1024)&&!state.bulk(),"click off");
        check(authoritative.equals(Set.of("manual","old")),"exact prior snapshot");
        state.toggleBulk(candidates,1024);
        state.toggle("old",1024);                // old manual, explicitly restored
        state.toggle("pot+plant",1024);          // exempt one auto key
        state.toggle("stone",1024);state.toggle("stone",1024); // explicit hide replaces auto hide
        state.toggle("new manual",1024);         // unrelated newly hidden
        state.toggleBulk(List.of(),1024);
        check(authoritative.equals(Set.of("manual","stone","new manual")),"all later manual choices survive");
        var wire=new RealtyMaterialHiding<Integer>();var ids=new ArrayList<Integer>();
        for(int i=1;i<=1024;i++)ids.add(i);
        wire.toggle(0,1024);
        check(!wire.toggleBulk(ids,1024)&&!wire.bulk()&&wire.hidden().equals(Set.of(0)),"overflow is all-or-nothing");
        ids.remove(ids.size()-1);
        check(wire.toggleBulk(ids,1024)&&wire.hidden().size()==1024,"exact wire cap accepted");
        check(!wire.toggle(1025,1024)&&wire.hidden().size()==1024,"individual click cannot overrun bulk cap");
        check(wire.toggleBulk(List.of(),1024)&&wire.hidden().equals(Set.of(0)),"undo capped selection");
        for(int viewport=260;viewport<=1600;viewport++){
            int width=Math.min(610,viewport-18),x=(viewport-width)/2;
            var footer=RealtyMaterialHiding.Footer.of(x,width);
            check(footer.backX()==x+8 && footer.bookmarkX()+footer.actionWidth()==x+width-8,"symmetric padding");
            check(footer.bulkX()>=footer.backX()+footer.backWidth()+4
                    && footer.bookmarkX()-footer.bulkX()-footer.actionWidth()==4,"neighbor gutter; no overlap");
            check(footer.actionWidth()>=68 && footer.actionWidth()%4==0 && footer.backWidth()%4==0,"compact labels and grid widths");
        }
        System.out.println("Materials visibility/footer: "+assertions+" checks passed.");
    }
}
