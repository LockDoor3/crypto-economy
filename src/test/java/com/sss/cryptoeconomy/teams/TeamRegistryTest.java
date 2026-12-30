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

        // Independent, durable setting windows: a successful mutation starts its own timer only.
        var settings=new TeamRegistry();
        eq("ok",settings.invite(a,"Alice",b,"Bob",t));
        var legacy=settings.team(a);
        eq(TeamRegistry.NEVER_CHANGED,legacy.researchChangedAt());eq(TeamRegistry.NEVER_CHANGED,legacy.balanceChangedAt());
        eq(0L,legacy.remaining(true,t));eq(0L,legacy.remaining(false,t));
        eq("denied",settings.settings(b,true,false,t));eq("ok",settings.settings(a,true,false,t));
        eq(t,settings.team(a).researchChangedAt());eq(TeamRegistry.NEVER_CHANGED,settings.team(a).balanceChangedAt());
        eq("ok",settings.settings(a,false,true,t+5)); // different flag can change in the same tick
        eq(t+5,settings.team(a).balanceChangedAt());
        long settingsRevision=settings.revision();
        eq("ok",settings.settings(a,true,false,t+1));eq(settingsRevision,settings.revision());
        eq(t,settings.team(a).researchChangedAt()); // no-op does not renew
        eq("cooldown",settings.settings(a,true,true,t+59_999));eq(1L,settings.team(a).remaining(true,t+59_999));
        eq("cooldown",settings.settings(a,false,false,t+60_004));eq(1L,settings.team(a).remaining(false,t+60_004));
        eq("cooldown",settings.settings(a,true,true,t-1));
        eq(TeamRegistry.SETTING_COOLDOWN,settings.team(a).remaining(true,t-1)); // rollback cannot bypass
        eq(settingsRevision,settings.revision());
        var settingsReload=new TeamRegistry(settings.revision(),settings.groups(),settings.invites());
        eq("cooldown",settingsReload.settings(a,true,true,t+59_999));
        eq("ok",settingsReload.settings(a,true,true,t+60_000));eq(t+60_000,settingsReload.team(a).researchChangedAt());
        eq("cooldown",settingsReload.settings(a,false,false,t+60_004));
        eq("ok",settingsReload.settings(a,false,false,t+60_005));eq(t+60_005,settingsReload.team(a).balanceChangedAt());
        long acceptedResearch=settingsReload.team(a).researchChangedAt(),acceptedBalance=settingsReload.team(a).balanceChangedAt();
        eq("ok",settingsReload.accept(b,"Bob",settingsReload.invites().get(0).id(),t+60_006));
        eq(acceptedResearch,settingsReload.team(a).researchChangedAt());eq(acceptedBalance,settingsReload.team(a).balanceChangedAt());
        eq("denied",settingsReload.settings(b,true,false,t+120_000));
        eq("ok",settingsReload.leave(b));eq(acceptedBalance,settingsReload.team(a).balanceChangedAt());
        yes(settingsReload.updateName(a,"AliceNew"));eq(acceptedResearch,settingsReload.team(a).researchChangedAt());
        // Balance merge uses a copy; failed preflight must not consume the committed cooldown.
        var mergeCandidate=settingsReload.copy();
        eq("ok",mergeCandidate.settings(a,false,true,t+120_005));
        eq(t+120_005,mergeCandidate.team(a).balanceChangedAt());
        eq(acceptedBalance,settingsReload.team(a).balanceChangedAt());yes(!settingsReload.team(a).balance());

        // Personal privacy is opt-in public, survives independent teams and never costs the founder cooldown.
        var privacy=new TeamRegistry();
        yes(privacy.balanceAnonymous(a)&&privacy.balanceAnonymous(b));
        eq("ok",privacy.setAnonymousBalance(a,false));yes(!privacy.balanceAnonymous(a)&&privacy.balanceAnonymous(b));
        long privacyRevision=privacy.revision();eq("ok",privacy.setAnonymousBalance(a,false));eq(privacyRevision,privacy.revision());
        eq("ok",privacy.setAnonymousBalance(b,false));yes(!privacy.balanceAnonymous(a)&&!privacy.balanceAnonymous(b));
        var privacyCopy=privacy.copy();eq("ok",privacyCopy.setAnonymousBalance(a,true));yes(privacyCopy.balanceAnonymous(a)&&!privacy.balanceAnonymous(a));
        eq("ok",privacy.invite(a,"Alice",b,"Bob",t));
        eq("ok",privacy.accept(b,"Bob",privacy.invites().get(0).id(),t+1));
        eq("ok",privacy.settings(a,false,true,t+2));
        eq("ok",privacy.setAnonymousBalance(a,true));yes(privacy.balanceAnonymous(a)&&!privacy.balanceAnonymous(b));
        eq("ok",privacy.leave(b));eq("ok",privacy.disband(a,true));
        yes(privacy.balanceAnonymous(a)&&!privacy.balanceAnonymous(b));
        var privacyReload=new TeamRegistry(privacy.revision(),privacy.groups(),privacy.invites(),new ArrayList<>(privacy.publicBalances()));
        yes(privacyReload.balanceAnonymous(a)&&!privacyReload.balanceAnonymous(b)&&privacyReload.balanceAnonymous(c));
        var legacyPrivacy=new TeamRegistry(privacy.revision(),privacy.groups(),privacy.invites());yes(legacyPrivacy.balanceAnonymous(b));
        eq("ok",privacyReload.setAnonymousBalance(b,true));yes(privacyReload.publicBalances().isEmpty());
        try{new TeamRegistry(1,List.of(),List.of(),List.of(a,a));throw new AssertionError("Duplicate public player accepted");}catch(IllegalArgumentException expected){checks++;}
        try{new TeamRegistry(1,List.of(),List.of(),Collections.nCopies(TeamRegistry.MAX_PUBLIC_BALANCES+1,a));throw new AssertionError("Oversized public list accepted");}catch(IllegalArgumentException expected){checks++;}
        var publicCap=new ArrayList<UUID>();
        for(int i=1;i<=TeamRegistry.MAX_PUBLIC_BALANCES;i++)publicCap.add(new UUID(1,i));
        var fullPrivacy=new TeamRegistry(1,List.of(),List.of(),publicCap);
        eq("full",fullPrivacy.setAnonymousBalance(a,false));eq(1L,fullPrivacy.revision());yes(fullPrivacy.balanceAnonymous(a));
        eq("ok",fullPrivacy.setAnonymousBalance(publicCap.get(0),true));eq("ok",fullPrivacy.setAnonymousBalance(a,false));yes(!fullPrivacy.balanceAnonymous(a));

        // Anonymous targets have precisely one exception: the founder of their actual current team.
        var visibility=new TeamRegistry();
        yes(!visibility.mayViewBalance(a,b)&&!visibility.mayViewBalance(a,a));
        eq("ok",visibility.invite(a,"Alice",b,"Bob",t));
        eq("ok",visibility.invite(a,"Alice",c,"Carol",t));
        var bVisibilityInvite=visibility.invites().stream().filter(i->i.target().equals(b)).findFirst().orElseThrow().id();
        var cVisibilityInvite=visibility.invites().stream().filter(i->i.target().equals(c)).findFirst().orElseThrow().id();
        eq("ok",visibility.accept(b,"Bob",bVisibilityInvite,t+1));
        eq("ok",visibility.accept(c,"Carol",cVisibilityInvite,t+1));
        yes(visibility.mayViewBalance(a,b)&&visibility.mayViewBalance(a,c));
        yes(!visibility.mayViewBalance(c,b)&&!visibility.mayViewBalance(b,a)&&!visibility.mayViewBalance(d,b));
        eq("ok",visibility.setAnonymousBalance(b,false));
        yes(visibility.mayViewBalance(c,b)&&visibility.mayViewBalance(d,b)&&!visibility.mayViewBalance(b,b));
        eq("ok",visibility.setAnonymousBalance(b,true));
        yes(!visibility.mayViewBalance(c,b)&&!visibility.mayViewBalance(d,b)&&visibility.mayViewBalance(a,b));
        eq("ok",visibility.leave(b));yes(!visibility.mayViewBalance(a,b));
        eq("ok",visibility.kick(a,c));yes(!visibility.mayViewBalance(a,c));
        eq("ok",visibility.disband(a,true));yes(!visibility.mayViewBalance(a,b)&&!visibility.mayViewBalance(a,c));
        eq("ok",visibility.setAnonymousBalance(b,false));yes(visibility.mayViewBalance(a,b)&&visibility.mayViewBalance(d,b));

        // Founder chooses initial options atomically, before any invitation is visible.
        for(boolean research:List.of(false,true))for(boolean balance:List.of(false,true)){
            var creation=new TeamRegistry();
            eq("denied",creation.inviteExisting(a,"Alice",b,"Bob",t));eq(0L,creation.revision());
            eq("denied",creation.createInvite(a,"Alice",a,"Alice",t,research,balance));
            yes(creation.team(a)==null&&creation.invites().isEmpty());
            eq("ok",creation.createInvite(a,"Alice",b,"Bob",t,research,balance));
            eq(1L,creation.revision());eq(research,creation.team(a).research());eq(balance,creation.team(a).balance());
            eq(TeamRegistry.NEVER_CHANGED,creation.team(a).researchChangedAt());
            eq(TeamRegistry.NEVER_CHANGED,creation.team(a).balanceChangedAt());
            eq(0L,creation.team(a).remaining(true,t));eq(0L,creation.team(a).remaining(false,t));
            yes(creation.team(b)==null);eq(1,creation.invites().size());
            eq(creation.team(a).id(),creation.invites().get(0).team());
            eq("already_member",creation.createInvite(a,"Alice",c,"Carol",t,!research,!balance));
            eq(1L,creation.revision());eq(research,creation.team(a).research());eq(balance,creation.team(a).balance());
            eq("ok",creation.inviteExisting(a,"Alice",c,"Carol",t));
            eq("ok",creation.accept(b,"Bob",creation.invites().get(0).id(),t+1));
            eq("denied",creation.inviteExisting(b,"Bob",d,"Dave",t+1));
            eq("already_member",creation.createInvite(b,"Bob",d,"Dave",t+1,true,false));
            var loaded=new TeamRegistry(creation.revision(),creation.groups(),creation.invites());
            eq(research,loaded.team(b).research());eq(balance,loaded.team(b).balance());
            eq("ok",loaded.settings(a,true,!research,t+2));eq("ok",loaded.settings(a,false,!balance,t+2));
        }
        var createPreflight=new TeamRegistry();
        eq("ok",createPreflight.invite(c,"Carol",a,"Alice",t));
        var createCandidate=createPreflight.copy();
        eq("ok",createCandidate.createInvite(a,"Alice",b,"Bob",t,true,true));
        yes(createCandidate.team(a).balance()&&createCandidate.team(a).members().size()==1&&createCandidate.team(b)==null);
        yes(createPreflight.team(a)==null&&createPreflight.team(b)==null);eq(1L,createPreflight.revision());
        eq(a,createPreflight.invites().get(0).target());eq(b,createCandidate.invites().get(0).target());
        eq("ok",createPreflight.createInvite(a,"Alice",b,"Bob",t,true,false)); // discarded preflight did not throttle or consume original invitation
        var invalidCreation=new TeamRegistry();eq("ok",invalidCreation.invite(c,"Carol",b,"Bob",t));
        eq("ok",invalidCreation.accept(b,"Bob",invalidCreation.invites().get(0).id(),t+1));
        eq("already_member",invalidCreation.createInvite(a,"Alice",b,"Bob",t+2,true,true));
        yes(invalidCreation.team(a)==null&&invalidCreation.invites().isEmpty());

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
