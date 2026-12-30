package com.sss.cryptoeconomy.teams;

import java.util.*;

/** Server-thread state machine; deliberately contains no Minecraft, UI or ledger classes. */
final class TeamRegistry {
    static final int MAX_MEMBERS=32, MAX_INCOMING=16, MAX_OUTGOING=32;
    static final long INVITE_LIFETIME=300_000L, RETARGET_COOLDOWN=30_000L, INVITE_WINDOW=60_000L;
    static final int INVITE_BURST=12, MAX_PUBLIC_BALANCES=65_536;
    static final long SETTING_COOLDOWN=60_000L, NEVER_CHANGED=-1L;
    static final UUID NONE=new UUID(0,0);
    record Group(UUID id,UUID owner,boolean research,boolean balance,Map<UUID,String> members,long researchChangedAt,long balanceChangedAt) {
        Group(UUID id,UUID owner,boolean research,boolean balance,Map<UUID,String> members){
            this(id,owner,research,balance,members,NEVER_CHANGED,NEVER_CHANGED);
        }
        Group {
            Objects.requireNonNull(id);Objects.requireNonNull(owner);
            if(id.version()!=8||owner.equals(NONE)||members.isEmpty()||members.size()>MAX_MEMBERS||!members.containsKey(owner)||researchChangedAt<NEVER_CHANGED||balanceChangedAt<NEVER_CHANGED)throw new IllegalArgumentException("Invalid team");
            members.forEach((u,n)->{if(u==null||u.equals(NONE)||u.equals(id)||!validName(n))throw new IllegalArgumentException("Invalid member");});
            members=Collections.unmodifiableMap(new LinkedHashMap<>(members));
        }
        Group withMembers(Map<UUID,String> next){return new Group(id,owner,research,balance,next,researchChangedAt,balanceChangedAt);}
        long remaining(boolean research,long now){return remainingCooldown(research?researchChangedAt:balanceChangedAt,now);}
    }
    record Invite(UUID id,UUID team,UUID inviter,UUID target,String inviterName,String targetName,long createdAt,long expiresAt) {
        Invite {
            if(id==null||team==null||inviter==null||target==null||id.equals(NONE)||team.equals(NONE)||inviter.equals(target)||target.equals(NONE)||inviter.equals(NONE)
                ||!validName(inviterName)||!validName(targetName)||createdAt<0||expiresAt<createdAt||expiresAt-createdAt!=INVITE_LIFETIME)throw new IllegalArgumentException("Invalid invitation");
        }
    }
    private record InvitePair(UUID team,UUID target){}
    private record InviteAttempt(UUID actor,UUID target){}
    private final Map<UUID,Group> groups=new LinkedHashMap<>();
    private final Map<UUID,UUID> membership=new HashMap<>();
    private final Map<UUID,Invite> invitations=new LinkedHashMap<>();
    // Opt-in set only: absent/unknown users are private by default, independent of membership.
    private final Set<UUID> publicBalances=new LinkedHashSet<>();
    private final Map<InviteAttempt,Long> targetCooldown=new HashMap<>();
    private final Map<UUID,ArrayList<Long>> invitationBurst=new HashMap<>();
    private long lastThrottlePrune=Long.MIN_VALUE;
    private long revision;
    TeamRegistry(){}
    TeamRegistry copy(){
        var next=new TeamRegistry();
        next.groups.putAll(groups);next.membership.putAll(membership);next.invitations.putAll(invitations);
        next.publicBalances.addAll(publicBalances);
        next.targetCooldown.putAll(targetCooldown);invitationBurst.forEach((id,times)->next.invitationBurst.put(id,new ArrayList<>(times)));
        next.lastThrottlePrune=lastThrottlePrune;next.revision=revision;return next;
    }
    TeamRegistry(long revision,List<Group> groups,List<Invite> invites){this(revision,groups,invites,List.of());}
    TeamRegistry(long revision,List<Group> groups,List<Invite> invites,List<UUID> publicPlayers){
        if(revision<0||revision==Long.MAX_VALUE)throw new IllegalArgumentException("Invalid revision");
        this.revision=revision;
        if(publicPlayers.size()>MAX_PUBLIC_BALANCES)throw new IllegalArgumentException("Too many public balances");
        for(UUID player:publicPlayers)if(player==null||player.equals(NONE)||!publicBalances.add(player))
            throw new IllegalArgumentException("Invalid duplicate public balance player");
        for(var g:groups){
            if(this.groups.putIfAbsent(g.id(),g)!=null)throw new IllegalArgumentException("Duplicate group ID");
            for(UUID member:g.members().keySet()) if(membership.putIfAbsent(member,g.id())!=null)throw new IllegalArgumentException("Repeated membership");
        }
        var pairs=new HashSet<InvitePair>();
        var perTeam=new HashMap<UUID,Integer>();var perTarget=new HashMap<UUID,Integer>();
        for(var invite:invites){
            var group=this.groups.get(invite.team());
            if(group==null||!group.owner().equals(invite.inviter())||membership.containsKey(invite.target())||!pairs.add(new InvitePair(invite.team(),invite.target()))||this.invitations.putIfAbsent(invite.id(),invite)!=null)
                throw new IllegalArgumentException("Invalid persisted invitation");
            if(perTeam.merge(invite.team(),1,Integer::sum)>MAX_OUTGOING||perTarget.merge(invite.target(),1,Integer::sum)>MAX_INCOMING)throw new IllegalArgumentException("Too many persisted invitations");
            rememberInvite(invite.inviter(),invite.target(),invite.createdAt());
        }
    }
    static boolean validName(String s){return s!=null&&!s.isBlank()&&s.length()<=32&&s.chars().noneMatch(Character::isISOControl);}
    long revision(){return revision;}
    Group team(UUID player){var id=membership.get(player);return id==null?null:groups.get(id);}
    Group group(UUID id){return groups.get(id);}
    List<Group> groups(){return List.copyOf(groups.values());}
    List<Invite> invites(){return List.copyOf(invitations.values());}
    Set<UUID> publicBalances(){return Set.copyOf(publicBalances);}
    boolean balanceAnonymous(UUID actor){return actor==null||!publicBalances.contains(actor);}
    boolean mayViewBalance(UUID viewer,UUID target){
        if(viewer==null||target==null||viewer.equals(target)||viewer.equals(NONE)||target.equals(NONE))return false;
        if(!balanceAnonymous(target))return true;
        var group=team(target);
        return group!=null&&group.owner().equals(viewer);
    }
    String setAnonymousBalance(UUID actor,boolean anonymous){
        if(revision==Long.MAX_VALUE)return "busy";
        if(actor==null||actor.equals(NONE))return "denied";
        if(balanceAnonymous(actor)==anonymous)return "ok";
        if(anonymous)publicBalances.remove(actor);
        else{
            if(publicBalances.size()>=MAX_PUBLIC_BALANCES)return "full";
            publicBalances.add(actor);
        }
        changed();return "ok";
    }
    private void changed(){revision=Math.incrementExact(revision);}
    private static UUID teamId(){
        UUID r=UUID.randomUUID();return new UUID((r.getMostSignificantBits()&~0xf000L)|0x8000L,r.getLeastSignificantBits());
    }
    private void rememberInvite(UUID actor,UUID target,long now){
        targetCooldown.merge(new InviteAttempt(actor,target),now,Math::max);
        invitationBurst.computeIfAbsent(actor,ignored->new ArrayList<>()).add(now);
    }
    private static boolean recent(long now,long at,long window){return now>=at&&now-at<window;}
    private void pruneThrottle(long now){
        // Bounded in-memory history; repeated snapshot polls do not scan it each time or write it.
        if(lastThrottlePrune!=Long.MIN_VALUE&&recent(now,lastThrottlePrune,1000L))return;
        lastThrottlePrune=now;
        targetCooldown.entrySet().removeIf(e->!recent(now,e.getValue(),RETARGET_COOLDOWN));
        invitationBurst.values().removeIf(times->{times.removeIf(at->!recent(now,at,INVITE_WINDOW));return times.isEmpty();});
    }
    boolean expire(long now){
        if(revision==Long.MAX_VALUE)return false;
        boolean removed=invitations.values().removeIf(i->now<i.createdAt()||now>=i.expiresAt());
        pruneThrottle(now);
        if(removed)changed();
        return removed;
    }
    // Compatibility helper for pure registry callers: default creation only when teamless.
    String invite(UUID actor,String actorName,UUID target,String targetName,long now){
        return inviteInternal(actor,actorName,target,targetName,now,true,false);
    }
    String createInvite(UUID actor,String actorName,UUID target,String targetName,long now,boolean research,boolean balance){
        if(team(actor)!=null)return "already_member";
        return inviteInternal(actor,actorName,target,targetName,now,research,balance);
    }
    String inviteExisting(UUID actor,String actorName,UUID target,String targetName,long now){
        if(team(actor)==null)return "denied";
        return inviteInternal(actor,actorName,target,targetName,now,true,false);
    }
    private String inviteInternal(UUID actor,String actorName,UUID target,String targetName,long now,boolean initialResearch,boolean initialBalance){
        if(revision==Long.MAX_VALUE)return "busy";
        if(actor==null||target==null||actor.equals(target)||target.equals(NONE)||actor.equals(NONE)||!validName(actorName)||!validName(targetName))return "denied";
        if(team(target)!=null)return "already_member";
        var g=team(actor);
        final var existing=g;
        if(g!=null&&!g.owner().equals(actor))return "denied";
        if(g!=null&&g.members().size()>=MAX_MEMBERS)return "full";
        if(g!=null&&invitations.values().stream().anyMatch(i->i.team().equals(existing.id())&&i.target().equals(target)))return "busy";
        if(invitations.values().stream().filter(i->i.target().equals(target)).count()>=MAX_INCOMING)return "full";
        if(g!=null&&invitations.values().stream().filter(i->i.team().equals(existing.id())).count()>=MAX_OUTGOING)return "full";
        if(now<0||now>Long.MAX_VALUE-INVITE_LIFETIME)return "denied";
        pruneThrottle(now);
        var last=targetCooldown.get(new InviteAttempt(actor,target));
        if(last!=null&&recent(now,last,RETARGET_COOLDOWN))return "rate_limited";
        var times=invitationBurst.get(actor);
        if(times!=null){
            // Exact rolling boundary even between global pruning passes.
            times.removeIf(at->!recent(now,at,INVITE_WINDOW));
            if(times.size()>=INVITE_BURST)return "rate_limited";
        }
        if(g==null){
            UUID id;do{id=teamId();}while(groups.containsKey(id)||membership.containsKey(id)||id.equals(actor)||id.equals(target));
            g=new Group(id,actor,initialResearch,initialBalance,Map.of(actor,actorName));
            groups.put(id,g);membership.put(actor,id);
            // Becoming founder makes all other teams' outstanding invitations invalid.
            invitations.values().removeIf(i->i.target().equals(actor));
        }
        UUID id;do{id=UUID.randomUUID();}while(invitations.containsKey(id));
        invitations.put(id,new Invite(id,g.id(),actor,target,actorName,targetName,now,now+INVITE_LIFETIME));
        rememberInvite(actor,target,now);changed();return "ok";
    }
    String accept(UUID actor,String name,UUID id,long now){
        if(revision==Long.MAX_VALUE)return "busy";
        var invite=invitations.get(id);
        if(invite==null)return "not_found";
        if(!invite.target().equals(actor))return "denied";
        if(now<invite.createdAt()||now>=invite.expiresAt())return "expired";
        if(team(actor)!=null)return "already_member";
        var g=groups.get(invite.team());
        if(g==null||!g.owner().equals(invite.inviter()))return "expired";
        if(g.members().size()>=MAX_MEMBERS)return "full";
        if(!validName(name))return "denied";
        var members=new LinkedHashMap<>(g.members());members.put(actor,name);
        groups.put(g.id(),g.withMembers(members));membership.put(actor,g.id());
        invitations.values().removeIf(i->i.target().equals(actor));
        changed();return "ok";
    }
    String decline(UUID actor,UUID id,boolean cancel){
        if(revision==Long.MAX_VALUE)return "busy";
        var i=invitations.get(id);
        if(i==null)return "not_found";
        if(!(cancel?i.inviter():i.target()).equals(actor))return "denied";
        invitations.remove(id);changed();return "ok";
    }
    String leave(UUID actor){
        if(revision==Long.MAX_VALUE)return "busy";
        var g=team(actor);
        if(g==null)return "not_found";
        if(g.owner().equals(actor))return "owner";
        remove(g,actor);return "ok";
    }
    String kick(UUID actor,UUID target){
        if(revision==Long.MAX_VALUE)return "busy";
        var g=team(actor);
        if(g==null||!g.owner().equals(actor)||target.equals(actor))return "denied";
        if(!g.members().containsKey(target))return "not_found";
        remove(g,target);return "ok";
    }
    private void remove(Group g,UUID target){
        var members=new LinkedHashMap<>(g.members());members.remove(target);
        groups.put(g.id(),g.withMembers(members));membership.remove(target);
        changed();
    }
    private static long remainingCooldown(long last,long now){
        if(last==NEVER_CHANGED)return 0L;
        // A backward wall-clock adjustment cannot grant a fresh change.
        if(now<last)return SETTING_COOLDOWN;
        return Math.max(0L,SETTING_COOLDOWN-(now-last));
    }
    String settings(UUID actor,boolean research,boolean enabled){return settings(actor,research,enabled,System.currentTimeMillis());}
    String settings(UUID actor,boolean research,boolean enabled,long now){
        if(revision==Long.MAX_VALUE)return "busy";
        var g=team(actor);
        if(g==null||!g.owner().equals(actor))return "denied";
        if((research?g.research():g.balance())==enabled)return "ok";
        if(now<0)return "denied";
        if(g.remaining(research,now)>0L)return "cooldown";
        groups.put(g.id(),new Group(g.id(),g.owner(),research?enabled:g.research(),research?g.balance():enabled,g.members(),
            research?now:g.researchChangedAt(),research?g.balanceChangedAt():now));
        changed();return "ok";
    }
    String disband(UUID actor,boolean safe){
        if(revision==Long.MAX_VALUE)return "busy";
        var g=team(actor);
        if(g==null||!g.owner().equals(actor))return "denied";
        if(g.members().size()!=1)return "owner";
        if(!safe)return "funded";
        groups.remove(g.id());membership.remove(actor);invitations.values().removeIf(i->i.team().equals(g.id()));
        changed();return "ok";
    }
    boolean updateName(UUID actor,String name){
        if(revision==Long.MAX_VALUE)return false;
        var g=team(actor);
        if(g==null||!validName(name)||name.equals(g.members().get(actor)))return false;
        var members=new LinkedHashMap<>(g.members());members.put(actor,name);
        groups.put(g.id(),g.withMembers(members));
        changed();return true;
    }
}
