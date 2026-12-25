package com.sss.mining;

import com.sss.cryptoeconomy.PortNbt;

import com.sss.cryptoexchange.economy.MiningWallet;
import java.math.BigDecimal;
import java.util.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.resources.Identifier;
import net.minecraft.nbt.*;

// Separate open production windows from closed cumulative payout checkpoints.
final class Claims extends SavedData {
    static final int MINUTE_TICKS=1200;
    private static final String START="MinuteStarted",COINS="MinuteCoins",ROWS="MinuteRows",LAST="LastMinuteRows",SCHEMA="MinuteSchema";
    private final CompoundTag data;
    private record Key(UUID user,String asset){}
    private final Set<UUID> producing=new LinkedHashSet<>();
    private final Set<Key> busy=new HashSet<>(),failed=new HashSet<>();
    private final Map<Key,Long> retry=new LinkedHashMap<>();
    private long observedTick;
    private int separatedIdentities;

    private Claims(CompoundTag t){
        data=t;
        for(String name:t.keySet())if(PortNbt.contains(t,name,Tag.TAG_COMPOUND)){
            try{
                UUID id=UUID.fromString(name);
                var account=t.getCompoundOrEmpty(name);
                initialize(account);
                if(PortNbt.contains(account,START,Tag.TAG_LONG))producing.add(id);
                for(String coin:Rules.COINS)enqueue(new Key(id,coin));
            }catch(IllegalArgumentException ignored){}
        }
    }

    private void initialize(CompoundTag account){
        if(account.getBooleanOr(SCHEMA,false))return;
        // Already-earned production from the previous release is ready immediately.
        for(String coin:Rules.COINS){
            var total=Rig.decimal(account.getStringOr(coin,""));
            if(total.signum()>0)account.putString("Ready_"+coin,total.toPlainString());
        }
        account.putBoolean(SCHEMA,true);
        setDirty();
    }
    private BigDecimal number(Key k,String prefix){
        return Rig.decimal(data.getCompoundOrEmpty(k.user.toString()).getStringOr(prefix+k.asset,""));
    }
    private BigDecimal payable(Key k){return number(k,"Ready_").subtract(number(k,"Paid_"));}
    boolean pending(UUID user,String asset){
        if(user==null)return false;
        Key k=new Key(user,asset);
        return payable(k).signum()>0;
    }
    private void enqueue(Key k){
        if(!busy.contains(k)&&payable(k).signum()>0)retry.putIfAbsent(k,0L);
    }

    private void roll(UUID user,CompoundTag account,long tick){
        if(!PortNbt.contains(account,START,Tag.TAG_LONG))return;
        long start=account.getLongOr(START,0L);
        if(tick<start){account.putLong(START,tick);setDirty();return;}
        if(tick-start<MINUTE_TICKS)return;
        var current=account.getCompoundOrEmpty(COINS);
        var summary=new ListTag();
        for(int i=0;i<Rules.COINS.length;i++){
            String asset=Rules.COINS[i];
            var amount=Rig.decimal(current.getStringOr(asset,""));
            if(amount.signum()==0)continue;
            account.putString("Ready_"+asset,account.getStringOr(asset,""));
            summary.add(row(i,amount));
            enqueue(new Key(user,asset));
        }
        account.put(LAST,summary);
        account.remove(START);account.remove(COINS);account.remove(ROWS);
        producing.remove(user);
        setDirty();
    }

