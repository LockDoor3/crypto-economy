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
public final class TeamExchangeGameTest {
    private static final UUID NONE=new UUID(0,0);
    private static BigDecimal d(String x){return new BigDecimal(x);}
    private static BigInteger cents(long n){return BigInteger.valueOf(n);}
    private static void must(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    private static void amount(String expected,BigDecimal actual){must(d(expected).compareTo(actual)==0,expected+" != "+actual);}
    private static String action(MinecraftServer server,ServerPlayer actor,TeamData.Command command,UUID subject,UUID invitation,boolean value){
        return TeamData.apply(server,actor,command,subject,invitation,TeamData.revision(server),value);
    }
    public static void nativeSharedExchange(GameTestHelper h)throws Exception{
        var a=TeamFixturePeer.peer(h,"EcoExchangeOwner");var b=TeamFixturePeer.peer(h,"EcoExchangePeer");
        var server=a.level().getServer();UUID owner=a.getUUID(),member=b.getUUID();
        must(GameWallet.change(server,owner,UUID.randomUUID(),BigInteger.ZERO,cents(10000)),"Founder personal seed");
        must(GameWallet.change(server,member,UUID.randomUUID(),BigInteger.ZERO,cents(5000)),"Member personal seed");
        must("ok".equals(action(server,a,TeamData.Command.INVITE,member,NONE,false)),"Invite native peer");
        var invite=TeamData.invites(server,member,true).getFirst().id();
        must("ok".equals(action(server,b,TeamData.Command.ACCEPT,NONE,invite,false)),"Accept invite");
        must("ok".equals(action(server,a,TeamData.Command.SHARE_BALANCE,NONE,NONE,true)),"Enable common balance");
        var team=TeamWallet.activeShopTeam(server,member);
        must(team!=null&&team.equals(TeamWallet.activeShopTeam(server,owner)),"Both authorize same treasury");
        must(TeamWallet.transfer(server,owner,UUID.randomUUID(),cents(5000),false)==TeamWallet.Result.APPLIED,"Fund treasury");
        var world=EconomyLifecycle.get(server);must(world!=null,"Native world ledger");
        var receipt=UUID.randomUUID();var orderId=UUID.randomUUID();
        // Quotes are deterministic local inputs; no provider/network or external prices.
        var asset=MarketAsset.SUI;
        world.submit(ledger->{
            amount("20",ledger.spotTrade(receipt,member,asset,true,d("2"),d("10"),d("100000"),team));
            amount("20",ledger.spotTrade(receipt,member,asset,true,d("2"),d("10"),d("100000"),team));
            amount("2",ledger.spotBalance(member,asset));amount("0",ledger.spotBalance(owner,asset));
            amount("30",ledger.freeUsdt(owner,team));amount("50",ledger.freeUsdt(member));
            amount("15",ledger.spotTrade(UUID.randomUUID(),member,asset,false,d("1"),d("15"),null,team));
            amount("1",ledger.spotBalance(member,asset));amount("45",ledger.freeUsdt(owner,team));
            ledger.saveSpotOrder(new SpotOrder(orderId,member,asset,SpotOrder.Kind.LIMIT,true,d("1"),d("10"),d("12")),team);
            amount("35",ledger.freeUsdt(owner,team));return null;
        }).join();
        must(GameWallet.balance(server,owner).equals(cents(3500))&&GameWallet.balance(server,member).equals(cents(3500)),"Shared primary spendable account includes shared order reservation");
        must("ok".equals(action(server,a,TeamData.Command.SHARE_BALANCE,NONE,NONE,false)),"Disable sharing after order authorized");
        must(GameWallet.balance(server,owner).equals(cents(5000))&&GameWallet.balance(server,member).equals(cents(5000)),"Original personal amounts restored");
        world.submit(ledger->{
            ledger.processSpotOrders(asset,d("10"),d("100000"));
            ledger.processSpotOrders(asset,d("10"),d("100000"));
            must(ledger.spotOrders(member).isEmpty(),"Pinned order filled exactly once");
            amount("2",ledger.spotBalance(member,asset));amount("0",ledger.spotBalance(owner,asset));
            amount("50",ledger.freeUsdt(member));amount("50",ledger.freeUsdt(owner));
            amount("35",ledger.freeUsdt(owner,team));return null;
        }).join();
        must(TeamWallet.snapshot(server,owner).treasuryCents().equals(cents(3500)),"Pending order used original team, not personal balance");
        h.succeed();
    }
}
