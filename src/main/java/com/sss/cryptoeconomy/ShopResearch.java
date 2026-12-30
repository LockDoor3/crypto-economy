package com.sss.cryptoeconomy;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.HashSet;
import net.minecraft.server.MinecraftServer;
import com.sss.cryptoeconomy.teams.TeamData;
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

    // Only the proved PERSONAL mirror is eligible for sharing. No borrowed study is ever written to player NBT.
    private record SharedSnapshot(long marketRevision,long teamRevision,Set<String> ids){}
    private static final Map<MinecraftServer,LinkedHashMap<UUID,SharedSnapshot>> SHARED_CACHE=new java.util.WeakHashMap<>();
    // Raw mark required by native transaction proof but not an authorization until committed.
    private static final Map<MinecraftServer,Map<UUID,Set<String>>> PROVISIONAL=new java.util.WeakHashMap<>();
    private static Map<UUID,Set<String>> provisional(ServerPlayer p){
        return PROVISIONAL.computeIfAbsent(p.level().getServer(),unused->new java.util.HashMap<>());
    }
    private static Set<String> pendingIds(ServerPlayer p){
        var entries=PROVISIONAL.get(p.level().getServer());
        return entries==null?Set.of():entries.getOrDefault(p.getUUID(),Set.of());
    }
    private static Set<String> sharedKnown(ServerLevel level,UUID member){
        MinecraftServer server=level.getServer();
        // Every real adapter enters on the server thread; unexpected async consumers fail closed.
        if(!server.isSameThread())return Set.of();
        long revision=marketRevision(), teamRevision=TeamData.researchRevision(server);
        var cache=SHARED_CACHE.computeIfAbsent(server,s->new LinkedHashMap<>(16,.75f,true));
        var old=cache.get(member);
        if(old!=null&&old.marketRevision()==revision&&old.teamRevision()==teamRevision)return old.ids();
        var index=MarketUnlocks.get(level);
        var members=TeamData.researchMembers(server,member);
        for(UUID peer:members)if(!member.equals(peer))ensureVerifiedNative(level,index,peer);
        var result=borrowedIds(index.verifiedPlayers,member,members);
        cache.put(member,new SharedSnapshot(revision,teamRevision,result));
        if(cache.size()>4096)cache.remove(cache.keySet().iterator().next());
        return result;
    }

    /** Union of other current members' committed personal records; no mutation or copies into player progress. */
    static Set<String> borrowedIds(CompoundTag verified,UUID member,Iterable<UUID> members){
        var ids=new HashSet<String>();
        for(UUID peer:members)if(!member.equals(peer)){
            var personal=verified.getCompoundOrEmpty(peer.toString());
            for(String id:personal.keySet())if(personal.getBooleanOr(id,false))ids.add(canonicalId(id));
        }
        return Set.copyOf(ids);
    }

    /** Called once during common mod initialization. */
    public static void initTeamResearch(){TeamData.setResearchChangedHook(ShopResearch::teamResearchChanged);}

    // A membership/settings change is rare; invalidation must also reach former members.
    public static void teamResearchChanged(MinecraftServer server){
        MARKET_REVISION.incrementAndGet();
        SHARED_CACHE.remove(server);
        for(var player:server.getPlayerList().getPlayers())ShopWire.refreshResearch(player);
    }

    private static CompoundTag personal(ServerPlayer p){
        return p.getPersistentData().getCompoundOrEmpty(Player.PERSISTED_NBT_TAG).getCompoundOrEmpty(KEY);
    }

    /** Raw checkpoint evidence is not an entitlement, but prevents claiming the mutation was untouched. */
    static boolean rawStudy(ServerPlayer p,String id){return knownId(personal(p),id);}

    static boolean pending(ServerPlayer p,ItemStack item){
        return pendingIds(p).contains(canonicalId(key(item)));
    }

    private static boolean personalKnows(ServerPlayer p,String id){
        return !pendingIds(p).contains(canonicalId(id))&&knownId(personal(p),id);
    }

    static CompoundTag withoutPending(CompoundTag learned,Set<String> blocked){
        if(blocked.isEmpty())return learned;
        var copy=learned.copy();
        for(String id:blocked)savedIds(id).forEach(copy::remove);
        return copy;
    }

    private static CompoundTag eligiblePersonal(ServerPlayer p){
        return withoutPending(personal(p),pendingIds(p));
    }

    private static void blockPending(ServerPlayer p,String id){
        if(id==null)return;
        var blocked=provisional(p).computeIfAbsent(p.getUUID(),unused->new HashSet<>());
        if(id.isEmpty()){
            for(String raw:personal(p).keySet())if(personal(p).getBooleanOr(raw,false))blocked.add(canonicalId(raw));
        }else blocked.add(canonicalId(id));
    }

    /** Per-owner, per-server native validation; never used from each item query after first access.
     * Must happen before trusting even a persisted verified mirror, as crash ordering can lag. */
    private static void ensureVerifiedNative(ServerLevel level,MarketUnlocks index,UUID owner){
        if(!index.validated.add(owner))return;
        var proof=ShopRecovery.committedNativeResearch(level,owner);
        if(proof==null)proof=new CompoundTag();
        if(updateMarketMirror(index.verifiedPlayers,owner.toString(),proof)){
            index.setDirty();MARKET_REVISION.incrementAndGet();
        }
    }

    private static boolean eligibleToPublish(ServerPlayer p){
        return p.level().getServer().isSameThread()&&!ShopDeposit.hasPending(p)&&ShopRecovery.ready(p);
    }

    /** Trusted checkpoint or already loaded durable player state, never an unpaid provisional mark. */
    static void publishCommitted(ServerPlayer p){
        if(!eligibleToPublish(p))return;
        var index=MarketUnlocks.get(p.level());
        boolean wasPending=provisional(p).remove(p.getUUID())!=null;
        index.validated.add(p.getUUID());
        boolean change=updateMarketMirror(index.verifiedPlayers,p.getUUID().toString(),personal(p));
        if(change||wasPending){
            if(change)index.setDirty();
            MARKET_REVISION.incrementAndGet();
            // The current group is small and only its peers can be affected by this personal change.
            for(UUID member:TeamData.researchMembers(p.level().getServer(),p.getUUID())){
                var online=p.level().getServer().getPlayerList().getPlayer(member);
                if(online!=null)ShopWire.refreshResearch(online);
            }
        }
        syncMarket(p);
    }

    /** Stack research consumes inventory without a monetary journal; verify the native save before sharing. */
    static void publishStackStudy(ServerPlayer p,ItemStack item,ItemStack deposit){
        if(!eligibleToPublish(p))return;
        var proof=new ShopPurchaseEvidence(p.registryAccess()).study(key(item));
        for(int i=0;i<36;i++)proof.slot(i,p.getInventory().getItem(i));
        if(deposit!=null)proof.deposit(deposit);
        if(ShopRecovery.saveCursorState(p,proof))publishCommitted(p);
    }

    /** Admin updates require the same durable proof before grants can spread to other players. */
    private static void publishAdmin(ServerPlayer p){
        var index=MarketUnlocks.get(p.level());
        // Before broadcasting a revoke, forbid lazy reads from a still older player file.
        index.validated.add(p.getUUID());
        var previous=index.verifiedPlayers.getCompoundOrEmpty(p.getUUID().toString()).copy();
        var live=personal(p).copy();
        for(String id:previous.keySet().stream().toList())if(!knownId(live,id))previous.remove(id);
        // Failing a native save may never leave a revoked unlock usable by peers.
        if(updateMarketMirror(index.verifiedPlayers,p.getUUID().toString(),previous)){
            index.setDirty();teamResearchChanged(p.level().getServer());
        }
        if(eligibleToPublish(p)&&ShopRecovery.saveCursorState(p,root->live.equals(root.getCompoundOrEmpty("NeoForgeData").getCompoundOrEmpty(Player.PERSISTED_NBT_TAG).getCompoundOrEmpty(KEY))))
            publishCommitted(p);
        ShopWire.refreshResearch(p);
    }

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
        var learned=eligiblePersonal(player);
        var known=new java.util.HashSet<String>();for(String id:learned.keySet())if(learned.getBooleanOr(id,false))known.add(canonicalId(id));
        // A paid study is provisional until the recovery checkpoint is sealed. Never award from disputed progress.
        var verified=VERIFIED_RESEARCH.get(player);
        if(!known.equals(verified)){
            if(ShopDeposit.hasPending(player)||!ShopRecovery.ready(player))known.retainAll(verified==null?Set.of():verified);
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
        return personalKnows(player,key(item))||sharedKnown(player.level(),player.getUUID()).contains(canonicalId(key(item)));
    }

    /** Read-only query used by construction before placing a purchased ingredient. */
    public static boolean knowsMaterial(ServerPlayer player,Item item){
        if(item==null)return false;
        var id=BuiltInRegistries.ITEM.getKey(item);
        return id!=null&&(personalKnows(player,id.toString())||sharedKnown(player.level(),player.getUUID()).contains(canonicalId(id.toString())));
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
        var borrowed=sharedKnown(player.level(),player.getUUID());
        var missing=new TreeSet<Identifier>(java.util.Comparator.comparing(Identifier::toString));
        for(var id:ids)if(!personalKnows(player,id.toString())&&!borrowed.contains(canonicalId(id.toString())))missing.add(id);
        return new MissingMaterials(missing.stream().limit(8).toList(),missing.size());
    }

    static MissingMaterials missingMaterialIds(CompoundTag forge, Iterable<Identifier> ids) {
        var learned=forge.getCompoundOrEmpty(Player.PERSISTED_NBT_TAG).getCompoundOrEmpty(KEY);
        var missing=new TreeSet<Identifier>(java.util.Comparator.comparing(Identifier::toString));
        for(var id:ids)if(!knownId(learned,id.toString()))missing.add(id);
        return new MissingMaterials(missing.stream().limit(8).toList(), missing.size());
    }

    /** Raw mark used by existing native fixture setup; production deliveries use markPending. */
    static void mark(ServerPlayer player,ItemStack item){
        markRaw(player,item);
        syncMarket(player);
    }

    static void markPending(ServerPlayer player,ItemStack item){
        if(!knownId(personal(player),key(item)))blockPending(player,key(item));
        markRaw(player,item);
    }

    /** The untouched debit abort never grants an unproved item from the raw player flag. */
    static void discardPendingStudy(ServerPlayer p,String id){
        String canonical=canonicalId(id);
        var blocked=provisional(p).get(p.getUUID());
        if(blocked!=null&&blocked.remove(canonical)){
            revokeIds(p.getPersistentData(),id);
            if(blocked.isEmpty())provisional(p).remove(p.getUUID());
        }
    }

    private static void markRaw(ServerPlayer player,ItemStack item){
        CompoundTag forge=player.getPersistentData();
        CompoundTag persistent=forge.getCompoundOrEmpty(Player.PERSISTED_NBT_TAG);
        CompoundTag learned=persistent.getCompoundOrEmpty(KEY);
        learned.putBoolean(key(item),true);
        persistent.put(KEY,learned);
        forge.put(Player.PERSISTED_NBT_TAG,persistent);
    }


    /** Admin research goes through the same save and mirror, once for the whole command. */
    static int grant(ServerPlayer player,java.util.List<ItemStack> items){
        int changed=grantIds(player.getPersistentData(),items.stream().map(ShopResearch::key).toList());
        if(changed>0){syncMarket(player);publishAdmin(player);}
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
        syncMarket(player);publishAdmin(player);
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
        if(event.getEntity() instanceof ServerPlayer player){
            blockPending(player,ShopRecovery.unresolvedStudy(player));
            syncMarket(player);publishCommitted(player);
        }
    }

    static void syncMarket(ServerPlayer player){
        CompoundTag learned=eligiblePersonal(player);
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
        if(!level.getServer().isSameThread())return false;
        var online=level.getServer().getPlayerList().getPlayer(owner);
        if(online!=null)return knows(online,stack);
        var index=MarketUnlocks.get(level);
        ensureVerifiedNative(level,index,owner);
        return knownId(index.verifiedPlayers.getCompoundOrEmpty(owner.toString()),key(stack))||sharedKnown(level,owner).contains(canonicalId(key(stack)));
    }

    private static final class MarketUnlocks extends SavedData{
        private final CompoundTag players;
        private final CompoundTag verifiedPlayers;
        private final Set<UUID> validated=new HashSet<>();
        private MarketUnlocks(){this(new CompoundTag());}
        private MarketUnlocks(CompoundTag data){players=data.getCompoundOrEmpty("Players");verifiedPlayers=data.getCompoundOrEmpty("VerifiedPlayers");}
        static MarketUnlocks get(ServerLevel level){
            return level.getServer().getDataStorage().computeIfAbsent(TYPE);
        }
        private CompoundTag save(){CompoundTag tag=new CompoundTag();tag.put("Players",players.copy());tag.put("VerifiedPlayers",verifiedPlayers.copy());return tag;}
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
