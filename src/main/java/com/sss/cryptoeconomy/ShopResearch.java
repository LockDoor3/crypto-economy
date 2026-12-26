package com.sss.cryptoeconomy;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;

/** One-time item unlocks, saved in the same player record as the consumed inventory.
 *  Forge copies the PlayerPersisted tag when replacing a player on death or respawn. */
@net.neoforged.fml.common.EventBusSubscriber(modid=CryptoEconomy.ID)
public final class ShopResearch {
    private static final String KEY=CryptoEconomy.ID+"_studied_items";
    private static final java.util.concurrent.atomic.AtomicLong MARKET_REVISION = new java.util.concurrent.atomic.AtomicLong();
    static long marketRevision() { return MARKET_REVISION.get(); }

    private static String key(ItemStack item){
        var id=BuiltInRegistries.ITEM.getKey(item.getItem());
        if(item.isEmpty()||id==null)throw new IllegalArgumentException("Invalid research item");
        return id.toString();
    }

    public record AchievementStats(long studied,long catalogStudied,long catalogSize) {}
    record AchievementCatalog(long revision,long expires,boolean miningEnabled,java.util.Set<String> ids){
        boolean valid(long currentRevision,long tick,boolean enabled){return revision==currentRevision&&tick<=expires&&miningEnabled==enabled;}
        AchievementStats stats(java.util.Set<String> known){
            long owned=0;for(String id:ids)if(known.contains(id))owned++;
            return new AchievementStats(known.size(),owned,ids.size());
        }
    }
    static AchievementCatalog achievementCatalog(long revision,long tick,boolean enabled,java.util.stream.Stream<Identifier> offered){
        var ids=offered.filter(java.util.Objects::nonNull).filter(id->!MiningEquipmentTrade.blocked(id,enabled))
                .map(id->canonicalId(id.toString())).collect(java.util.stream.Collectors.toUnmodifiableSet());
        return new AchievementCatalog(revision,tick+200,enabled,ids);
    }
    private static final java.util.Map<net.minecraft.server.MinecraftServer,AchievementCatalog> ACH_CATALOG=new java.util.WeakHashMap<>();
    private static final java.util.Map<ServerPlayer,java.util.Set<String>> VERIFIED_RESEARCH=new java.util.WeakHashMap<>();
    public static AchievementStats achievementStats(ServerPlayer player) {
        var learned=player.getPersistentData().getCompoundOrEmpty(Player.PERSISTED_NBT_TAG).getCompoundOrEmpty(KEY);
        var known=new java.util.HashSet<String>();for(String id:learned.keySet())if(learned.getBooleanOr(id,false))known.add(canonicalId(id));
        // A paid study is provisional until the recovery checkpoint is sealed. Never award from disputed progress.
        var verified=VERIFIED_RESEARCH.get(player);
        if(!known.equals(verified)){
            if(ShopDeposit.hasPending(player)||!ShopRecovery.ready(player))known=new java.util.HashSet<>(verified==null?java.util.Set.<String>of():verified);
            else VERIFIED_RESEARCH.put(player,java.util.Set.copyOf(known));
        }
        var server=player.level().getServer();long tick=server.overworld().getGameTime(),revision=ShopMaterialPrice.revision();
        boolean miningEnabled=MiningPayoutSettings.enabled();
        var cached=ACH_CATALOG.get(server);
        if(cached==null||!cached.valid(revision,tick,miningEnabled)){
            cached=achievementCatalog(revision,tick,miningEnabled,LaptopCatalog.snapshot(server).stream()
                    .map(offer->BuiltInRegistries.ITEM.getKey(offer.stack().getItem())));
            ACH_CATALOG.put(server,cached);
        }
        return cached.stats(known);
    }

    static boolean knows(ServerPlayer player,ItemStack item){
        return knownId(player.getPersistentData().getCompoundOrEmpty(Player.PERSISTED_NBT_TAG).getCompoundOrEmpty(KEY), key(item));
    }

