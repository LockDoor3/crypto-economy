package com.sss.cryptoeconomy;

import com.sss.cryptoexchange.economy.ShopWallet;
import com.sss.cryptoexchange.network.ExchangeWire.SoldItem;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.core.registries.BuiltInRegistries;

/** Bounded, display-only item details; the USDT journal remains authoritative. */
public final class ShopSaleHistory extends SavedData {
    private static final String LEGACY_KEY=CryptoEconomy.ID+"_shop_sale_history";
    static final int LIMIT=200;
    private final CompoundTag players;

    ShopSaleHistory(CompoundTag data){players=data.getCompoundOrEmpty("Players");}
    private ShopSaleHistory(){this(new CompoundTag());}

    private static ShopSaleHistory get(MinecraftServer server){
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    static void record(MinecraftServer server,UUID owner,UUID receipt,ItemStack item,int count){
        if(owner==null||item.isEmpty())return;
        var id=BuiltInRegistries.ITEM.getKey(item.getItem());
        if(id!=null)get(server).remember(owner,receipt,id.toString(),count);
    }

    void remember(UUID owner,UUID receipt,String id,int count){
        if(receipt==null||id.isBlank()||id.length()>256||count<1)return;
        String key=owner.toString();
        var rows=com.sss.cryptoeconomy.PortNbt.list(players,key,Tag.TAG_COMPOUND);
        for(int i=0;i<rows.size();i++){
            var row=rows.getCompoundOrEmpty(i);
            if(com.sss.cryptoeconomy.PortNbt.hasUuid(row,"Receipt")&&receipt.equals(com.sss.cryptoeconomy.PortNbt.uuid(row,"Receipt")))return;
        }
        var detail=new CompoundTag();
        com.sss.cryptoeconomy.PortNbt.putUuid(detail,"Receipt",receipt);
        detail.putString("Item",id);
        detail.putInt("Count",count);
        rows.add(0,detail);
        while(rows.size()>LIMIT)rows.remove(rows.size()-1);
        players.put(key,rows);
        setDirty();
    }

    private CompoundTag save(){CompoundTag tag=new CompoundTag();tag.put("Players",players.copy());return tag;}
    static final net.minecraft.world.level.saveddata.SavedDataType<ShopSaleHistory> TYPE=new net.minecraft.world.level.saveddata.SavedDataType<>(net.minecraft.resources.Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"shop_receipt_items"),ShopSaleHistory::new,CompoundTag.CODEC.xmap(ShopSaleHistory::new,ShopSaleHistory::save),null);

    /** Called on the server thread before the journal query crosses to its worker. */
    public static Map<UUID,SoldItem> snapshot(ServerPlayer player){
        var owner=player.getUUID();
        var legacy=com.sss.cryptoeconomy.PortNbt.list(player.getPersistentData().getCompoundOrEmpty(Player.PERSISTED_NBT_TAG),LEGACY_KEY,Tag.TAG_COMPOUND);
        Map<UUID,SoldItem> result=new HashMap<>();
        for(int i=0;i<Math.min(legacy.size(),LIMIT);i++){
            var row=legacy.getCompoundOrEmpty(i);
            if(com.sss.cryptoeconomy.PortNbt.hasUuid(row,"Receipt"))add(result,ShopWallet.saleReceipt(owner,com.sss.cryptoeconomy.PortNbt.uuid(row,"Receipt")),row);
        }
        result.putAll(get(player.level().getServer()).recent(owner));
        return Map.copyOf(result);
    }

    Map<UUID,SoldItem> recent(UUID owner){
        var rows=com.sss.cryptoeconomy.PortNbt.list(players,owner.toString(),Tag.TAG_COMPOUND);
        Map<UUID,SoldItem> result=new HashMap<>();
        for(int i=0;i<Math.min(rows.size(),LIMIT);i++){
            var row=rows.getCompoundOrEmpty(i);
            if(com.sss.cryptoeconomy.PortNbt.hasUuid(row,"Receipt"))add(result,com.sss.cryptoeconomy.PortNbt.uuid(row,"Receipt"),row);
        }
        return Map.copyOf(result);
    }

    private static void add(Map<UUID,SoldItem> result,UUID receipt,CompoundTag row){
        String name=LegacyPriceBaseline.canonicalId(com.sss.mining.MiningIds.canonicalSavedItemId(row.getStringOr("Item", "")));
        int count=row.getIntOr("Count", 0);
        if(!name.isBlank()&&name.length()<=256&&count>0)result.putIfAbsent(receipt,new SoldItem(name,count));
    }
}
