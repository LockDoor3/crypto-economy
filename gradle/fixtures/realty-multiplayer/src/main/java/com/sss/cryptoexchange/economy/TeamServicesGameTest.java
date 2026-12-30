package com.sss.cryptoexchange.economy;

import com.sss.cryptoeconomy.TeamFixturePeer;
import com.sss.cryptoeconomy.teams.TeamData;
import java.math.BigInteger;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Native dedicated server players and real service adapters, using deterministic virtual USDT. */
@net.neoforged.neoforge.gametest.GameTestHolder("crypto_economy")
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class TeamServicesGameTest {
    private static BigInteger cents(long n){return BigInteger.valueOf(n);}
    private static final UUID NONE=new UUID(0,0);
    private static void must(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    private static String action(MinecraftServer server,ServerPlayer actor,TeamData.Command command,UUID subject,UUID invitation,boolean value){
        if(command==TeamData.Command.INVITE&&TeamData.team(server,actor.getUUID())==null)
            return TeamData.apply(server,actor,TeamData.Command.CREATE_INVITE,subject,invitation,TeamData.revision(server),true,false);
        return TeamData.apply(server,actor,command,subject,invitation,TeamData.revision(server),value);
    }
    private static void shared(MinecraftServer server,UUID owner,UUID peer,long expected){
        must(GameWallet.balance(server,owner).equals(cents(expected)),"Owner displayed shared balance: "+expected);
        must(GameWallet.balance(server,peer).equals(cents(expected)),"Peer displayed shared balance: "+expected);
    }
    @net.minecraft.gametest.framework.GameTest(template="empty",batch="teamservicesgametest",timeoutTicks=400)
    public static void nativeSharedServices(GameTestHelper h)throws Exception{
        var a=TeamFixturePeer.peer(h,"EcoServiceOwner");
        var b=TeamFixturePeer.peer(h,"EcoServicePeer");
        var server=a.level().getServer();UUID owner=a.getUUID(),member=b.getUUID();
        must(server.isSameThread(),"Native server-thread authorization");
        must(GameWallet.change(server,owner,UUID.randomUUID(),BigInteger.ZERO,cents(40000)),"Founder personal seed");
        must(GameWallet.change(server,member,UUID.randomUUID(),BigInteger.ZERO,cents(20000)),"Member personal seed");
        must("ok".equals(action(server,a,TeamData.Command.INVITE,member,NONE,false)),"Invite native peer");
        var invite=TeamData.invites(server,member,true).getFirst().id();
        must("ok".equals(action(server,b,TeamData.Command.ACCEPT,NONE,invite,false)),"Accept invite");
        must("ok".equals(action(server,a,TeamData.Command.SHARE_BALANCE,NONE,NONE,true)),"Enable common balance");
        var team=TeamWallet.activeShopTeam(server,member);
        must(team!=null&&team.equals(TeamWallet.activeShopTeam(server,owner)),"Same authorized treasury");
        shared(server,owner,member,60000);
        must(TeamWallet.snapshot(server,owner).personalCents().signum()==0
                &&TeamWallet.snapshot(server,member).personalCents().signum()==0,"Enabling sharing merges both free personal balances once");

        UUID order=UUID.randomUUID(),base=UUID.randomUUID(),refund=UUID.randomUUID();
        must(RealtyWallet.pinOrder(server,member,order,team),"Pin native Realty obligation");
        must(RealtyWallet.fundOrder(server,member,order,base,cents(12000),team),"Fund Realty base and fee from treasury");
        must(RealtyWallet.verifiedOrderFunding(server,member,base,team),"Original construction receipt pins team");
        must(RealtyWallet.orderFeeState(server,member,order)==RealtyWallet.FeeState.HELD,"Order fee held");
        shared(server,owner,member,38000); // $120 debit plus $100 held fee

        var unit=MeMarketWallet.Price.of(cents(100),1);
        var capture=MeMarketWallet.reserve(server,member,unit,40,"native team ME capture");
        var release=MeMarketWallet.reserve(server,member,unit,20,"native team ME release");
        must(capture!=null&&capture.count()==40&&release!=null&&release.count()==20,"ME reserves use shared spendable balance");
        shared(server,owner,member,32000);
        var direct=MeMarketWallet.purchase(server,member,unit,20);
        must(direct!=null&&direct.count()==20,"Direct ME purchase uses same shared treasury");
        shared(server,owner,member,30000);
        must(MeMarketWallet.budget(server,owner).cents().equals(cents(30000)),"ME view matches primary spendable account");

        UUID round=UUID.randomUUID(),stake=UUID.randomUUID(),terminal=UUID.randomUUID();
        must(GameWallet.changeRound(server,member,round,stake,stake,"stake",5000,0),"Native virtual-game stake pins account");
        must(GameWallet.changeRound(server,member,round,stake,stake,"stake",5000,0),"Exact repeated stake is idempotent");
        shared(server,owner,member,25000);
        UUID sale=UUID.randomUUID(),saleReceipt=ShopWallet.saleReceipt(member,sale);
        must(TeamWallet.pinMarketSale(server,member,team,saleReceipt,cents(3000))==TeamWallet.Result.APPLIED,"Fresh market sale capacity pin");
        must(TeamWallet.pinMarketSale(server,member,team,saleReceipt,cents(3000))==TeamWallet.Result.CONFLICT,"Old market pin cannot be fresh again");
        shared(server,owner,member,25000);

        must("cooldown".equals(action(server,a,TeamData.Command.SHARE_BALANCE,NONE,NONE,false)),"Minute blocks early switch off");
        TeamFixturePeer.expireSettingCooldown(server,owner,false);
        must("ok".equals(action(server,a,TeamData.Command.SHARE_BALANCE,NONE,NONE,false)),"Disable sharing with all operations pending");
        must("ok".equals(action(server,b,TeamData.Command.LEAVE,NONE,NONE,false)),"Member leaves before settlements");
        must(GameWallet.balance(server,owner).signum()==0&&GameWallet.balance(server,member).signum()==0,"Disabling/leaving never automatically pays out shared funds");
        must(!RealtyWallet.mayDebit(server,member,team),"Former member cannot make new Realty debit");
        must(!RealtyWallet.pinOrder(server,member,UUID.randomUUID(),team),"Former member cannot open team-funded order");
        must(!TeamWallet.canDisband(server,team),"Pending obligations prevent disband");
        must(!"ok".equals(action(server,a,TeamData.Command.DISBAND,NONE,NONE,false)),"Actual owner command preserves funded team");

        must(GameWallet.changeRound(server,member,round,terminal,stake,"terminal",0,7000),"Payout settles against original team");
        must(GameWallet.changeRound(server,member,round,terminal,stake,"terminal",0,7000),"Payout replay is idempotent");
        must(!GameWallet.abortRound(server,member,round,stake,terminal),"Applied round cannot be abandoned");
        must(MeMarketWallet.finish(server,capture,true)&&MeMarketWallet.finish(server,capture,true),"ME capture and replay after departure");
        must(!MeMarketWallet.finish(server,capture,false),"Captured ME hold cannot be late-released");
        must(MeMarketWallet.finish(server,release,false),"ME release after departure");
        must(RealtyWallet.captureOrderFee(server,member,order)&&RealtyWallet.captureOrderFee(server,member,order),"Fee capture and replay on original account");
        must(RealtyWallet.refund(server,member,refund,cents(3000),team)&&RealtyWallet.refund(server,member,refund,cents(3000),team),"Refund and replay on original account");
        must(RealtyWallet.releaseOrder(server,member,order,team),"Release terminal Realty obligation");
        must(RealtyWallet.releaseOrder(server,member,order,team),"Repeated release is idempotent");
        must(MarketSettlementWallet.credit(server,member,new MarketSettlementWallet.Sale(sale,cents(3000),false,team)).join()==MarketSettlementWallet.Credit.SETTLED,"Previously authorized fresh market credit after departure");
        must(MarketSettlementWallet.credit(server,member,new MarketSettlementWallet.Sale(sale,cents(3000),true,team)).join()==MarketSettlementWallet.Credit.RETIRED,"Restored exact receipt retires without second credit");
        must(TeamWallet.pendingSalePins(server,team).join().isEmpty(),"Exact market payment cleared its capacity pin");
        must(TeamWallet.snapshot(server,owner).treasuryCents().equals(cents(40000)),"All service receipts completed on original treasury exactly once");
        must(GameWallet.balance(server,owner).signum()==0&&GameWallet.balance(server,member).signum()==0,"Settlements never touched personal wallets");
        must(TeamWallet.transfer(server,owner,UUID.randomUUID(),cents(40000),true)==TeamWallet.Result.APPLIED,"Founder recovers treasury with sharing off");
        must(GameWallet.balance(server,owner).equals(cents(40000))&&GameWallet.balance(server,member).signum()==0,"Conserved expected funds after costs and payout");
        must(TeamWallet.canDisband(server,team),"No residual obligations or money");
        must("ok".equals(action(server,a,TeamData.Command.DISBAND,NONE,NONE,false)),"Owner can disband fully settled team");
        h.succeed();
    }
}