    /** Read-only query used by construction before placing a purchased ingredient. */
    public static boolean knowsMaterial(ServerPlayer player,Item item){
        if(item==null)return false;
        var id=BuiltInRegistries.ITEM.getKey(item);
        return id!=null&&knownId(player.getPersistentData().getCompoundOrEmpty(Player.PERSISTED_NBT_TAG).getCompoundOrEmpty(KEY),id.toString());
    }

    private static boolean knownId(CompoundTag learned, String id) {
        String canonical=canonicalId(id);
        if(learned.getBooleanOr(canonical,false))return true;
        for(String key:com.sss.mining.MiningIds.savedItemIds(canonical))if(learned.getBooleanOr(key,false))return true;
        for(String key:LegacyPriceBaseline.allIds(canonical))if(learned.getBooleanOr(key,false))return true;
        return false;
    }

    private static String canonicalId(String id){return LegacyPriceBaseline.canonicalId(com.sss.mining.MiningIds.canonicalSavedItemId(id));}
    private static java.util.Set<String> savedIds(String id){
        var canonical=canonicalId(id);
        var ids=new java.util.LinkedHashSet<>(com.sss.mining.MiningIds.savedItemIds(canonical));
        ids.addAll(LegacyPriceBaseline.allIds(canonical));
        return ids;
    }

    /** A bounded summary for server checks; no player data is mutated. */
    public record MissingMaterials(List<Identifier> sample, int count) {
        public MissingMaterials { sample=List.copyOf(sample); }
    }

    /** Apply exactly the shop's persisted unlock and legacy aliases to distinct blueprint ingredients. */
    public static MissingMaterials missingMaterials(ServerPlayer player, Set<Item> items) {
        var ids = items.stream().map(item -> {
            var id=BuiltInRegistries.ITEM.getKey(item);
            if(id==null)throw new IllegalArgumentException("Unregistered research item");
            return id;
        }).toList();
        return missingMaterialIds(player.getPersistentData(), ids);
    }

    static MissingMaterials missingMaterialIds(CompoundTag forge, Iterable<Identifier> ids) {
        var learned=forge.getCompoundOrEmpty(Player.PERSISTED_NBT_TAG).getCompoundOrEmpty(KEY);
        var missing=new TreeSet<Identifier>(java.util.Comparator.comparing(Identifier::toString));
        for(var id:ids)if(!knownId(learned,id.toString()))missing.add(id);
        return new MissingMaterials(missing.stream().limit(8).toList(), missing.size());
    }

    static void mark(ServerPlayer player,ItemStack item){
        CompoundTag forge=player.getPersistentData();
        CompoundTag persistent=forge.getCompoundOrEmpty(Player.PERSISTED_NBT_TAG);
        CompoundTag learned=persistent.getCompoundOrEmpty(KEY);
        learned.putBoolean(key(item),true);
        persistent.put(KEY,learned);
        forge.put(Player.PERSISTED_NBT_TAG,persistent);
        syncMarket(player);
    }


    /** Admin research goes through the same save and mirror, once for the whole command. */
    static int grant(ServerPlayer player,java.util.List<ItemStack> items){
        int changed=grantIds(player.getPersistentData(),items.stream().map(ShopResearch::key).toList());
        if(changed>0)syncMarket(player);
        return changed;
    }

    static int grantIds(CompoundTag forge,Iterable<String> ids){
        CompoundTag persistent=forge.getCompoundOrEmpty(Player.PERSISTED_NBT_TAG);
        CompoundTag learned=persistent.getCompoundOrEmpty(KEY);
        int changed=0;
        for(String id:ids)if(!knownId(learned,id)){
            learned.putBoolean(canonicalId(id),true);
            changed++;
        }
        if(changed>0){
            persistent.put(KEY,learned);
            forge.put(Player.PERSISTED_NBT_TAG,persistent);
        }
        return changed;
    }

    static int revoke(ServerPlayer player,String id){
        int removed=revokeIds(player.getPersistentData(),id);
        syncMarket(player);
        return removed;
    }

