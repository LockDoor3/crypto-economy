package com.sss.cryptoeconomy.teams;

import java.util.*;

public final class TeamRegistryTest {
    private static int checks;
    private static void yes(boolean condition){checks++;if(!condition)throw new AssertionError("Team check "+checks);}
    private static void eq(Object expected,Object actual){yes(Objects.equals(expected,actual));}
    public static void main(String[] args){
        var r=new TeamRegistry();
        UUID a=UUID.randomUUID(),b=UUID.randomUUID(),c=UUID.randomUUID(),d=UUID.randomUUID();
        long t=1000L;
        eq("denied",r.invite(a,"Alice",a,"Alice",t));yes(r.groups().isEmpty());
        eq("denied",r.invite(a,"",b,"Bob",t));yes(r.groups().isEmpty());
        eq("ok",r.invite(a,"Alice",b,"Bob",t));
        var g=r.team(a);yes(g.id().version()==8);eq(a,g.owner());yes(g.research());yes(!g.balance());eq(1,g.members().size());
        var first=r.invites().get(0);eq(b,first.target());eq(g.id(),first.team());
        eq("busy",r.invite(a,"Alice",b,"Bob",t));
        eq("denied",r.accept(c,"Carol",first.id(),t+2));yes(r.team(c)==null);
        eq("denied",r.decline(c,first.id(),false));eq("denied",r.decline(b,first.id(),true));
        eq("ok",r.settings(a,false,true));yes(r.team(a).balance());
        eq("ok",r.accept(b,"Bob",first.id(),t+2));eq(g.id(),r.team(b).id());yes(r.team(b).balance());eq(2,r.team(a).members().size());
        eq("not_found",r.accept(b,"Bob",first.id(),t+3));
        eq("denied",r.settings(b,false,false));eq("denied",r.kick(b,a));eq("denied",r.invite(b,"Bob",c,"Carol",t+3));
        eq("owner",r.leave(a));eq("owner",r.disband(a,true));
        eq("already_member",r.invite(c,"Carol",b,"Bob",t+10000));
        eq("ok",r.invite(a,"Alice",c,"Carol",t+10000));
        var ci=r.invites().get(0);eq("ok",r.invite(d,"Dave",c,"Carol",t+10001));eq(2,r.invites().size());
        var rebuilt=new TeamRegistry(r.revision(),r.groups(),r.invites());eq(r.revision(),rebuilt.revision());eq(r.team(a),rebuilt.team(a));eq(r.invites(),rebuilt.invites());
        eq("ok",rebuilt.accept(c,"Carol",ci.id(),t+10002));eq(3,rebuilt.team(a).members().size());yes(rebuilt.invites().isEmpty());
        eq("ok",rebuilt.leave(b));yes(rebuilt.team(b)==null);eq(2,rebuilt.team(a).members().size());
        eq("ok",rebuilt.kick(a,c));yes(rebuilt.team(c)==null);eq("funded",rebuilt.disband(a,false));eq("ok",rebuilt.disband(a,true));yes(rebuilt.team(a)==null);
        eq("ok",rebuilt.invite(d,"Dave",b,"Bob",t+30000));var pending=rebuilt.invites().get(0);
        eq("expired",rebuilt.accept(b,"Bob",pending.id(),pending.expiresAt()));
        yes(rebuilt.expire(pending.expiresAt()));yes(rebuilt.invites().isEmpty());yes(rebuilt.team(b)==null);
        eq("ok",rebuilt.invite(d,"Dave",b,"Bob",t+400000));eq("ok",rebuilt.decline(b,rebuilt.invites().get(0).id(),false));yes(rebuilt.invites().isEmpty());
        eq("rate_limited",rebuilt.invite(d,"Dave",b,"Bob",t+420000));eq("ok",rebuilt.invite(d,"Dave",b,"Bob",t+430000));eq("ok",rebuilt.decline(d,rebuilt.invites().get(0).id(),true));yes(rebuilt.invites().isEmpty());
        var full=new TeamRegistry();long now=1000;
        for(int i=1;i<TeamRegistry.MAX_MEMBERS;i++){
            UUID member=UUID.randomUUID();eq("ok",full.invite(a,"Alice",member,"Member"+i,now));eq("ok",full.accept(member,"Member"+i,full.invites().get(0).id(),now+1));now+=TeamRegistry.INVITE_WINDOW/TeamRegistry.INVITE_BURST;
        }
        eq(TeamRegistry.MAX_MEMBERS,full.team(a).members().size());eq("full",full.invite(a,"Alice",UUID.randomUUID(),"Extra",now));
        // Distinct friends can be invited immediately; a declined or cancelled pair remains protected.
        var burst=new TeamRegistry();
        eq("ok",burst.invite(a,"Alice",b,"Bob",t));
        eq("ok",burst.invite(a,"Alice",c,"Carol",t));
        UUID bInvite=burst.invites().stream().filter(i->i.target().equals(b)).findFirst().orElseThrow().id();
        eq("ok",burst.decline(b,bInvite,false));
        eq("rate_limited",burst.invite(a,"Alice",b,"Bob",t+TeamRegistry.RETARGET_COOLDOWN-1));
        eq("ok",burst.invite(a,"Alice",b,"Bob",t+TeamRegistry.RETARGET_COOLDOWN));
        bInvite=burst.invites().stream().filter(i->i.target().equals(b)).findFirst().orElseThrow().id();
        eq("ok",burst.decline(a,bInvite,true));
        eq("rate_limited",burst.invite(a,"Alice",b,"Bob",t+TeamRegistry.RETARGET_COOLDOWN+1));
        // A disband/recreate does not reset a target cooldown within the same process.
        eq("ok",burst.disband(a,true));
        eq("rate_limited",burst.invite(a,"Alice",b,"Bob",t+TeamRegistry.RETARGET_COOLDOWN+2));

        var rolling=new TeamRegistry();
        for(int i=0;i<TeamRegistry.INVITE_BURST;i++)eq("ok",rolling.invite(a,"Alice",UUID.randomUUID(),"Target"+i,t));
        eq("rate_limited",rolling.invite(a,"Alice",UUID.randomUUID(),"Extra",t+TeamRegistry.INVITE_WINDOW-1));
        var reloadedBurst=new TeamRegistry(rolling.revision(),rolling.groups(),rolling.invites());
        eq("rate_limited",reloadedBurst.invite(a,"Alice",UUID.randomUUID(),"Extra",t+TeamRegistry.INVITE_WINDOW-1));
        eq("ok",rolling.invite(a,"Alice",UUID.randomUUID(),"Extra",t+TeamRegistry.INVITE_WINDOW));
        eq("ok",reloadedBurst.invite(a,"Alice",UUID.randomUUID(),"Extra",t+TeamRegistry.INVITE_WINDOW));
        var outCap=new TeamRegistry();
        for(int i=0;i<TeamRegistry.MAX_OUTGOING;i++)
            eq("ok",outCap.invite(a,"Alice",UUID.randomUUID(),"Target"+i,t+(i/TeamRegistry.INVITE_BURST)*TeamRegistry.INVITE_WINDOW));
        eq("full",outCap.invite(a,"Alice",UUID.randomUUID(),"Extra",t+3*TeamRegistry.INVITE_WINDOW));
        var inCap=new TeamRegistry();
        for(int i=0;i<TeamRegistry.MAX_INCOMING;i++)eq("ok",inCap.invite(UUID.randomUUID(),"Owner"+i,b,"Bob",t));
        eq("full",inCap.invite(UUID.randomUUID(),"Extra",b,"Bob",t));

        // A preflight candidate must not alter committed settings, invitation or throttle state.
        var provisional=new TeamRegistry();
        eq("ok",provisional.invite(a,"Alice",b,"Bob",t));
        var pendingId=provisional.invites().get(0).id();
        var candidate=provisional.copy();
        eq("ok",candidate.settings(a,false,true));
        eq("ok",candidate.accept(b,"Bob",pendingId,t+1));
        yes(candidate.team(a).balance()&&candidate.team(b)!=null);
        yes(!provisional.team(a).balance()&&provisional.team(b)==null);
        eq(1,provisional.invites().size());
        eq("ok",provisional.decline(b,pendingId,false));
        var cooldownCopy=provisional.copy();
        eq("rate_limited",cooldownCopy.invite(a,"Alice",b,"Bob",t+2));
        eq("rate_limited",provisional.invite(a,"Alice",b,"Bob",t+2));

        // Corrupt persisted state must not create duplicate invitations or an overflowing revision.
        var dirty=new TeamRegistry();
        eq("ok",dirty.invite(a,"Alice",b,"Bob",t));
        var one=dirty.invites().get(0);
        var duplicate=new TeamRegistry.Invite(UUID.randomUUID(),one.team(),one.inviter(),one.target(),one.inviterName(),one.targetName(),one.createdAt(),one.expiresAt());
        try{new TeamRegistry(dirty.revision(),dirty.groups(),List.of(one,duplicate));throw new AssertionError("Duplicate target accepted");}catch(IllegalArgumentException expected){checks++;}
        try{new TeamRegistry(Long.MAX_VALUE,List.of(),List.of());throw new AssertionError("Overflow revision accepted");}catch(IllegalArgumentException expected){checks++;}
        var edge=new TeamRegistry(Long.MAX_VALUE-1,List.of(),List.of());
        eq("ok",edge.invite(a,"Alice",b,"Bob",t));eq("busy",edge.accept(b,"Bob",edge.invites().get(0).id(),t+1));yes(edge.team(b)==null);
        var teams=full.groups();
        try{new TeamRegistry(0,List.of(teams.get(0),teams.get(0)),List.of());throw new AssertionError("Duplicate group accepted");}catch(IllegalArgumentException expected){checks++;}
        try{full.team(a).members().put(UUID.randomUUID(),"Other");throw new AssertionError("Mutable group accepted");}catch(UnsupportedOperationException expected){checks++;}
        System.out.println("Team registry checks: "+checks);
    }
}
