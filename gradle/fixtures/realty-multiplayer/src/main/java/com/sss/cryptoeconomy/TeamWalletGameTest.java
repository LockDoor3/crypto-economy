package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.teams.TeamData;
import com.sss.cryptoexchange.economy.GameWallet;
import com.sss.cryptoexchange.economy.ShopWallet;
import com.sss.cryptoexchange.economy.TeamWallet;
import java.math.BigInteger;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTest;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.player.Player;

/** Real shared Shop debit, deposited sale inventory proof, immutable settlement and personal funds. */
@GameTestHolder("crypto_economy")
@PrefixGameTestTemplate(false)
public final class TeamWalletGameTest {
    private static BigInteger cents(long n){return BigInteger.valueOf(n);}
    private static void must(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    private static String action(MinecraftServer server,ServerPlayer actor,TeamData.Command command,UUID subject,UUID invitation,boolean value){
        if(command==TeamData.Command.INVITE&&TeamData.team(server,actor.getUUID())==null)
            return TeamData.apply(server,actor,TeamData.Command.CREATE_INVITE,subject,invitation,TeamData.revision(server),true,false);
        return TeamData.apply(server,actor,command,subject,invitation,TeamData.revision(server),value);
    }
    private static final UUID NONE=new UUID(0,0);
    @GameTest(template="empty",batch="teams_nativesharedshop",timeoutTicks=400)
    public static void nativeSharedShop(GameTestHelper h)throws Exception {
        var a=TeamFixturePeer.peer(h,"EcoWalletOwner");var b=TeamFixturePeer.peer(h,"EcoWalletPeer");
        var c=TeamFixturePeer.peer(h,"EcoWalletOff");var d=TeamFixturePeer.peer(h,"EcoWalletNew");
        var server=a.server;UUID owner=a.getUUID(),member=b.getUUID(),offline=c.getUUID(),newcomer=d.getUUID();
        must(GameWallet.change(server,owner,UUID.randomUUID(),BigInteger.ZERO,cents(10000)),"Personal founder seed");
        must(GameWallet.change(server,member,UUID.randomUUID(),BigInteger.ZERO,cents(7000)),"Personal peer seed");
        must(GameWallet.change(server,offline,UUID.randomUUID(),BigInteger.ZERO,cents(3000)),"Offline member seed");
        must(GameWallet.change(server,newcomer,UUID.randomUUID(),BigInteger.ZERO,cents(2000)),"Newcomer seed");
        must("ok".equals(action(server,a,TeamData.Command.INVITE,member,NONE,false)),"Invite");
        var invite=TeamData.invites(server,member,true).get(0).id();
        must("ok".equals(action(server,b,TeamData.Command.ACCEPT,NONE,invite,false)),"Accept");
        must("ok".equals(action(server,a,TeamData.Command.INVITE,offline,NONE,false)),"Invite third member");
        must("ok".equals(action(server,c,TeamData.Command.ACCEPT,NONE,TeamData.invites(server,offline,true).get(0).id(),false)),"Third member accepts");
        server.getPlayerList().remove(c);
        must(server.getPlayerList().getPlayer(offline)==null,"Third member really offline");
        var team=TeamData.team(server,owner).id();
        must(GameWallet.balance(server,owner).equals(cents(10000))&&GameWallet.balance(server,member).equals(cents(7000)),"Sharing off preserves personal");
        must("ok".equals(action(server,a,TeamData.Command.SHARE_BALANCE,NONE,NONE,true)),"Enable shared primary wallet");
        must(GameWallet.balance(server,owner).equals(cents(20000))&&GameWallet.balance(server,member).equals(cents(20000)),"Automatically merge all 3 personal balances including offline member");
        must(GameWallet.balance(server,offline,null).signum()==0,"Offline personal balance merged");
        must("ok".equals(action(server,a,TeamData.Command.SHARE_BALANCE,NONE,NONE,true)),"Repeated ON is no-op");
        must(GameWallet.balance(server,owner).equals(cents(20000)),"Repeat does not duplicate balance");
        must("ok".equals(action(server,a,TeamData.Command.INVITE,newcomer,NONE,false)),"Invite into active shared balance");
        must("ok".equals(action(server,d,TeamData.Command.ACCEPT,NONE,TeamData.invites(server,newcomer,true).get(0).id(),false)),"Joining active team merges newcomer");
        must(GameWallet.balance(server,owner).equals(cents(22000))&&GameWallet.balance(server,newcomer).equals(cents(22000)),"Newcomer balance automatically joined");
        must("ok".equals(action(server,d,TeamData.Command.LEAVE,NONE,NONE,false)),"Newcomer leaves");
        must(GameWallet.balance(server,newcomer).signum()==0&&GameWallet.balance(server,owner).equals(cents(22000)),"No automatic cashout on leave");
        // A pre-existing personal operation can still credit the old wallet; manual deposit remains optional.
        must(GameWallet.change(server,owner,UUID.randomUUID(),BigInteger.ZERO,cents(3000),null),"Personal pinned settlement");
        UUID deposit=UUID.randomUUID();
        must(TeamWallet.transfer(server,owner,deposit,cents(3000),false)==TeamWallet.Result.APPLIED,"Fund treasury");
        must(TeamWallet.transfer(server,owner,deposit,cents(3000),false)==TeamWallet.Result.APPLIED,"Idempotent treasury deposit");
        must(GameWallet.balance(server,owner).equals(cents(25000))&&GameWallet.balance(server,member).equals(cents(25000)),"Same primary spendable account");
        must(TeamWallet.snapshot(server,owner).personalCents().signum()==0&&TeamWallet.snapshot(server,member).personalCents().signum()==0,"Personal spendable contributions transferred exactly");

        UUID session=UUID.randomUUID(),receipt=ShopWallet.purchaseReceipt(member,session,1);
        var amount=cents(150);
        must(ShopRecovery.begin(b,receipt,ShopRecovery.Kind.BUY,amount,"minecraft:stone",5),"Actual buyer checkpoint");
        must(ShopWallet.marketDebitOnceAsync(server,member,session,1,amount,team).join()==ShopWallet.MarketDebit.NEW,"Debit shared account");
        var stack=new ItemStack(Items.STONE,5);b.getInventory().setItem(3,stack);b.getInventory().setChanged();
        must(ShopRecovery.seal(b,receipt,new ShopPurchaseEvidence(b.registryAccess()).slot(3,stack)),"Native inventory save proof");
        must(ShopRecovery.finish(b,receipt)&&ShopRecovery.ready(b),"Finish purchase once");
        must(ShopWallet.marketDebitOnceAsync(server,member,session,1,amount,team).join()==ShopWallet.MarketDebit.ALREADY,"Purchase replay does not recharge");
        must(GameWallet.balance(server,owner).equals(cents(24850))&&GameWallet.balance(server,member).equals(cents(24850)),"Both see matching debited total");

        var sold=new ShopDeposit(b);sold.setItem(0,new ItemStack(Items.STONE,8));
        var origin=UUID.randomUUID();
        must(sold.sell(5,cents(50),origin)==ShopDeposit.Sale.ACCEPTED,"Actual deposit sale reserved against shared account");
        must(sold.getItem(0).getCount()==3,"Exactly five items sold");
        // The asynchronous ledger can finish before sell() returns on a fast worker. The
        // sealed native checkpoint is durable and still contains the original sale proof
        // even when complete() has already cleared Pending in the live player state.
        var saved=ShopRecovery.readNative(server.getWorldPath(net.minecraft.world.level.storage.LevelResource.PLAYER_DATA_DIR)
                .resolve(member+".dat"),32L*1024*1024);
        var pending=saved.getCompound("NeoForgeData").getCompound(Player.PERSISTED_NBT_TAG).getCompound(ShopSaleRemovalProof.DEPOSIT).getCompound("Pending");
        UUID operation=pending.hasUUID("Id")?pending.getUUID("Id"):null;must(operation!=null&&pending.hasUUID("TeamAccount")&&team.equals(pending.getUUID("TeamAccount")),"Native escrow pins team");
        UUID saleReceipt=ShopWallet.saleReceipt(member,operation);
        must(ShopRecovery.proof(saved,member,saleReceipt,root->ShopSaleRemovalProof.matches(root,member,pending)),"Durable exact owner/receipt and item removal proof");
        boolean wasPending=ShopDeposit.hasPending(b);
        if(wasPending){
            must(b.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(ShopSaleRemovalProof.DEPOSIT).getCompound("Pending").equals(pending),"Unfinished sale matches the sealed account and item evidence");
        }else{
            must(ShopRecovery.finished(b,saleReceipt),"Fast settlement already finished the exact durable receipt");
            must(GameWallet.balance(server,owner).equals(cents(24900))&&GameWallet.balance(server,member).equals(cents(24900)),"Fast settlement credited the same treasury exactly once");
        }
        System.out.println("TEAM_NATIVE_SALE durable proof verified; pending-at-return="+wasPending);

        must("cooldown".equals(action(server,a,TeamData.Command.SHARE_BALANCE,NONE,NONE,false)),"Minute blocks early switch off");
        TeamFixturePeer.expireSettingCooldown(server,owner,false);
        must("ok".equals(action(server,a,TeamData.Command.SHARE_BALANCE,NONE,NONE,false)),"Switch off immediately after accepted sale (pending or already settled)");
        h.succeedWhen(()->{
            h.assertTrue(ShopRecovery.finished(b,saleReceipt)&&!ShopDeposit.hasPending(b),"Native sale settled");
            h.assertTrue(GameWallet.balance(server,owner).signum()==0&&GameWallet.balance(server,member).signum()==0,"Off does not split treasury or refund personal contributions");
            h.assertTrue(TeamWallet.snapshot(server,owner).treasuryCents().equals(cents(24900)),"Sale credits original treasury despite switch");
            h.assertTrue(ShopWallet.creditReservedAsync(server,member,operation,cents(50),team).join()==ShopWallet.ReservedCredit.APPLIED,"Replay confirms original sale");
            h.assertTrue(TeamWallet.snapshot(server,owner).treasuryCents().equals(cents(24900)),"No duplicate proceeds");
            h.assertTrue("ok".equals(action(server,b,TeamData.Command.LEAVE,NONE,NONE,false)),"Member can leave after settlement");
            h.assertTrue("ok".equals(action(server,a,TeamData.Command.KICK,offline,NONE,false)),"Founder can remove offline member");
            h.assertTrue(GameWallet.balance(server,offline,null).signum()==0,"No automatic offline refund");
            h.assertTrue("ok".equals(action(server,a,TeamData.Command.DISBAND,NONE,NONE,false)),"Funded single-member team disbands automatically");
            h.assertTrue(GameWallet.balance(server,owner).equals(cents(24900))&&GameWallet.balance(server,member).signum()==0,"Conserved total funds after automatic payout");
            h.assertTrue(!"ok".equals(action(server,a,TeamData.Command.DISBAND,NONE,NONE,false)),"Disband replay denied");
        });
    }
}
