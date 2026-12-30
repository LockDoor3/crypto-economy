package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.teams.TeamData;
import com.sss.cryptoexchange.economy.GameWallet;
import com.sss.cryptoexchange.economy.TeamWallet;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTest;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

/** A deliberately interrupted state write in the disposable fixture, never a user world. */
@GameTestHolder("crypto_economy")
@PrefixGameTestTemplate(false)
public final class TeamRecoveryGameTest {
    private static BigInteger cents(long n){return BigInteger.valueOf(n);}
    private static void must(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    private static final UUID NONE=new UUID(0,0);
    private static String action(MinecraftServer server,ServerPlayer actor,TeamData.Command command,UUID subject,UUID invitation,boolean value){
        if(command==TeamData.Command.INVITE&&TeamData.team(server,actor.getUUID())==null)
            return TeamData.apply(server,actor,TeamData.Command.CREATE_INVITE,subject,invitation,TeamData.revision(server),true,false);
        return TeamData.apply(server,actor,command,subject,invitation,TeamData.revision(server),value);
    }
    @SuppressWarnings("unchecked")
    private static void evict(MinecraftServer server)throws ReflectiveOperationException{
        for(String fieldName:new String[]{"DATA","PUBLISHED"}){
            var field=TeamData.class.getDeclaredField(fieldName);field.setAccessible(true);
            ((Map<MinecraftServer,?>)field.get(null)).remove(server);
        }
    }
    @GameTest(template="empty",batch="teams_nativeinterruptedmembershipwrite",timeoutTicks=400)
    public static void nativeInterruptedMembershipWrite(GameTestHelper h)throws Exception{
        // A non-directory parent can make even Files.notExists appear conclusive; it is not
        // a trustworthy team-store absence. Test only disposable fixture paths.
        var probe=Files.createTempDirectory("team-unavailable-parent-");
        var blocked=probe.resolve("not-a-directory");Files.writeString(blocked,"fixture");
        try{
            var load=TeamData.class.getDeclaredMethod("loadFile",java.nio.file.Path.class);load.setAccessible(true);
            var merging=TeamData.class.getDeclaredMethod("merging");merging.setAccessible(true);
            var usable=TeamData.class.getDeclaredMethod("usable");usable.setAccessible(true);
            var healthy=load.invoke(null,probe.resolve("teams.dat"));
            must(Boolean.TRUE.equals(usable.invoke(healthy))&&Boolean.FALSE.equals(merging.invoke(healthy)),"Verified absent file in healthy directory is fresh");
            var unknown=load.invoke(null,blocked.resolve("teams.dat"));
            must(Boolean.FALSE.equals(usable.invoke(unknown))&&Boolean.TRUE.equals(merging.invoke(unknown)),"Invalid or inaccessible parent never permits guessed private routing");
        }finally{Files.delete(blocked);Files.delete(probe);}
        var a=TeamFixturePeer.peer(h,"TeamRecoverA");var b=TeamFixturePeer.peer(h,"TeamRecoverB");
        var server=h.getLevel().getServer();UUID owner=a.getUUID(),member=b.getUUID();
        must(GameWallet.change(server,owner,UUID.randomUUID(),BigInteger.ZERO,cents(500)),"Personal seed");
        must("ok".equals(action(server,a,TeamData.Command.INVITE,member,NONE,false)),"Invite");
        must("ok".equals(action(server,b,TeamData.Command.ACCEPT,NONE,TeamData.invites(server,member,true).get(0).id(),false)),"Accept");
        var team=TeamData.team(server,owner).id();
        must("ok".equals(action(server,a,TeamData.Command.SHARE_BALANCE,NONE,NONE,true)),"Enable shared wallet");
        must(GameWallet.balance(server,owner).equals(cents(500)),"Treasury auto-funded");
        must(GameWallet.change(server,owner,UUID.randomUUID(),BigInteger.ZERO,cents(500),null),"Previously pinned personal settlement");
        var file=WorldDataPaths.directory(server.getWorldPath(LevelResource.ROOT)).resolve("teams.dat");
        var incomplete=file.resolveSibling(file.getFileName()+".tmp");
        byte[] before=Files.readAllBytes(file);
        boolean created=false;
        try{
            Files.writeString(incomplete,"fixture interrupted write",StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE);created=true;
            evict(server);
            must(!TeamData.available(server)&&!TeamWallet.routingAvailable(server),"Interrupted membership checkpoint fails closed in multiplayer");
            must(!GameWallet.change(server,owner,UUID.randomUUID(),cents(50),BigInteger.ZERO),"Cannot guess account and debit incorrect funds");
            must(TeamWallet.transfer(server,owner,UUID.randomUUID(),cents(50),true)!=TeamWallet.Result.APPLIED,"Cannot withdraw when membership unavailable");
            must(GameWallet.balance(server,owner,null).equals(cents(500)),"Personal account undamaged");
            must(GameWallet.balance(server,owner,team).equals(cents(500)),"Treasury undamaged");
            server.setSingleplayerProfile(a.getGameProfile());
            must(!TeamData.multiplayer(server)&&!TeamWallet.routingAvailable(server),"Ambiguous interrupted file may contain merge; no new private wallet routing");
            must(!GameWallet.change(server,owner,UUID.randomUUID(),cents(50),BigInteger.ZERO),"Cannot guess new private debit while merge outcome unknown");
            must(GameWallet.change(server,owner,UUID.randomUUID(),cents(50),BigInteger.ZERO,null),"An already pinned personal settlement remains independent");
            must(GameWallet.balance(server,owner,null).equals(cents(450)),"Exact pinned personal debit only");
            must(GameWallet.balance(server,owner,team).equals(cents(500)),"Team parked intact");
        }finally{
            server.setSingleplayerProfile(null);
            if(created)Files.delete(incomplete);
            evict(server);
        }
        must(Arrays.equals(before,Files.readAllBytes(file)),"Original persisted membership bytes never overwritten");
        must(TeamData.available(server)&&TeamData.team(server,member).id().equals(team),"Authoritative group recovered from known-good file");
        must(GameWallet.balance(server,owner).equals(cents(500))&&GameWallet.balance(server,member).equals(cents(500)),"Shared primary account restored exactly");
        must(TeamWallet.snapshot(server,owner).personalCents().equals(cents(450)),"Personal recovery remains separate");
        h.succeed();
    }
}
