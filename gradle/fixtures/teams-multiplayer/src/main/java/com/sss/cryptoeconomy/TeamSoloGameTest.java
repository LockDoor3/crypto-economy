package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.teams.TeamData;
import com.sss.cryptoexchange.economy.GameWallet;
import com.sss.cryptoexchange.economy.TeamWallet;
import java.math.BigInteger;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Verify native server mode transitions without opening a graphical client.
 * The private host flag is temporary and uses a separate test environment/batch. */
public final class TeamSoloGameTest {
    private static BigInteger cents(long n){return BigInteger.valueOf(n);}
    private static void must(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    private static final UUID NONE=new UUID(0,0);
    private static String action(MinecraftServer server,ServerPlayer actor,TeamData.Command command,UUID subject,UUID invitation,boolean value){
        return TeamData.apply(server,actor,command,subject,invitation,TeamData.revision(server),value);
    }
    public static void nativePrivateMode(GameTestHelper h)throws Exception{
        var a=TeamFixturePeer.peer(h,"TeamSoloOwner");var b=TeamFixturePeer.peer(h,"TeamSoloFriend");
        var server=h.getLevel().getServer();UUID owner=a.getUUID(),member=b.getUUID();
        must(!server.isSingleplayer()&&TeamData.multiplayer(server),"Fixture starts as real server context");
        must(GameWallet.change(server,owner,UUID.randomUUID(),BigInteger.ZERO,cents(5000)),"Personal founder seed");
        must(GameWallet.change(server,member,UUID.randomUUID(),BigInteger.ZERO,cents(2000)),"Personal member seed");
        must("ok".equals(action(server,a,TeamData.Command.INVITE,member,NONE,false)),"Invite");
        must("ok".equals(action(server,b,TeamData.Command.ACCEPT,NONE,TeamData.invites(server,member,true).getFirst().id(),false)),"Accept");
        var team=TeamData.team(server,owner).id();
        must("ok".equals(action(server,a,TeamData.Command.SHARE_BALANCE,NONE,NONE,true)),"Enable balance");
        must(TeamWallet.transfer(server,owner,UUID.randomUUID(),cents(1000),false)==TeamWallet.Result.APPLIED,"Fund treasury");
        must(GameWallet.balance(server,owner).equals(cents(1000))&&GameWallet.balance(server,member).equals(cents(1000)),"Both use shared account on server");
        try {
            // GameTestServer is unpublished: setting the actual native host profile creates private-singleplayer policy.
            server.setSingleplayerProfile(a.getGameProfile());
            must(server.isSingleplayer()&&!server.isPublished()&&!TeamData.multiplayer(server),"Private host mode");
            TeamData.get(server);
            must(TeamData.effectiveAvailable(server),"Private individual economy remains available");
            must(TeamData.team(server,owner).id().equals(team)&&TeamData.effectiveTeam(server,owner)==null,"Persisted team preserved but inactive");
            must(TeamData.researchMembers(server,member).equals(java.util.List.of(member)),"Private study is personal");
            must(!"ok".equals(action(server,a,TeamData.Command.SHARE_BALANCE,NONE,NONE,false)),"Cannot mutate Teams in private mode");
            must(GameWallet.balance(server,owner).equals(cents(4000))&&GameWallet.balance(server,member).equals(cents(2000)),"Private main account is personal");
            must(GameWallet.change(server,owner,UUID.randomUUID(),cents(100),BigInteger.ZERO),"Personal gameplay during private mode");
            must(GameWallet.balance(server,owner).equals(cents(3900)),"Only personal money spent");
        } finally {
            server.setSingleplayerProfile(null);
            TeamData.get(server);
        }
        must(TeamData.multiplayer(server)&&TeamData.team(server,owner).id().equals(team),"Shared state resumes without migration");
        must(TeamData.researchMembers(server,member).contains(owner),"Group study restored");
        must(GameWallet.balance(server,owner).equals(cents(1000))&&GameWallet.balance(server,member).equals(cents(1000)),"Treasury parked intact on private world");
        must(TeamWallet.snapshot(server,owner).personalCents().equals(cents(3900))&&TeamWallet.snapshot(server,member).personalCents().equals(cents(2000)),"Individual money retained");
        h.succeed();
    }
}
