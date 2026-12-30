package com.sss.cryptoeconomy;

import java.util.Objects;
import java.util.UUID;

/** Small server-thread-only coalescer. One worker read; newest queued view wins.
 * A periodic refresh cannot erase a pending action result for the same menu session. */
final class TeamSnapshotFlight {
    record Scope(int menu,UUID session,long revision,UUID team){
        boolean sameMenu(Scope other){return menu==other.menu&&Objects.equals(session,other.session);}
    }
    record Request(Scope scope,String result){}
    private final Request initial;
    private Request pending;
    private boolean suppressed;
    TeamSnapshotFlight(Scope scope,String result){initial=new Request(scope,result);}
    Request initial(){return initial;}
    Request pending(){return pending;}
    boolean suppressed(){return suppressed;}
    void queue(Scope scope,String result){
        if(!suppressed&&pending==null&&initial.scope().equals(scope)&&result.isEmpty())return;
        Request previous=pending==null?initial:pending;
        String keep=(!suppressed||pending!=null)&&previous.scope().sameMenu(scope)?previous.result():"";
        pending=new Request(scope,result.isEmpty()?keep:result);
    }
    /** A teamless/immediate response supersedes any queued or original read. */
    void suppress(){
        suppressed=true;pending=null;
    }
}
