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
        var cents=java.math.BigInteger.valueOf(1234);
        data.acceptStamp(owner,new ShopHistory.Stamp(buy,owner,true,cents,100_000L),"minecraft:gold_ingot",3_000_000_000L,true);
        data.acceptStamp(owner,new ShopHistory.Stamp(buy,owner,true,cents,100_000L),"minecraft:gold_ingot",1,true);
        data.acceptStamp(owner,new ShopHistory.Stamp(sell,owner,false,cents,100_000L),"minecraft:diamond",6,false);
        data.acceptStamp(other,new ShopHistory.Stamp(buy,other,true,cents,100_000L),"minecraft:stone",8,true);
        var encoded=ShopSaleHistory.TYPE.codec().encodeStart(net.minecraft.nbt.NbtOps.INSTANCE,data).getOrThrow();
        var restored=ShopSaleHistory.TYPE.codec().parse(net.minecraft.nbt.NbtOps.INSTANCE,encoded).getOrThrow();
        check(restored.historyState(owner,true).rows().get(0).quantity().equals(java.math.BigInteger.valueOf(3_000_000_000L)),"Exact group quantity survived save/reload and duplicate");
        restored.acceptStamp(owner,new ShopHistory.Stamp(buy,owner,true,cents,100_000L),"minecraft:gold_ingot",9,true);
        check(restored.historyState(owner,true).rows().get(0).quantity().equals(java.math.BigInteger.valueOf(3_000_000_000L)),"Active receipt dedup survives reload");
        check(restored.historyState(owner,false).rows().get(0).quantity().intValueExact()==6,"Separate sale detail survived save/reload");
        check(restored.historyState(other,true).rows().get(0).quantity().intValueExact()==8,"Separate owner history");
        for(int i=0;i<101;i++)restored.acceptStamp(owner,new ShopHistory.Stamp(new UUID(8,i),owner,true,cents,200_000L+60_000L*i),"minecraft:stone",i+1,true);
        check(restored.historyState(owner,true).rows().size()==ShopHistory.LIMIT,"Independent purchase group limit");
        check(restored.historyState(owner,false).rows().size()==1,"Purchases evicted a sale group");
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
