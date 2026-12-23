package com.sss.cryptoeconomy;

import com.sss.cryptoexchange.economy.GameWallet;
import com.sss.cryptoexchange.economy.ShopWallet;
import com.sss.cryptoeconomy.realty.RealtyServerGameTest;
import java.math.BigInteger;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("crypto_economy")
@PrefixGameTestTemplate(false)
public class ShopRecoveryGameTest {
    private static BigInteger cents(long n) { return BigInteger.valueOf(n); }
    private static CompoundTag nativeRecord(ServerPlayer p) throws Exception {
        return ShopRecovery.readNative(p.server.getWorldPath(LevelResource.PLAYER_DATA_DIR)
                .resolve(p.getUUID()+".dat"),32L*1024*1024);
    }
    private static void must(boolean ok,String msg){ if(!ok) throw new AssertionError(msg); }
    private static ServerPlayer peer(GameTestHelper h,String name)throws Exception {
        var method=RealtyServerGameTest.class.getDeclaredMethod("peer",GameTestHelper.class,String.class);
        method.setAccessible(true);
        return (ServerPlayer)method.invoke(null,h,name);
    }
    @GameTest(template="empty",batch="shop_native_purchase",timeoutTicks=300)
    public static void actualPurchaseCheckpoint(GameTestHelper h)throws Exception {
        var p=peer(h,"EcoShopBuyer");var owner=p.getUUID();var server=p.server;
        var amount=cents(150);var session=UUID.randomUUID();var receipt=ShopWallet.purchaseReceipt(owner,session,1);
        must(GameWallet.change(server,owner,UUID.randomUUID(),BigInteger.ZERO,cents(10000)),"Seed balance");
        must(ShopRecovery.begin(p,receipt,ShopRecovery.Kind.BUY,amount,"minecraft:stone",5),"Begin purchase with live player");
        must(!ShopRecovery.begin(p,UUID.randomUUID(),ShopRecovery.Kind.BUY,amount,"minecraft:stone",5),"Reject competing intent");
        must(ShopWallet.marketDebitOnceAsync(server,owner,session,1,amount).join()==ShopWallet.MarketDebit.NEW,"New debit");
        var stack=new ItemStack(Items.STONE,5);stack.set(DataComponents.CUSTOM_NAME,Component.literal("Native component"));
        p.getInventory().setItem(3,stack);p.getInventory().setChanged();
        var evidence=new ShopPurchaseEvidence(p.registryAccess()).slot(3,stack);
        must(ShopRecovery.seal(p,receipt,evidence),"Actual PlayerList.save and native evidence must seal");
        var actual=nativeRecord(p);
        must(ShopRecovery.proof(actual,owner,receipt,evidence),"Saved .dat contains exact NeoForge mark and stack");
        var different=stack.copyWithCount(4);must(!new ShopPurchaseEvidence(p.registryAccess()).slot(3,different).test(actual),"Wrong count rejected");
        different=stack.copy();different.set(DataComponents.CUSTOM_NAME,Component.literal("Other component"));
        must(!new ShopPurchaseEvidence(p.registryAccess()).slot(3,different).test(actual),"Wrong components rejected");
        must(!ShopRecovery.proof(actual,UUID.randomUUID(),receipt,evidence),"Other owner rejected");
        must(ShopRecovery.finish(p,receipt)&&ShopRecovery.ready(p),"Commit verified purchase");
        must(ShopWallet.marketDebitOnceAsync(server,owner,session,1,amount).join()==ShopWallet.MarketDebit.ALREADY,"Repeated debit not new");
        must(GameWallet.balance(server,owner).equals(cents(9850)),"Debit once only");
        must(p.getInventory().getItem(3).getCount()==5,"Exact purchase stack");
        h.succeed();
    }
    @GameTest(template="empty",batch="shop_native_sale",timeoutTicks=300)
    public static void actualDepositSaleCheckpoint(GameTestHelper h)throws Exception {
        var p=peer(h,"EcoShopSeller");var owner=p.getUUID();var server=p.server;
        var amount=cents(520);var before=new ItemStack(Items.STONE_BRICK_SLAB,64);before.set(DataComponents.CUSTOM_NAME,Component.literal("Sale component"));
        var deposit=new ShopDeposit(p);deposit.setItem(0,before);
        must(deposit.sell(52,amount,UUID.randomUUID())==ShopDeposit.Sale.ACCEPTED,"Real sale should seal and submit credit");
        must(deposit.getItem(0).getCount()==12,"Immediate remainder");
        var actual=nativeRecord(p);var saved=actual.getCompound("NeoForgeData").getCompound("PlayerPersisted").getCompound(ShopSaleRemovalProof.DEPOSIT);
        var pending=saved.getCompound("Pending");var op=pending.getUUID("Id");var receipt=ShopWallet.saleReceipt(owner,op);
        must(ShopRecovery.proof(actual,owner,receipt,root->ShopSaleRemovalProof.matches(root,owner,pending)),"Exact native removal proof");
        var sample=pending.getCompound("Stack");must(sample.getInt("count")==1&&sample.contains("components"),"Native sample uses new count/components");
        var mutated=actual.copy();mutated.getCompound("NeoForgeData").getCompound("PlayerPersisted").getCompound(ShopSaleRemovalProof.DEPOSIT).getCompound("Stack").putInt("count",13);
        must(!ShopSaleRemovalProof.matches(mutated,owner,pending),"Wrong persisted remainder rejected");
        h.succeedWhen(()->{
            h.assertTrue(ShopRecovery.finished(p,receipt)&&!ShopDeposit.hasPending(p),"Sale committed and pending cleared");
            h.assertTrue(GameWallet.balance(server,owner).equals(amount),"Exact sale credit");
            h.assertTrue(ShopWallet.creditReservedAsync(server,owner,op,amount).join()==ShopWallet.ReservedCredit.APPLIED,"Retry returns prior credit");
            h.assertTrue(GameWallet.balance(server,owner).equals(amount),"No duplicate sale credit");
        });
    }
}
