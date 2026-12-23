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

    ShopSaleHistory(CompoundTag data){players=data.getCompound("Players");}
    private ShopSaleHistory(){this(new CompoundTag());}

    private static ShopSaleHistory get(MinecraftServer server){
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(ShopSaleHistory::new,(tag,lookup)->new ShopSaleHistory(tag),null),
                "crypto_economy_shop_receipt_items");
    }

    static void record(MinecraftServer server,UUID owner,UUID receipt,ItemStack item,int count){
        if(owner==null||item.isEmpty())return;
        var id=BuiltInRegistries.ITEM.getKey(item.getItem());
        if(id!=null)get(server).remember(owner,receipt,id.toString(),count);
    }

    void remember(UUID owner,UUID receipt,String id,int count){
        if(receipt==null||id.isBlank()||id.length()>256||count<1)return;
        String key=owner.toString();
        var rows=players.getList(key,Tag.TAG_COMPOUND);
        for(int i=0;i<rows.size();i++){
            var row=rows.getCompound(i);
            if(row.hasUUID("Receipt")&&receipt.equals(row.getUUID("Receipt")))return;
        }
        var detail=new CompoundTag();
        detail.putUUID("Receipt",receipt);
        detail.putString("Item",id);
        detail.putInt("Count",count);
        rows.add(0,detail);
        while(rows.size()>LIMIT)rows.remove(rows.size()-1);
        players.put(key,rows);
        setDirty();
    }

    @Override public CompoundTag save(CompoundTag tag,net.minecraft.core.HolderLookup.Provider lookup){tag.put("Players",players.copy());return tag;}

    /** Called on the server thread before the journal query crosses to its worker. */
    public static Map<UUID,SoldItem> snapshot(ServerPlayer player){
        var owner=player.getUUID();
        var legacy=player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getList(LEGACY_KEY,Tag.TAG_COMPOUND);
        Map<UUID,SoldItem> result=new HashMap<>();
        for(int i=0;i<Math.min(legacy.size(),LIMIT);i++){
            var row=legacy.getCompound(i);
            if(row.hasUUID("Receipt"))add(result,ShopWallet.saleReceipt(owner,row.getUUID("Receipt")),row);
        }
        result.putAll(get(player.server).recent(owner));
        return Map.copyOf(result);
    }

    Map<UUID,SoldItem> recent(UUID owner){
        var rows=players.getList(owner.toString(),Tag.TAG_COMPOUND);
        Map<UUID,SoldItem> result=new HashMap<>();
        for(int i=0;i<Math.min(rows.size(),LIMIT);i++){
            var row=rows.getCompound(i);
            if(row.hasUUID("Receipt"))add(result,row.getUUID("Receipt"),row);
        }
        return Map.copyOf(result);
    }

    private static void add(Map<UUID,SoldItem> result,UUID receipt,CompoundTag row){
        String name=com.sss.mining.MiningIds.canonicalSavedItemId(row.getString("Item"));
        int count=row.getInt("Count");
        if(!name.isBlank()&&name.length()<=256&&count>0)result.putIfAbsent(receipt,new SoldItem(name,count));
    }
}
