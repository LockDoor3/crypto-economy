package com.sss.cryptoeconomy;

import java.nio.file.*;
import java.util.UUID;
import net.minecraft.nbt.*;
import net.minecraft.world.entity.player.Player;

/** Verifies the two native NBT shapes and actual receipt+payload checks without opening a world. */
public final class ShopNativeCheckpointTest {
    private static void ok(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        Path dir=Files.createTempDirectory("ce-shop-native-test-"),player=dir.resolve("p.dat"),level=dir.resolve("level.dat");
        try{
            UUID owner=UUID.randomUUID(),id=UUID.randomUUID();
            CompoundTag node=new CompoundTag(),data=new CompoundTag(),persist=new CompoundTag();
            node.putUUID("UUID",owner);persist.putUUID("crypto_economy_shop_checkpoint",id);
            data.put(Player.PERSISTED_NBT_TAG,persist);node.put("ForgeData",data);
            CompoundTag stack=new CompoundTag();stack.putString("id","minecraft:stone");stack.putByte("Slot",(byte)1);stack.putByte("Count",(byte)12);
            ListTag items=new ListTag();items.add(stack);node.put("Inventory",items);
            java.util.function.Predicate<CompoundTag> delivered=n->{var ls=n.getList("Inventory",Tag.TAG_COMPOUND);return ls.size()==1&&stack.equals(ls.getCompound(0));};
            NbtIo.writeCompressed(node,player.toFile());
            ok(ShopRecovery.proof(ShopRecovery.readNative(player,1024*1024),owner,id,delivered));
            ok(!ShopRecovery.proof(ShopRecovery.readNative(player,1024*1024),UUID.randomUUID(),id,delivered));
            CompoundTag world=new CompoundTag(),meta=new CompoundTag(),old=node.copy();
            old.getCompound("ForgeData").getCompound(Player.PERSISTED_NBT_TAG).remove("crypto_economy_shop_checkpoint");
            meta.put("Player",old);world.put("Data",meta);NbtIo.writeCompressed(world,level.toFile());
            ok(!ShopRecovery.proof(ShopRecovery.readNative(level,1024*1024).getCompound("Data").getCompound("Player"),owner,id,delivered));
            meta.put("Player",node);NbtIo.writeCompressed(world,level.toFile());
            ok(ShopRecovery.proof(ShopRecovery.readNative(level,1024*1024).getCompound("Data").getCompound("Player"),owner,id,delivered));
            node.getList("Inventory",Tag.TAG_COMPOUND).getCompound(0).putByte("Count",(byte)11);
            ok(!ShopRecovery.proof(node,owner,id,n->n.getList("Inventory",Tag.TAG_COMPOUND).getCompound(0).getByte("Count")==12));
            try{ShopRecovery.readNative(player,2);throw new AssertionError();}catch(java.io.IOException expected){}
            for(var k:ShopRecoveryJournal.Kind.values())for(var phase:ShopRecoveryJournal.Phase.values())
                for(var wallet:com.sss.cryptoexchange.economy.ShopWallet.ReceiptState.values())
                    for(UUID marker:new UUID[]{null,id,owner}){
                        var e=new ShopRecoveryJournal.Entry(owner,id,null,phase,k,java.math.BigInteger.ONE,"minecraft:stone",1);
                        var expected=ShopRecovery.Reconciliation.KEEP;
                        if(phase==ShopRecoveryJournal.Phase.SEALED&&id.equals(marker)
                                &&wallet==com.sss.cryptoexchange.economy.ShopWallet.ReceiptState.APPLIED)
                            expected=ShopRecovery.Reconciliation.FINISH;
                        if(phase==ShopRecoveryJournal.Phase.INTENT&&k!=ShopRecoveryJournal.Kind.SALE&&marker==null
                                &&wallet==com.sss.cryptoexchange.economy.ShopWallet.ReceiptState.ABSENT)
                            expected=ShopRecovery.Reconciliation.ABORT_UNTOUCHED;
                        ok(ShopRecovery.decision(e,marker,wallet)==expected);
                    }
            // Sale A was durably sealed and paid. A failed next purchase B replaces the terminal
            // sidecar before autosave can clear A's native Pending. Retire only A's PAID tombstone.
            var sale=UUID.randomUUID();var failedBuy=UUID.randomUUID();var j=new ShopRecoveryJournal(dir,owner);
            try{
                ok(j.begin(null,sale,ShopRecoveryJournal.Kind.SALE,java.math.BigInteger.ONE,"minecraft:stone",4));
                ok(j.markSealed(sale)&&j.finish(sale,sale));
                ok(j.begin(sale,failedBuy,ShopRecoveryJournal.Kind.BUY,java.math.BigInteger.TEN,"minecraft:dirt",2));
                ok(!ShopRecovery.previousCommit(j.read(),sale,sale)); // unresolved new intent is not a settlement
                ok(j.abortUntouched(sale,failedBuy));
                var reopened=new ShopRecoveryJournal(dir,owner);
                var aborted=reopened.read();
                for(var w:com.sss.cryptoexchange.economy.ShopWallet.ReceiptState.values()){
                    boolean paid=w==com.sss.cryptoexchange.economy.ShopWallet.ReceiptState.APPLIED;
                    ok(ShopRecovery.canRetireSale(ShopRecovery.previousCommit(aborted,sale,sale),w)==paid);
                    ok(!ShopRecovery.canRetireSale(ShopRecovery.previousCommit(aborted,failedBuy,sale),w));
                    ok(!ShopRecovery.canRetireSale(ShopRecovery.previousCommit(aborted,sale,id),w));
                }
                ok(reopened.read().equals(aborted)); // never overwrite or erase the later journal
            }finally{
                Files.deleteIfExists(dir.resolve("shop-recovery").resolve(owner+".bin"));
                Files.deleteIfExists(dir.resolve("shop-recovery"));
            }
            System.out.println("ShopNativeCheckpointTest passed (actual compressed NBT; player, host, receipt, quantity, bounds)");
        }finally{Files.deleteIfExists(level);Files.deleteIfExists(player);Files.deleteIfExists(dir);}
    }
}
