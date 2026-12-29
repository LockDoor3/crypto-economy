package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.teams.TeamData;
import com.sss.cryptoexchange.economy.GameWallet;
import com.sss.cryptoexchange.economy.ShopWallet;
import com.sss.cryptoexchange.economy.TeamWallet;
import java.math.BigInteger;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.player.Player;

/** Real shared Shop debit, deposited sale inventory proof, immutable settlement and personal funds. */
public final class TeamWalletGameTest {
    private static BigInteger cents(long n){return BigInteger.valueOf(n);}
    private static void must(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    private static String action(MinecraftServer server,ServerPlayer actor,TeamData.Command command,UUID subject,UUID invitation,boolean value){
        return TeamData.apply(server,actor,command,subject,invitation,TeamData.revision(server),value);
    }
    private static final UUID NONE=new UUID(0,0);
    public static void nativeSharedShop(GameTestHelper h)throws Exception {
        var a=TeamFixturePeer.peer(h,"EcoWalletOwner");var b=TeamFixturePeer.peer(h,"EcoWalletPeer");
        var server=a.level().getServer();UUID owner=a.getUUID(),member=b.getUUID();
        must(GameWallet.change(server,owner,UUID.randomUUID(),BigInteger.ZERO,cents(10000)),"Personal founder seed");
        must(GameWallet.change(server,member,UUID.randomUUID(),BigInteger.ZERO,cents(7000)),"Personal peer seed");
        must("ok".equals(action(server,a,TeamData.Command.INVITE,member,NONE,false)),"Invite");
        var invite=TeamData.invites(server,member,true).getFirst().id();
        must("ok".equals(action(server,b,TeamData.Command.ACCEPT,NONE,invite,false)),"Accept");
        var team=TeamData.team(server,owner).id();
        must(GameWallet.balance(server,owner).equals(cents(10000))&&GameWallet.balance(server,member).equals(cents(7000)),"Sharing off preserves personal");
        must("ok".equals(action(server,a,TeamData.Command.SHARE_BALANCE,NONE,NONE,true)),"Enable shared primary wallet");
        must(GameWallet.balance(server,owner).signum()==0&&GameWallet.balance(server,member).signum()==0,"No automatic merging of existing personal funds");
        UUID deposit=UUID.randomUUID();
        must(TeamWallet.transfer(server,owner,deposit,cents(3000),false)==TeamWallet.Result.APPLIED,"Fund treasury");
        must(TeamWallet.transfer(server,owner,deposit,cents(3000),false)==TeamWallet.Result.APPLIED,"Idempotent treasury deposit");
        must(GameWallet.balance(server,owner).equals(cents(3000))&&GameWallet.balance(server,member).equals(cents(3000)),"Same primary spendable account");
        must(TeamWallet.snapshot(server,owner).personalCents().equals(cents(7000))&&TeamWallet.snapshot(server,member).personalCents().equals(cents(7000)),"Original balances separate");

        UUID session=UUID.randomUUID(),receipt=ShopWallet.purchaseReceipt(member,session,1);
        var amount=cents(150);
        must(ShopRecovery.begin(b,receipt,ShopRecovery.Kind.BUY,amount,"minecraft:stone",5),"Actual buyer checkpoint");
        must(ShopWallet.marketDebitOnceAsync(server,member,session,1,amount,team).join()==ShopWallet.MarketDebit.NEW,"Debit shared account");
        var stack=new ItemStack(Items.STONE,5);b.getInventory().setItem(3,stack);b.getInventory().setChanged();
        must(ShopRecovery.seal(b,receipt,new ShopPurchaseEvidence(b.registryAccess()).slot(3,stack)),"Native inventory save proof");
        must(ShopRecovery.finish(b,receipt)&&ShopRecovery.ready(b),"Finish purchase once");
        must(ShopWallet.marketDebitOnceAsync(server,member,session,1,amount,team).join()==ShopWallet.MarketDebit.ALREADY,"Purchase replay does not recharge");
        must(GameWallet.balance(server,owner).equals(cents(2850))&&GameWallet.balance(server,member).equals(cents(2850)),"Both see matching debited total");

        var sold=new ShopDeposit(b);sold.setItem(0,new ItemStack(Items.STONE,8));
        var origin=UUID.randomUUID();
        must(sold.sell(5,cents(50),origin)==ShopDeposit.Sale.ACCEPTED,"Actual deposit sale reserved against shared account");
        must(sold.getItem(0).getCount()==3,"Exactly five items sold");
        var pending=b.getPersistentData().getCompoundOrEmpty(Player.PERSISTED_NBT_TAG).getCompoundOrEmpty(ShopSaleRemovalProof.DEPOSIT).getCompoundOrEmpty("Pending");
        UUID operation=PortNbt.uuid(pending,"Id");must(operation!=null&&team.equals(PortNbt.uuid(pending,"TeamAccount")),"Native escrow pins team");
        UUID saleReceipt=ShopWallet.saleReceipt(member,operation);
        must("ok".equals(action(server,a,TeamData.Command.SHARE_BALANCE,NONE,NONE,false)),"Switch off during sale settlement");
        h.succeedWhen(()->{
            h.assertTrue(ShopRecovery.finished(b,saleReceipt)&&!ShopDeposit.hasPending(b),"Native sale settled");
            h.assertTrue(GameWallet.balance(server,owner).equals(cents(7000))&&GameWallet.balance(server,member).equals(cents(7000)),"Off exposes personal balances unchanged");
            h.assertTrue(TeamWallet.snapshot(server,owner).treasuryCents().equals(cents(2900)),"Sale credits original treasury despite switch");
            h.assertTrue(ShopWallet.creditReservedAsync(server,member,operation,cents(50),team).join()==ShopWallet.ReservedCredit.APPLIED,"Replay confirms original sale");
            h.assertTrue(TeamWallet.snapshot(server,owner).treasuryCents().equals(cents(2900)),"No duplicate proceeds");
            h.assertTrue("ok".equals(action(server,b,TeamData.Command.LEAVE,NONE,NONE,false)),"Member can leave after settlement");
            h.assertTrue(!"ok".equals(action(server,a,TeamData.Command.DISBAND,NONE,NONE,false)),"Funded single-member team cannot disband");
            h.assertTrue(TeamWallet.transfer(server,owner,UUID.randomUUID(),cents(2900),true)==TeamWallet.Result.APPLIED,"Founder can recover funds while sharing off");
            h.assertTrue(GameWallet.balance(server,owner).equals(cents(9900))&&GameWallet.balance(server,member).equals(cents(7000)),"Conserved total funds after explicit recovery");
            h.assertTrue("ok".equals(action(server,a,TeamData.Command.DISBAND,NONE,NONE,false)),"Empty team without outstanding obligations can disband");
        });
    }
}
