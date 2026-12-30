package com.sss.cryptoexchange.economy;

import com.sss.cryptoeconomy.TeamFixturePeer;
import com.sss.cryptoeconomy.teams.TeamData;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Native players, durable membership, primary USDT, real serial journal and pinned market order. */
@net.neoforged.neoforge.gametest.GameTestHolder("crypto_economy")
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class TeamExchangeGameTest {
    private static final UUID NONE=new UUID(0,0);
    private static BigDecimal d(String x){return new BigDecimal(x);}
    private static BigInteger cents(long n){return BigInteger.valueOf(n);}
    private static void must(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    private static void amount(String expected,BigDecimal actual){must(d(expected).compareTo(actual)==0,expected+" != "+actual);}
    private static String action(MinecraftServer server,ServerPlayer actor,TeamData.Command command,UUID subject,UUID invitation,boolean value){
        if(command==TeamData.Command.INVITE&&TeamData.team(server,actor.getUUID())==null)
            return TeamData.apply(server,actor,TeamData.Command.CREATE_INVITE,subject,invitation,TeamData.revision(server),true,false);
        return TeamData.apply(server,actor,command,subject,invitation,TeamData.revision(server),value);
    }
    @net.minecraft.gametest.framework.GameTest(template="empty",batch="teamexchangegametest",timeoutTicks=400)
    public static void nativeSharedExchange(GameTestHelper h)throws Exception{
        var a=TeamFixturePeer.peer(h,"EcoExchangeOwner");var b=TeamFixturePeer.peer(h,"EcoExchangePeer");
        var c=TeamFixturePeer.peer(h,"EcoExchangeNew");
        var server=a.level().getServer();UUID owner=a.getUUID(),member=b.getUUID(),newcomer=c.getUUID();
        must(GameWallet.change(server,owner,UUID.randomUUID(),BigInteger.ZERO,cents(10000)),"Founder personal seed");
        must(GameWallet.change(server,member,UUID.randomUUID(),BigInteger.ZERO,cents(5000)),"Member personal seed");
        must(GameWallet.change(server,newcomer,UUID.randomUUID(),BigInteger.ZERO,cents(2500)),"Newcomer personal seed");
        must("ok".equals(action(server,a,TeamData.Command.INVITE,member,NONE,false)),"Invite native peer");
        var invite=TeamData.invites(server,member,true).getFirst().id();
        must("ok".equals(action(server,b,TeamData.Command.ACCEPT,NONE,invite,false)),"Accept invite");
        must("ok".equals(action(server,a,TeamData.Command.SHARE_BALANCE,NONE,NONE,true)),"Enable common balance");
        var team=TeamWallet.activeShopTeam(server,member);
        must(team!=null&&team.equals(TeamWallet.activeShopTeam(server,owner)),"Both authorize same treasury");
        must(GameWallet.balance(server,owner).equals(cents(15000))&&GameWallet.balance(server,member).equals(cents(15000)),"Enable merges both accumulated free personal balances");
        must(TeamWallet.snapshot(server,owner).personalCents().signum()==0&&TeamWallet.snapshot(server,member).personalCents().signum()==0,"Merged personal balances no longer duplicated");
        must("ok".equals(action(server,a,TeamData.Command.INVITE,newcomer,NONE,false)),"Invite while shared balance ON");
        must("ok".equals(action(server,c,TeamData.Command.ACCEPT,NONE,TeamData.invites(server,newcomer,true).getFirst().id(),false)),"Newcomer accepts active shared balance");
        must(GameWallet.balance(server,owner).equals(cents(17500))&&GameWallet.balance(server,newcomer).equals(cents(17500)),"Newcomer free funds merge on acceptance");
        must(TeamWallet.snapshot(server,newcomer).personalCents().signum()==0,"No duplicate newcomer free balance");
        var world=EconomyLifecycle.get(server);must(world!=null,"Native world ledger");
        var receipt=UUID.randomUUID();var orderId=UUID.randomUUID();
        // Quotes are deterministic local inputs; no provider/network or external prices.
        var asset=MarketAsset.SUI;
        world.submit(ledger->{
            amount("20",ledger.spotTrade(receipt,member,asset,true,d("2"),d("10"),d("100000"),team));
            amount("20",ledger.spotTrade(receipt,member,asset,true,d("2"),d("10"),d("100000"),team));
            amount("2",ledger.spotBalance(member,asset));amount("0",ledger.spotBalance(owner,asset));
            amount("155",ledger.freeUsdt(owner,team));amount("0",ledger.freeUsdt(member));
            amount("15",ledger.spotTrade(UUID.randomUUID(),member,asset,false,d("1"),d("15"),null,team));
            amount("1",ledger.spotBalance(member,asset));amount("170",ledger.freeUsdt(owner,team));
            ledger.saveSpotOrder(new SpotOrder(orderId,member,asset,SpotOrder.Kind.LIMIT,true,d("1"),d("10"),d("12")),team);
            amount("160",ledger.freeUsdt(owner,team));return null;
        }).join();
        must(GameWallet.balance(server,owner).equals(cents(16000))&&GameWallet.balance(server,member).equals(cents(16000))&&GameWallet.balance(server,newcomer).equals(cents(16000)),"Shared primary spendable account includes shared order reservation");
        must("cooldown".equals(action(server,a,TeamData.Command.SHARE_BALANCE,NONE,NONE,false)),"Minute blocks early switch off");
        TeamFixturePeer.expireSettingCooldown(server,owner,false);
        must("ok".equals(action(server,a,TeamData.Command.SHARE_BALANCE,NONE,NONE,false)),"Disable sharing after order authorized");
        must(GameWallet.balance(server,owner).signum()==0&&GameWallet.balance(server,member).signum()==0&&GameWallet.balance(server,newcomer).signum()==0,"Turning sharing OFF exposes personal balance without automatic payout");
        must("ok".equals(action(server,b,TeamData.Command.LEAVE,NONE,NONE,false)),"Member leaves before pending order settlement");
        must(GameWallet.balance(server,member).signum()==0,"Leave does not withdraw shared treasury");
        world.submit(ledger->{
            ledger.processSpotOrders(asset,d("10"),d("100000"));
            ledger.processSpotOrders(asset,d("10"),d("100000"));
            must(ledger.spotOrders(member).isEmpty(),"Pinned order filled exactly once");
            amount("2",ledger.spotBalance(member,asset));amount("0",ledger.spotBalance(owner,asset));
            amount("0",ledger.freeUsdt(member));amount("0",ledger.freeUsdt(owner));amount("0",ledger.freeUsdt(newcomer));
            amount("160",ledger.freeUsdt(owner,team));return null;
        }).join();
        must(TeamWallet.snapshot(server,owner).treasuryCents().equals(cents(16000)),"Pending order used original team after sharing OFF and member leave, without auto payout");
        h.succeed();
    }
}
