package com.sss.cryptoeconomy;

import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Vanilla Inventory.save + real stack encoding, and the same evidence checker used by purchases/study. */
public final class ShopPurchaseEvidenceTest {
    public static void main(String[] args)throws Exception{
        SharedConstants.tryDetectVersion();
        var bootstrap=Bootstrap.class.getDeclaredField("isBootstrapped");bootstrap.setAccessible(true);bootstrap.setBoolean(null,true);
        PortVanillaFixtures.prepareOfflineLoader();
        BuiltInRegistries.bootStrap();
        var inv=new Inventory(null);
        var tagged=new ItemStack(Items.STONE,3);
        PortVanillaFixtures.custom(tagged,tag->tag.putString("fixture","keep-tags"));
        inv.setItem(7,tagged.copy());inv.setItem(8,new ItemStack(Items.DIRT,2));
        var planInv=new Inventory(null);
        planInv.setItem(4,tagged.copyWithCount(63));
        check(ShopRecovery.cursorClear(ItemStack.EMPTY)&&!ShopRecovery.cursorClear(tagged)&&tagged.getCount()==3,
                "transaction start checks the actual cursor without touching the carried stack");
        var one=LaptopMenu.planDelivery(planInv,tagged,1);
        check(one!=null&&one.size()==1&&one.get(0).index()==4&&one.get(0).stack().getCount()==64
                &&planInv.getItem(4).getCount()==63,"normal one-item delivery planned without mutating inventory");
        var multiple=LaptopMenu.planDelivery(planInv,tagged,3);
        check(multiple!=null&&multiple.size()==2&&multiple.get(1).index()==0&&multiple.get(1).stack().getCount()==2,
                "quick quantity merges first then occupies an empty slot");
        var multiProof=new ShopPurchaseEvidence(PortVanillaFixtures.lookup());
        for(var slot:multiple){multiProof.slot(slot.index(),slot.stack());planInv.setItem(slot.index(),slot.stack());}
        var actual=new CompoundTag();actual.put("Inventory",PortVanillaFixtures.inventory(planInv));
        check(multiProof.test(actual),"issued multi-slot plan is actually present in native bytes");
        for(int i=0;i<36;i++)planInv.setItem(i,new ItemStack(Items.DIRT,64));
        check(LaptopMenu.planDelivery(planInv,tagged,1)==null,"no inventory capacity means no planned purchase");
        var root=new CompoundTag();root.put("Inventory",PortVanillaFixtures.inventory(inv));
        var delivered=new ShopPurchaseEvidence(PortVanillaFixtures.lookup()).slot(7,tagged).slot(9,ItemStack.EMPTY);
        check(delivered.test(root),"full native slot, count and tags");
        check(!new ShopPurchaseEvidence(PortVanillaFixtures.lookup()).slot(7,tagged.copyWithCount(2)).test(root),"wrong count");
        check(!new ShopPurchaseEvidence(PortVanillaFixtures.lookup()).slot(7,new ItemStack(Items.STONE,3)).test(root),"different tags");
        check(!new ShopPurchaseEvidence(PortVanillaFixtures.lookup()).slot(9,tagged).test(root),"unrecorded slot");
        check(!new ShopPurchaseEvidence(PortVanillaFixtures.lookup()).slot(7,ItemStack.EMPTY).test(root),"consumed input still present");
        check(!delivered.test(new CompoundTag()),"missing inventory is not proof");
        var bad=root.copy();bad.getList("Inventory",10).add(bad.getList("Inventory",10).getCompound(0).copy());
        check(!delivered.test(bad),"duplicate expected slot");
        var personal=new CompoundTag();var forge=new CompoundTag();forge.put(Player.PERSISTED_NBT_TAG,personal);root.put("NeoForgeData",forge);
        var known=new CompoundTag();known.putBoolean("minecraft:stone",true);personal.put("crypto_economy_studied_items",known);
        var deposit=new CompoundTag();deposit.put("Stack",PortVanillaFixtures.saved(tagged));personal.put("crypto_economy_shop_deposit",deposit);
        check(new ShopPurchaseEvidence(PortVanillaFixtures.lookup()).study("minecraft:stone").deposit(tagged).test(root),"paid study records knowledge and exact remainder");
        check(!new ShopPurchaseEvidence(PortVanillaFixtures.lookup()).study("minecraft:dirt").deposit(tagged).test(root),"wrong unlock rejected");
        check(!new ShopPurchaseEvidence(PortVanillaFixtures.lookup()).study("minecraft:stone").deposit(ItemStack.EMPTY).test(root),"nonempty deposit not consumed");
        deposit.remove("Stack");
        check(new ShopPurchaseEvidence(PortVanillaFixtures.lookup()).study("minecraft:stone").deposit(ItemStack.EMPTY).test(root),"deposit fully consumed");
        var source=Files.readString(Path.of("src/main/java/com/sss/cryptoeconomy/LaptopMenu.java"));
        String quick=source.substring(source.indexOf("void acceptQuickPurchase(ServerPlayer"),source.indexOf("void acceptPurchase(ServerPlayer"));
        check(!quick.contains("setCarried(")&&quick.contains("int quantity=1;")&&quick.contains("if(intoInventory){")
                &&quick.contains("planDelivery(inv,item,quantity)")&&quick.contains("deliverPurchase(buyer,sequence,item,quantity"),"plain buys one into inventory; Shift can buy more");
        String seq=source.substring(source.indexOf("private boolean applyPaid("),source.indexOf("private static boolean currentPurchaseQuote"));
        ordered(seq,"transactionCursorClear(buyer)","ShopRecovery.begin(","studyDebitOnceAsync(","charge!=ShopWallet.MarketDebit.NEW","apply.run();","ShopRecovery.seal(","ShopRecovery.finish(");
        check(seq.contains("charge==ShopWallet.MarketDebit.REJECTED&&ShopRecovery.abortUntouched"),"only certain rejection aborts an untouched operation");
        System.out.println("Native purchase/study evidence, exact stack identity, quick delivery and charge-before-delivery checks passed.");
    }
    private static void ordered(String s,String...parts){int last=-1;for(String x:parts){int pos=s.indexOf(x);check(pos>last,x);last=pos;}}
    private static void check(boolean yes,String what){if(!yes)throw new AssertionError(what);}
}