    private static final String FROZEN="MiningPayoutFrozenAt";
    // Freeze the open player-minute and preserve every existing pending receipt, even across a restart.
    boolean payoutClock(long tick,boolean enabled){
        if(!enabled){
            if(!producing.isEmpty()&&!PortNbt.contains(data,FROZEN,Tag.TAG_LONG)){data.putLong(FROZEN,tick);setDirty();}
            return false;
        }
        if(PortNbt.contains(data,FROZEN,Tag.TAG_LONG)){
            long frozen=data.getLongOr(FROZEN,0L);
            for(UUID user:producing){
                var account=data.getCompoundOrEmpty(user.toString());
                long elapsed=Math.min(MINUTE_TICKS,Math.max(0L,frozen-account.getLongOr(START,0L)));
                account.putLong(START,tick-elapsed);
            }
            data.remove(FROZEN);setDirty();
        }
        return true;
    }
    void flush(MinecraftServer server){
        long tick=server.overworld().getGameTime();
        observedTick=tick;
        if(!payoutClock(tick,com.sss.cryptoeconomy.MiningPayoutSettings.enabled()))return;
        if(separatedIdentities>0){
            com.mojang.logging.LogUtils.getLogger().info("Separated {} copied mining rig identities; prior balances and equipment unchanged",separatedIdentities);
            separatedIdentities=0;
        }
        for(UUID user:List.copyOf(producing))roll(user,data.getCompoundOrEmpty(user.toString()),tick);
        var groups=new LinkedHashMap<UUID,List<Key>>();
        retry.forEach((key,next)->{if(tick>=next)groups.computeIfAbsent(key.user(),unused->new ArrayList<>()).add(key);});
        for(var group:groups.entrySet()){
            var keys=group.getValue();
            if(keys.size()+busy.size()>16)break;
            var submitted=new LinkedHashMap<String,MiningWallet.Credit>();
            for(Key k:keys){
                retry.remove(k);
                var due=payable(k);
                if(due.signum()<=0)continue;
                busy.add(k);
                submitted.put(k.asset,new MiningWallet.Credit(number(k,"Paid_"),due));
            }
            if(submitted.isEmpty())continue;
            UUID player=group.getKey();
            MiningWallet.batch(server,player,submitted).whenComplete((results,batchError)->server.execute(()->{
                for(var entry:submitted.entrySet()){
                    Key key=new Key(player,entry.getKey());
                    busy.remove(key);
                    var result=results==null?null:results.get(key.asset);
                    Throwable error=batchError!=null?batchError:result==null
                            ?new IllegalStateException("Missing mining receipt"):result.error();
                    if(error!=null){
                        if(failed.add(key))com.mojang.logging.LogUtils.getLogger().warn("Mining payout queued for {} {}",key.user,key.asset,error);
                        retry.put(key,server.overworld().getGameTime()+600);
                        continue;
                    }
                    failed.remove(key);
                    var receipt=entry.getValue().paid().add(result.sent());
                    data.getCompoundOrEmpty(player.toString()).putString("Paid_"+key.asset,receipt.toPlainString());
                    setDirty();
                    enqueue(key);
                }
            }));
        }
    }
    private static final SavedDataType<Claims> TYPE=new SavedDataType<>(
            Identifier.fromNamespaceAndPath("crypto_economy","mining_claims"),
            ()->new Claims(new CompoundTag()),CompoundTag.CODEC.xmap(Claims::new,c->c.data),null);
    static Claims get(MinecraftServer s){
        return s.getDataStorage().computeIfAbsent(TYPE);
    }
    public CompoundTag save(CompoundTag out,net.minecraft.core.HolderLookup.Provider lookup){return out.merge(data);}
    void remember(com.mojang.authlib.GameProfile p){
        PortNbt.putUuid(data,"user_"+p.name().toLowerCase(java.util.Locale.ROOT),p.id());setDirty();
    }
    UUID known(String name){
        String key="user_"+name.toLowerCase(java.util.Locale.ROOT);
        return PortNbt.hasUuid(data,key)?PortNbt.uuid(data,key):null;
    }
    private static CompoundTag row(int coin,BigDecimal value){
        var row=new CompoundTag();row.putLong("Time",System.currentTimeMillis());
        row.putInt("Coin",coin);row.putString("Amount",value.toPlainString());
        return row;
    }
    java.util.List<MiningWallet.Outstanding> outstandingSupply(){
        var result=new ArrayList<MiningWallet.Outstanding>();
        for(String name:data.keySet())if(PortNbt.contains(data,name,Tag.TAG_COMPOUND)){
            try{
                UUID user=UUID.fromString(name);
                for(String coin:Rules.COINS){
                    var key=new Key(user,coin);
                    var paid=number(key,"Paid_");
                    var due=number(key,"").subtract(paid);
                    if(due.signum()>0)result.add(new MiningWallet.Outstanding(user,coin,paid,due));
                }
            }catch(IllegalArgumentException ignored){}
        }
        return List.copyOf(result);
    }
    MiningIdentity.Binding bindIdentity(UUID serial,String site,long sequence,CompoundTag pending,boolean placed){
        var binding=MiningIdentity.bind(data,serial,site,sequence,pending,placed);
        if(binding.changed())setDirty();
        if(binding.separated())separatedIdentities++;
        return binding;
    }
    void releaseIdentity(UUID serial,String site,CompoundTag pending){
        if(MiningIdentity.release(data,serial,site,pending))setDirty();
    }
    void record(MinecraftServer server,UUID rig,String site,long seq,UUID payee,int coin,BigDecimal value,long tick){
        if(!payoutClock(tick,com.sss.cryptoeconomy.MiningPayoutSettings.enabled()))return;
        String key="rig_"+rig;
        if(!MiningIdentity.canRecord(data,rig,site,seq)||value.signum()<=0)return;
        String player=payee.toString(),asset=Rules.COINS[coin];
        value=MiningWallet.reserve(server,payee,asset,value);
        if(value.signum()<=0)return;
        var account=data.getCompoundOrEmpty(player);
        initialize(account);
        data.put(player,account);
        roll(payee,account,tick);
        if(!PortNbt.contains(account,START,Tag.TAG_LONG))account.putLong(START,tick);
        producing.add(payee);
        account.putString(asset,Rig.decimal(account.getStringOr(asset,"")).add(value).toPlainString());
        var current=account.getCompoundOrEmpty(COINS);
        current.putString(asset,Rig.decimal(current.getStringOr(asset,"")).add(value).toPlainString());
        account.put(COINS,current);
        var history=PortNbt.list(account,ROWS,Tag.TAG_COMPOUND);
        history.add(0,row(coin,value));
        if(history.size()>100)history.remove(100);
        account.put(ROWS,history);
        data.putLong(key,seq);
        observedTick=tick;
        setDirty();
    }
    BigDecimal totalMined(UUID user,String asset){return number(new Key(user,asset),"");}
    boolean hasConfirmedPayout(UUID user){
        for(String asset:Rules.COINS)if(number(new Key(user,asset),"Paid_").signum()>0)return true;
        return false;
    }
    CompoundTag view(UUID user){return view(user,observedTick);}
    CompoundTag view(UUID user,long tick){
        var account=data.getCompoundOrEmpty(user.toString());
        var result=new CompoundTag();
        var current=account.getCompoundOrEmpty(COINS);
        for(String asset:Rules.COINS){
            result.putString(asset,current.getStringOr(asset,""));
            // Paid advances only on a confirmed exchange receipt, never on a minute rollover.
            result.putString("Paid_"+asset,account.getStringOr("Paid_"+asset,""));
            if(payable(new Key(user,asset)).signum()>0)result.putBoolean("Queued",true);
        }
        boolean active=PortNbt.contains(account,START,Tag.TAG_LONG);
        result.putBoolean("MinuteActive",active);
        result.putBoolean("PreviousMinute",!active);
        if(PortNbt.contains(data,FROZEN,Tag.TAG_LONG))tick=data.getLongOr(FROZEN,0L);
        long remain=active?MINUTE_TICKS-Math.max(0,tick-account.getLongOr(START,0L)):MINUTE_TICKS;
        result.putInt("MinuteSeconds",(int)((Math.max(0,remain)+19)/20));
        result.put("History",PortNbt.list(account,active?ROWS:LAST,Tag.TAG_COMPOUND).copy());
        return result;
    }
}
