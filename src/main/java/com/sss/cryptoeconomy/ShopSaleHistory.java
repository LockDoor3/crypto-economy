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
    private final Map<String,ShopHistory.State> groups=new HashMap<>();

    ShopSaleHistory(CompoundTag data){players=data.getCompoundOrEmpty("Players");}
    private ShopSaleHistory(){this(new CompoundTag());}

    private static ShopSaleHistory get(MinecraftServer server){
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    static void recordPurchase(MinecraftServer server,UUID owner,UUID receipt,ItemStack item,long count){
        record(server,owner,receipt,item,count,true);
    }

    static void recordSale(MinecraftServer server,UUID owner,UUID receipt,ItemStack item,long count){
        record(server,owner,receipt,item,count,false);
    }

    private static void record(MinecraftServer server,UUID owner,UUID receipt,ItemStack item,long count,boolean purchase){
        try{
            if(owner==null||receipt==null||item==null||item.isEmpty()||count<1)return;
            var id=BuiltInRegistries.ITEM.getKey(item.getItem());
            if(id==null)return;
            var history=get(server);
            // Wallet's existing 200 combined records and its int-quantity protocol are unchanged.
            history.remember(owner,receipt,id.toString(),(int)Math.min(Integer.MAX_VALUE,count));
            history.capture(server,owner,receipt,id.toString(),count,purchase);
        }catch(RuntimeException failure){
            com.mojang.logging.LogUtils.getLogger().warn("Shop item history unavailable for completed receipt {}",receipt,failure);
        }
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

    private CompoundTag save(){CompoundTag tag=new CompoundTag();tag.put("Players",savePlayers());return tag;}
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

    private static String historyKey(UUID owner,boolean purchase){return (purchase?"GroupBuy:":"GroupSell:")+owner;}

    ShopHistory.State historyState(UUID owner,boolean purchase){
        String key=historyKey(owner,purchase);
        return groups.computeIfAbsent(key,unused->loadState(players.getCompoundOrEmpty(key),purchase));
    }

    private void capture(MinecraftServer server,UUID owner,UUID receipt,String item,long count,boolean purchase){
        var stamp=ShopWallet.recentHistoryStamp(server,receipt);
        if(stamp!=null){acceptStamp(owner,stamp,item,count,purchase);return;}
        // Rare restored/evicted receipts need the ledger worker. This never delays the committed payment.
        ShopWallet.verifyHistoryStamp(server,owner,receipt).whenComplete((verified,error)->server.execute(()->{
            try{if(error==null&&verified!=null)acceptStamp(owner,verified,item,count,purchase);
            else{historyState(owner,purchase).partial=true;setDirty();}}
            catch(RuntimeException failure){com.mojang.logging.LogUtils.getLogger().warn("Shop history evidence unavailable",failure);}
        }));
    }

    void acceptStamp(UUID owner,ShopHistory.Stamp stamp,String item,long count,boolean purchase){
        var state=historyState(owner,purchase);
        if(stamp==null||!owner.equals(stamp.owner())||stamp.purchase()!=purchase)state.partial=true;
        else state.accept(stamp,item,count);
        setDirty();
    }

    /** Only bounded display summaries and old item evidence are copied for the read-only request. */
    public static ShopHistory.Snapshot historySnapshot(ServerPlayer player){
        var history=get(player.level().getServer());
        var buy=history.historyState(player.getUUID(),true);
        var sell=history.historyState(player.getUUID(),false);
        Map<UUID,ShopHistory.Detail> legacy=new HashMap<>();
        snapshot(player).forEach((receipt,item)->{
            // The old ME protocol clamped huge quantities; an ambiguous legacy maximum is not exact.
            if(item.quantity()<Integer.MAX_VALUE)legacy.put(receipt,new ShopHistory.Detail(item.id(),item.quantity()));
        });
        return new ShopHistory.Snapshot(new ShopHistory.Result(buy.rows(),sell.rows(),buy.partial||sell.partial),
                buy.since,sell.since,Map.copyOf(legacy));
    }

    private CompoundTag savePlayers(){
        CompoundTag copy=players.copy();
        groups.forEach((key,state)->copy.put(key,saveState(state)));
        return copy;
    }

    private static CompoundTag saveState(ShopHistory.State state){
        var tag=new CompoundTag();
        tag.putLong("Watermark",state.watermark);tag.putLong("Since",state.since);
        tag.putLong("Blocked",state.blockedUntil);tag.putBoolean("Partial",state.partial);
        var list=new net.minecraft.nbt.ListTag();
        for(var group:state.groups){
            var row=new CompoundTag();
            row.putString("Item",group.item);row.putLong("First",group.first);
            row.putString("Quantity",group.quantity.toString());row.putString("Cents",group.cents.toString());
            row.putBoolean("Sealed",group.sealed);row.putBoolean("Incomplete",group.incomplete);
            long[] ids=new long[2*group.members.size()];int i=0;
            for(var id:group.members){ids[i++]=id.getMostSignificantBits();ids[i++]=id.getLeastSignificantBits();}
            row.putLongArray("Receipts",ids);list.add(row);
        }
        tag.put("Groups",list);
        var tombs=new net.minecraft.nbt.ListTag();
        state.tombs.forEach((item,end)->{var row=new CompoundTag();row.putString("Item",item);row.putLong("End",end);tombs.add(row);});
        tag.put("Tombs",tombs);
        return tag;
    }

    private static ShopHistory.State loadState(CompoundTag tag,boolean purchase){
        var state=new ShopHistory.State(purchase);
        try{
            state.watermark=tag.getLongOr("Watermark",-1L);
            state.since=tag.getLongOr("Since",-1L);
            state.blockedUntil=tag.getLongOr("Blocked",-1L);
            state.partial=tag.getBooleanOr("Partial",false);
            var rows=com.sss.cryptoeconomy.PortNbt.list(tag,"Groups",Tag.TAG_COMPOUND);
            if(rows.size()>ShopHistory.LIMIT)throw new IllegalArgumentException("Invalid shop group count");
            for(int i=0;i<rows.size();i++){
                var row=rows.getCompoundOrEmpty(i);
                String item=row.getStringOr("Item","");long first=row.getLongOr("First",-1L);
                String quantity=row.getStringOr("Quantity",""),cents=row.getStringOr("Cents","");
                if(item.isBlank()||item.length()>256||first<0||!quantity.matches("[0-9]{1,80}")||!cents.matches("[0-9]{1,80}"))
                    throw new IllegalArgumentException("Invalid shop group");
                var group=new ShopHistory.Group(item,first);
                group.quantity=new java.math.BigInteger(quantity);group.cents=new java.math.BigInteger(cents);
                group.sealed=row.getBooleanOr("Sealed",false);group.incomplete=row.getBooleanOr("Incomplete",false);
                long[] ids=com.sss.cryptoeconomy.PortNbt.longArray(row,"Receipts");
                if(ids.length%2!=0||ids.length/2>ShopHistory.MAX_OPEN_RECEIPTS-state.active.size()
                        ||group.sealed&&ids.length!=0)throw new IllegalArgumentException("Invalid history receipt set");
                for(int n=0;n<ids.length;n+=2){
                    UUID id=new UUID(ids[n],ids[n+1]);
                    if(!state.active.add(id))throw new IllegalArgumentException("Duplicate history receipt");
                    group.members.add(id);
                }
                state.groups.add(group);
            }
            var tombs=com.sss.cryptoeconomy.PortNbt.list(tag,"Tombs",Tag.TAG_COMPOUND);
            if(tombs.size()>ShopHistory.MAX_TOMBS)throw new IllegalArgumentException("Invalid history tombstones");
            for(int i=0;i<tombs.size();i++){
                var row=tombs.getCompoundOrEmpty(i);
                String item=row.getStringOr("Item","");long end=row.getLongOr("End",-1L);
                if(item.isBlank()||item.length()>256||end<0)throw new IllegalArgumentException("Invalid tombstone");
                state.tombs.put(item,end);
            }
            return state;
        }catch(RuntimeException malformed){
            // Corrupt display metadata must never enter financial recovery or be silently fabricated.
            var bad=new ShopHistory.State(purchase);bad.partial=true;
            return bad;
        }
    }

    private static void add(Map<UUID,SoldItem> result,UUID receipt,CompoundTag row){
        String name=LegacyPriceBaseline.canonicalId(com.sss.mining.MiningIds.canonicalSavedItemId(row.getStringOr("Item", "")));
        int count=row.getIntOr("Count", 0);
        if(!name.isBlank()&&name.length()<=256&&count>0)result.putIfAbsent(receipt,new SoldItem(name,count));
    }
}
