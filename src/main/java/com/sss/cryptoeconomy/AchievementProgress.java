package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.achievement.AchievementRules;
import com.sss.cryptoeconomy.achievement.AchievementRules.Category;
import com.sss.cryptoexchange.economy.AchievementEconomyStats;
import com.sss.cryptoeconomy.realty.RealtyBuild;
import com.sss.gambling.GamblingServer;
import com.sss.mining.MiningStatistics;
import java.math.BigInteger;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/** World-owned monotonic earned bits; never read entitlement from a client or transferable item. */
@EventBusSubscriber(modid=CryptoEconomy.ID)
public final class AchievementProgress {
    private AchievementProgress(){}
    private static final BigInteger Z=BigInteger.ZERO;
    private static final int ALL=(1<<AchievementRules.COUNT)-1;
    private static final ConcurrentHashMap<MinecraftServer,Store> STORES=new ConcurrentHashMap<>();
    private static final java.util.Map<ServerPlayer,State> LAST=new java.util.WeakHashMap<>();
    public record Snapshot(int mask,AchievementRules.Stats stats,boolean miningPartial) {}
    record State(int earned,boolean enabled,int visible) {}
    private static final class Store extends SavedData{
        private final ConcurrentHashMap<UUID,Integer> players=new ConcurrentHashMap<>();
        Store(){}
        Store(CompoundTag data){
            for(String key:data.keySet()){
                try{int raw=data.getIntOr(key,0)&ALL,mask=AchievementRules.sequentialMask(raw);if(mask!=0)players.put(UUID.fromString(key),mask);if(raw!=mask)setDirty();}
                catch(IllegalArgumentException ignored){}
            }
        }
        CompoundTag save(){var tag=new CompoundTag();players.forEach((id,mask)->tag.putInt(id.toString(),mask));return tag;}
        static final SavedDataType<Store> TYPE=new SavedDataType<>(Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"achievements"),
            Store::new,CompoundTag.CODEC.xmap(Store::new,Store::save),null);
        int mask(UUID player){return players.getOrDefault(player,0);}
        boolean grant(UUID player,Category category,AchievementRules.Tier tier){
            int before=mask(player),after=AchievementRules.grantThrough(before,category,tier);
            if(before==after)return false;players.put(player,after);setDirty();return true;
        }
        int advance(UUID player,AchievementRules.Stats stats){
            int before=mask(player),after=AchievementRules.advance(before,AchievementRules.evaluate(stats));
            if(before!=after){players.put(player,after);setDirty();}
            return after;
        }
    }
    private static Store store(MinecraftServer server){return STORES.computeIfAbsent(server,s->s.getDataStorage().computeIfAbsent(Store.TYPE));}
    public static boolean hasNetherite(MinecraftServer server,UUID owner,Category category){
        if(server==null||owner==null)return false;
        var data=STORES.get(server);
        if(data==null||(data.mask(owner)&(1<<(category.ordinal()*5+4)))==0||!AchievementSettings.enabled())return false;
        return switch(category){
            case MINING->MiningPayoutSettings.enabled();case REALTY->RealtyAccessSettings.appEnabled();
            case GAMBLING->com.sss.gambling.GamblingApp.laptopAppEnabled();default->true;
        };
    }
    public static boolean hasNetherite(ServerPlayer player,Category category){return hasNetherite(player.level().getServer(),player.getUUID(),category);}
    @SubscribeEvent public static void started(net.neoforged.neoforge.event.server.ServerStartedEvent e){store(e.getServer());}
    @SubscribeEvent public static void stopped(net.neoforged.neoforge.event.server.ServerStoppedEvent e){STORES.remove(e.getServer());}
    @SubscribeEvent public static void login(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent e){
        if(e.getEntity() instanceof ServerPlayer player)refresh(player,null);
    }
    @SubscribeEvent public static void tick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post e){
        if(e.getEntity() instanceof ServerPlayer player){
            if(player.tickCount%20==0)syncState(player,store(player.level().getServer()).mask(player.getUUID()));
            if((player.tickCount+player.getUUID().hashCode())%100==0)refresh(player,null);
        }
    }
    public static void refresh(ServerPlayer player,Consumer<Snapshot> reply){
        var server=player.level().getServer();var uuid=player.getUUID();
        try{
            var shop=ShopResearch.achievementStats(player);
            var realty=RealtyBuild.achievementStats(player);
            var gambling=GamblingServer.achievementStats(player);
            boolean paid=MiningStatistics.hasConfirmedPayout(player);
            var local=new AchievementRules.Stats(Z,realty.completed(),realty.spent(),shop.studied(),shop.catalogStudied(),shop.catalogSize(),paid?1:0,Z,
                0,Z,Z,false,gambling.bestNetWin(),gambling.minGameRounds(),gambling.minGameBestNetWin(),gambling.bestWinMultiplierHundredths(),gambling.turnover());
            apply(server,uuid,local);
            AchievementEconomyStats.read(server,uuid).whenComplete((econ,error)->server.execute(()->{
                if(server.getPlayerList().getPlayer(uuid)!=player)return;
                var combined=error!=null?local:new AchievementRules.Stats(econ.wealth(),local.buildings(),local.buildingSpent(),local.studied(),
                    local.catalogStudied(),local.catalogSize(),Math.max(local.miningPayouts(),econ.payouts()),econ.miningUsdt(),econ.trades(),
                    econ.realized(),econ.cryptoValue(),econ.wholeCoin(),local.bestNetWin(),local.minimumGameRounds(),
                    local.minimumGameBestNetWin(),local.bestWinMultiplierHundredths(),local.gamblingTurnover());
                int mask=apply(server,uuid,combined);
                if(reply!=null)reply.accept(new Snapshot(mask,combined,error!=null||econ.miningPartial()||(paid&&econ.payouts()==0)));
            }));
        }catch(RuntimeException error){
            com.mojang.logging.LogUtils.getLogger().debug("Achievement snapshot unavailable for {}",uuid,error);
            if(reply!=null)reply.accept(new Snapshot(store(server).mask(uuid),AchievementRules.Stats.empty(),true));
        }
    }
    public static void acceptEconomy(MinecraftServer server,UUID uuid,AchievementEconomyStats.Snapshot e){
        apply(server,uuid,new AchievementRules.Stats(e.wealth(),0,Z,0,0,0,e.payouts(),e.miningUsdt(),e.trades(),
            e.realized(),e.cryptoValue(),e.wholeCoin(),Z,0,Z,Z,Z));
    }
    public static void realtyCompleted(MinecraftServer server,UUID uuid,long count,BigInteger spent){
        apply(server,uuid,new AchievementRules.Stats(Z,count,spent,0,0,0,0,Z,0,Z,Z,false,Z,0,Z,Z,Z));
    }
    public static void shopStudied(ServerPlayer player){
        var s=ShopResearch.achievementStats(player);
        apply(player.level().getServer(),player.getUUID(),new AchievementRules.Stats(Z,0,Z,s.studied(),s.catalogStudied(),s.catalogSize(),
            0,Z,0,Z,Z,false,Z,0,Z,Z,Z));
    }
    public static void gamblingSettled(ServerPlayer player){
        var g=GamblingServer.achievementStats(player);
        apply(player.level().getServer(),player.getUUID(),new AchievementRules.Stats(Z,0,Z,0,0,0,0,Z,0,Z,Z,false,
            g.bestNetWin(),g.minGameRounds(),g.minGameBestNetWin(),g.bestWinMultiplierHundredths(),g.turnover()));
    }
    static int grant(net.minecraft.commands.CommandSourceStack source,ServerPlayer target,Category category,AchievementRules.Tier tier){
        if(!source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))return 0;
        var server=source.getServer();boolean fresh=store(server).grant(target.getUUID(),category,tier);
        apply(server,target.getUUID(),AchievementRules.Stats.empty());
        source.sendSuccess(()->net.minecraft.network.chat.Component.translatable("crypto_economy.achievement.granted",target.getDisplayName(),category.name(),tier.name()),true);
        return fresh?1:0;
    }
    private static int apply(MinecraftServer server,UUID owner,AchievementRules.Stats s){
        int mask=store(server).advance(owner,s);
        var p=server.getPlayerList().getPlayer(owner);
        if(p!=null)try{
            syncState(p,mask);
            nativeAchievements(p,mask);
        }catch(RuntimeException unavailable){com.mojang.logging.LogUtils.getLogger().debug("Achievement presentation unavailable",unavailable);}
        return mask;
    }
    private static void syncState(ServerPlayer p,int mask){
        var state=new State(mask,AchievementSettings.enabled(),AchievementSettings.visibleCategories());
        if(!state.equals(LAST.get(p))){AchievementWire.sync(p,state);LAST.put(p,state);}
    }
    private static void nativeAchievements(ServerPlayer p,int mask){
        var manager=p.level().getServer().getAdvancements();
        var root=manager.get(Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"achievement/root"));
        if(root==null||!p.getAdvancements().getOrStartProgress(root).isDone())return;
        for(var c:Category.values())for(var t:AchievementRules.Tier.values()){
            int i=c.ordinal()*5+t.ordinal();
            var id=Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"achievement/"+c.name().toLowerCase(java.util.Locale.ROOT)+"/"+t.name().toLowerCase(java.util.Locale.ROOT));
            var advancement=manager.get(id);
            if(advancement==null)continue;
            boolean done=p.getAdvancements().getOrStartProgress(advancement).isDone();
            if((mask&(1<<i))!=0){if(!done)p.getAdvancements().award(advancement,"earned");}
            else if(done)p.getAdvancements().revoke(advancement,"earned");
        }
    }
}