    /** Null clears only this player's study record; no inventory or wallet data is changed. */
    static int revokeIds(CompoundTag forge,String id){
        var persistent=forge.getCompoundOrEmpty(Player.PERSISTED_NBT_TAG);
        var learned=persistent.getCompoundOrEmpty(KEY);
        if(!persistent.contains(KEY))return 0;
        int removed;
        if(id==null){
            removed=(int)learned.keySet().stream().filter(key -> learned.getBooleanOr(key, false))
                    .map(ShopResearch::canonicalId).distinct().count();
            persistent.remove(KEY);
        }else{
            id=canonicalId(id);
            removed=knownId(learned,id)?1:0;
            savedIds(id).forEach(learned::remove);
            if(learned.isEmpty())persistent.remove(KEY);else persistent.put(KEY,learned);
        }
        forge.put(Player.PERSISTED_NBT_TAG,persistent);
        return removed;
    }

    /** The offline machine uses an overworld mirror of the authoritative player unlocks. */
    @SubscribeEvent public static void onMarketPlayerLogin(PlayerEvent.PlayerLoggedInEvent event){
        if(event.getEntity() instanceof ServerPlayer player)syncMarket(player);
    }

    static void syncMarket(ServerPlayer player){
        CompoundTag learned=player.getPersistentData().getCompoundOrEmpty(Player.PERSISTED_NBT_TAG).getCompoundOrEmpty(KEY);
        MarketUnlocks index=MarketUnlocks.get(player.level());
        String playerKey=player.getUUID().toString();
        if(updateMarketMirror(index.players,playerKey,learned)) {
            index.setDirty();
            MARKET_REVISION.incrementAndGet();
        }
    }

    static boolean updateMarketMirror(CompoundTag players,String playerKey,CompoundTag learned){
        if(learned.isEmpty()){
            if(!players.contains(playerKey))return false;
            players.remove(playerKey);
            return true;
        }
        if(learned.equals(players.getCompoundOrEmpty(playerKey)))return false;
        players.put(playerKey,learned.copy());
        return true;
    }

    static boolean knowsMarket(ServerLevel level,UUID owner,ItemStack stack){
        var online=level.getServer().getPlayerList().getPlayer(owner);
        if(online!=null)return knows(online,stack);
        return knownId(MarketUnlocks.get(level).players.getCompoundOrEmpty(owner.toString()), key(stack));
    }

    private static final class MarketUnlocks extends SavedData{
        private final CompoundTag players;
        private MarketUnlocks(){this(new CompoundTag());}
        private MarketUnlocks(CompoundTag data){players=data.getCompoundOrEmpty("Players");}
        static MarketUnlocks get(ServerLevel level){
            return level.getServer().getDataStorage().computeIfAbsent(TYPE);
        }
        private CompoundTag save(){CompoundTag tag=new CompoundTag();tag.put("Players",players.copy());return tag;}
        private static final net.minecraft.world.level.saveddata.SavedDataType<MarketUnlocks> TYPE=new net.minecraft.world.level.saveddata.SavedDataType<>(net.minecraft.resources.Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"market_unlocks"),MarketUnlocks::new,CompoundTag.CODEC.xmap(MarketUnlocks::new,MarketUnlocks::save),null);
    }

    static int count(Inventory inventory,ItemStack item){
        int total=0;
        for(ItemStack slot:inventory.getNonEquipmentItems())if(!slot.isEmpty()&&MarketItemOwner.matchesCanonical(slot,item))total+=slot.getCount();
        return total;
    }

    static boolean consume(Inventory inventory,ItemStack item,int amount){
        if(amount<0||count(inventory,item)<amount)return false;
        if(amount==0)return true;
        for(int i=0;i<inventory.getNonEquipmentItems().size()&&amount>0;i++){
            ItemStack slot=inventory.getItem(i);
            if(slot.isEmpty()||!MarketItemOwner.matchesCanonical(slot,item))continue;
            int used=Math.min(amount,slot.getCount());
            inventory.setItem(i,slot.copyWithCount(slot.getCount()-used));
            amount-=used;
        }
        inventory.setChanged();
        return true;
    }

    static int find(Inventory inventory,ItemStack item){
        for(int i=0;i<inventory.getNonEquipmentItems().size();i++){
            ItemStack slot=inventory.getItem(i);
            if(!slot.isEmpty()&&MarketItemOwner.matchesCanonical(slot,item))return i;
        }
        return -1;
    }
}
