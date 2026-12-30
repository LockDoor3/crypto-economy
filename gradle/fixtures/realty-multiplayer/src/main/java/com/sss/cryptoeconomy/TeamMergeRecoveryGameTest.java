package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.teams.TeamData;
import com.sss.cryptoexchange.economy.GameWallet;
import com.sss.cryptoexchange.economy.TeamWallet;
import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTest;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Durable two-file crash boundaries without production injection hooks or user saves. */
@GameTestHolder("crypto_economy")
@PrefixGameTestTemplate(false)
public final class TeamMergeRecoveryGameTest {
    private static BigInteger cents(long n){return BigInteger.valueOf(n);}
    private static void must(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    private static final UUID NONE=new UUID(0,0);
    private static String action(MinecraftServer server,ServerPlayer actor,TeamData.Command command,UUID subject,UUID invitation,boolean value){
        if(command==TeamData.Command.INVITE&&TeamData.team(server,actor.getUUID())==null)
            return TeamData.apply(server,actor,TeamData.Command.CREATE_INVITE,subject,invitation,TeamData.revision(server),true,false);
        return TeamData.apply(server,actor,command,subject,invitation,TeamData.revision(server),value);
    }
    private static java.lang.reflect.Field field(Class<?> owner,String name)throws Exception{
        var f=owner.getDeclaredField(name);f.setAccessible(true);return f;
    }
    private static java.lang.reflect.Method method(Class<?> owner,String name,Class<?>... params)throws Exception{
        var m=owner.getDeclaredMethod(name,params);m.setAccessible(true);return m;
    }
    @SuppressWarnings("unchecked")
    private static void evict(MinecraftServer server)throws Exception{
        for(String name:List.of("DATA","PUBLISHED"))((Map<MinecraftServer,?>)field(TeamData.class,name).get(null)).remove(server);
    }
    /** Emulate crash immediately after the fsynced intent replaces the membership file. */
    private static UUID persistIntent(MinecraftServer server,UUID owner,UUID team,List<UUID> members)throws Exception{
        var data=TeamData.get(server);
        var registry=field(TeamData.class,"registry");var old=registry.get(data);
        var proposed=method(old.getClass(),"copy").invoke(old);
        must("ok".equals(method(old.getClass(),"settings",UUID.class,boolean.class,boolean.class).invoke(proposed,owner,false,true)),"Proposed ON");
        var type=Class.forName("com.sss.cryptoeconomy.teams.TeamData$MergeIntent");
        var ctor=type.getDeclaredConstructor(UUID.class,UUID.class,List.class);ctor.setAccessible(true);
        UUID id=UUID.randomUUID();registry.set(data,proposed);
        field(TeamData.class,"pending").set(data,ctor.newInstance(id,team,members));
        method(TeamData.class,"persist").invoke(data);
        method(TeamData.class,"publish",MinecraftServer.class).invoke(data,server);
        return id;
    }
    private static void recover(MinecraftServer server)throws Exception{
        evict(server);
        var data=TeamData.get(server);
        must(TeamData.mergePending(server)&&!TeamWallet.routingAvailable(server),"Pending intent loaded but not published as usable");
        must(Boolean.TRUE.equals(method(TeamData.class,"retryMerge",MinecraftServer.class).invoke(data,server)),"Durable retry resolved");
        must(!TeamData.mergePending(server)&&TeamWallet.routingAvailable(server),"Only completed merge publishes");
    }
    @GameTest(template="empty",batch="teams_nativeinterruptedmerge",timeoutTicks=400)
    public static void nativeInterruptedMerge(GameTestHelper h)throws Exception{
        var a=TeamFixturePeer.peer(h,"TeamMergeRecoverA");var b=TeamFixturePeer.peer(h,"TeamMergeRecoverB");
        var server=a.server;UUID owner=a.getUUID(),member=b.getUUID();
        must(GameWallet.change(server,owner,UUID.randomUUID(),BigInteger.ZERO,cents(1000)),"Personal founder");
        must(GameWallet.change(server,member,UUID.randomUUID(),BigInteger.ZERO,cents(300)),"Personal member");
        must("ok".equals(action(server,a,TeamData.Command.INVITE,member,NONE,false)),"Invite");
        must("ok".equals(action(server,b,TeamData.Command.ACCEPT,NONE,TeamData.invites(server,member,true).get(0).id(),false)),"Accept");
        var team=TeamData.team(server,owner).id();var members=List.of(owner,member);

        persistIntent(server,owner,team,members);
        must(TeamData.mergePending(server)&&!TeamWallet.routingAvailable(server),"No new funding while intent is pending");
        must(!GameWallet.change(server,owner,UUID.randomUUID(),cents(50),BigInteger.ZERO),"New player debit denied during transition");
        // A pinned legacy settlement may still be completed on the original personal account.
        must(GameWallet.change(server,owner,UUID.randomUUID(),BigInteger.ZERO,cents(100),null),"Old personal settlement allowed");
        try{
            server.setSingleplayerProfile(a.getGameProfile());
            must(!TeamData.multiplayer(server)&&!TeamWallet.routingAvailable(server),"Private mode cannot bypass pending merge");
            must(!GameWallet.change(server,owner,UUID.randomUUID(),cents(1),BigInteger.ZERO),"Private new debit denied");
        }finally{server.setSingleplayerProfile(null);}
        must(GameWallet.balance(server,owner,null).equals(cents(1100))&&GameWallet.balance(server,owner,team).signum()==0,"No partial ledger debit before merge");
        recover(server);
        must(GameWallet.balance(server,owner).equals(cents(1400))&&GameWallet.balance(server,member).equals(cents(1400)),"First crash boundary recovered exact combined amount");
        must(GameWallet.balance(server,owner,null).signum()==0&&GameWallet.balance(server,member,null).signum()==0,"Personal funds pooled once");

        must("cooldown".equals(action(server,a,TeamData.Command.SHARE_BALANCE,NONE,NONE,false)),"Recovered cooldown remains authoritative");
        TeamFixturePeer.expireSettingCooldown(server,owner,false);
        must("ok".equals(action(server,a,TeamData.Command.SHARE_BALANCE,NONE,NONE,false)),"Disable sharing");
        must(GameWallet.balance(server,owner,team).equals(cents(1400)),"No automatic redistribution");
        must(GameWallet.change(server,owner,UUID.randomUUID(),BigInteger.ZERO,cents(400)),"New personal founder funds");
        must(GameWallet.change(server,member,UUID.randomUUID(),BigInteger.ZERO,cents(200)),"New personal member funds");
        TeamFixturePeer.expireSettingCooldown(server,owner,false);
        UUID second=persistIntent(server,owner,team,members);
        must(TeamWallet.merge(server,second,team,members)==TeamWallet.Result.APPLIED,"Crash after ledger commit, before marker removed");
        must(GameWallet.balance(server,owner,team).equals(cents(2000)),"Second pool applied once");
        must(GameWallet.change(server,owner,UUID.randomUUID(),BigInteger.ZERO,cents(50),null),"Pinned credit after ledger merge");
        recover(server);
        must(GameWallet.balance(server,owner).equals(cents(2000))&&GameWallet.balance(server,member).equals(cents(2000)),"Replay did not pool twice or sweep later pinned credit");
        must(GameWallet.balance(server,owner,null).equals(cents(50))&&GameWallet.balance(server,member,null).signum()==0,"Later pinned funds remain original personal money");
        evict(server);
        must(TeamData.team(server,owner).sharedBalance()&&!TeamData.mergePending(server),"Final durable marker cleared");
        must(GameWallet.balance(server,owner).equals(cents(2000)),"Final reload retains exact total");
        must("ok".equals(action(server,b,TeamData.Command.LEAVE,NONE,NONE,false)),"Member leaves before disband");
        var data=TeamData.get(server);var type=Class.forName("com.sss.cryptoeconomy.teams.TeamData$DisbandIntent");
        var ctor=type.getDeclaredConstructor(UUID.class,UUID.class,UUID.class);ctor.setAccessible(true);
        UUID close=UUID.randomUUID();field(TeamData.class,"pendingDisband").set(data,ctor.newInstance(close,team,owner));
        method(TeamData.class,"persist").invoke(data);method(TeamData.class,"publish",MinecraftServer.class).invoke(data,server);
        evict(server);data=TeamData.get(server);
        must(TeamData.mergePending(server)&&!TeamWallet.routingAvailable(server),"Durable disband marker blocks new funding before journal");
        must(TeamWallet.disband(server,close,team,owner)==TeamWallet.Result.APPLIED,"Crash after disband ledger commit before registry remove");
        must(GameWallet.balance(server,owner,null).equals(cents(2050)),"Founder received treasury exactly once");
        evict(server);data=TeamData.get(server);
        must(TeamData.mergePending(server)&&!TeamWallet.routingAvailable(server),"Restored pending disband remains unpublished");
        must(Boolean.TRUE.equals(method(TeamData.class,"retryDisband",MinecraftServer.class).invoke(data,server)),"Exact disband replay removes group");
        must(GameWallet.balance(server,owner,null).equals(cents(2050)),"No double payout on recovery");
        evict(server);must(!TeamData.mergePending(server)&&TeamData.team(server,owner)==null,"Final disband persisted");
        h.succeed();
    }
}
