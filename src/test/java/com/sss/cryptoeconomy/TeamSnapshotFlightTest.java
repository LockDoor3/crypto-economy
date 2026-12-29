package com.sss.cryptoeconomy;

import java.util.UUID;

/** Exercises periodic refresh coalescing, latest action status, and explicit session replacement. */
public final class TeamSnapshotFlightTest {
    private static int n;
    private static void check(boolean ok){n++;if(!ok)throw new AssertionError("snapshot flight "+n);}
    public static void main(String[] args){
        UUID session=UUID.randomUUID(),team=UUID.randomUUID(),other=UUID.randomUUID();
        var a=new TeamSnapshotFlight.Scope(12,session,1,team);
        var b=new TeamSnapshotFlight.Scope(12,session,2,team);
        var c=new TeamSnapshotFlight.Scope(12,session,3,other);
        var d=new TeamSnapshotFlight.Scope(13,UUID.randomUUID(),3,other);
        var f=new TeamSnapshotFlight(a,"ok");
        for(int i=0;i<100;i++)f.queue(a,"");
        check(f.pending()==null);
        f.queue(a,"denied");
        check(f.pending().scope().equals(a));
        check(f.pending().result().equals("denied"));
        f.queue(a,"");check(f.pending().result().equals("denied"));
        f.queue(b,"");check(f.pending().scope().equals(b));check(f.pending().result().equals("denied"));
        f.queue(c,"busy");check(f.pending().scope().equals(c));check(f.pending().result().equals("busy"));
        f.queue(d,"");check(f.pending().scope().equals(d));check(f.pending().result().isEmpty());
        f.suppress();check(f.suppressed());check(f.pending()==null);
        f.queue(d,"ok");check(f.pending().scope().equals(d));check(f.pending().result().equals("ok"));
        f.queue(d,"");check(f.pending().result().equals("ok"));
        var expiry=new TeamSnapshotFlight(a,"ok");
        expiry.queue(b,"");check(expiry.pending().scope().equals(b));check(expiry.pending().result().equals("ok"));
        System.out.println("Team snapshot flight checks: "+n);
    }
}
