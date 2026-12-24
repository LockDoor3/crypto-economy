package com.sss.cryptoeconomy;

import com.sss.cryptoexchange.economy.ShopWallet;
import com.sss.cryptoexchange.network.ExchangeWire.SoldItem;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;

public final class ShopReceiptItemsTest {
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    public static void main(String[] args){
        var owner=new UUID(1,2);
        var other=new UUID(3,4);
        var session=new UUID(5,6);
        var buy=ShopWallet.purchaseReceipt(owner,session,1);
        var sell=ShopWallet.saleReceipt(owner,session);
        check(!buy.equals(sell),"Receipt types collide");
        check(buy.equals(ShopWallet.purchaseReceipt(owner,session,1)),"Purchase receipt is unstable");
        check(!buy.equals(ShopWallet.purchaseReceipt(other,session,1)),"Owners share a purchase receipt");
        var data=new ShopSaleHistory(new CompoundTag());
        data.remember(owner,buy,"minecraft:gold_ingot",16);
        data.remember(owner,sell,"project_mining:cmp_170hx",3);
        data.remember(owner,sell,"minecraft:stone",1);
        data.remember(other,buy,"minecraft:stone",8);
        data.remember(owner,new UUID(0,0),"minecraft:dirt",0);
        var encoded=ShopSaleHistory.TYPE.codec().encodeStart(net.minecraft.nbt.NbtOps.INSTANCE,data).getOrThrow();
        var restored=ShopSaleHistory.TYPE.codec().parse(net.minecraft.nbt.NbtOps.INSTANCE,encoded).getOrThrow();
        check(restored.recent(owner).size()==2,"Invalid or duplicate history row");
        check(restored.recent(owner).get(buy).equals(new SoldItem("minecraft:gold_ingot",16)),"Purchase lost on save");
        check(restored.recent(owner).get(sell).equals(new SoldItem("crypto_economy:cmp_170hx",3)),"Sale or old ID lost on save");
        check(restored.recent(other).get(buy).quantity()==8,"Details were not separated by owner");
        for (int i=0;i<ShopSaleHistory.LIMIT;i++) restored.remember(owner,new UUID(7,i),"minecraft:stone",64);
        check(restored.recent(owner).size()==ShopSaleHistory.LIMIT,"Receipt details must stay bounded");
        check(!restored.recent(owner).containsKey(buy),"Old receipt retained past its history limit");
        System.out.println("Verified buy/sale receipt details, old item IDs, save/reload, deduplication and limit.");
    }
}
