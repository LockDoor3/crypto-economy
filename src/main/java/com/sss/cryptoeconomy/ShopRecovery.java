package com.sss.cryptoeconomy;

import static com.sss.cryptoeconomy.DiagnosticProbe.reject;

import com.mojang.logging.LogUtils;
import com.sss.cryptoexchange.economy.ShopWallet;
import java.io.*;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.math.BigInteger;
import java.nio.file.*;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.zip.GZIPInputStream;
import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import org.slf4j.Logger;
import static com.sss.cryptoeconomy.ShopRecoveryJournal.Phase;

/** Coordinates only player-owned shop custody. This never loads another player snapshot, issues
 * money/items, removes ambiguous intents, or treats a menu cursor as persisted inventory. */
@net.neoforged.fml.common.EventBusSubscriber(modid=CryptoEconomy.ID)
public final class ShopRecovery {
    public enum Kind { BUY, STUDY, SALE }
    private static final String MARK="crypto_economy_shop_checkpoint";
    private static final Logger LOG=LogUtils.getLogger();
    private static final long PLAYER_LIMIT=32L*1024*1024,LEVEL_LIMIT=128L*1024*1024;
    private static Method targetedSave;
    private static Field levelStorage;
    private ShopRecovery(){}

    private static boolean live(ServerPlayer p){
        return p!=null&&p.level().getServer().isSameThread()&&p.level().getServer().getPlayerList().getPlayer(p.getUUID())==p&&p.isAlive();
    }
    private static ShopRecoveryJournal journal(ServerPlayer p){
        return new ShopRecoveryJournal(WorldDataPaths.directory(p.level().getServer().getWorldPath(LevelResource.ROOT)),p.getUUID());
    }
    private static UUID getMark(CompoundTag parent){
        if(!parent.contains(MARK))return null;
        return com.sss.cryptoeconomy.PortNbt.hasUuid(parent,MARK)?com.sss.cryptoeconomy.PortNbt.uuid(parent,MARK):ShopRecoveryJournal.INVALID;
    }
    private static UUID loaded(ServerPlayer p){
        return getMark(p.getPersistentData().getCompoundOrEmpty(Player.PERSISTED_NBT_TAG));
    }
    private static void stamp(ServerPlayer p,UUID id){
        CompoundTag forge=p.getPersistentData(), node=forge.getCompoundOrEmpty(Player.PERSISTED_NBT_TAG);
        com.sss.cryptoeconomy.PortNbt.putUuid(node,MARK,id);forge.put(Player.PERSISTED_NBT_TAG,node);
    }
    static boolean proof(CompoundTag nativeTag,UUID owner,UUID id,Predicate<CompoundTag> verifiedState){
        return nativeTag!=null&&com.sss.cryptoeconomy.PortNbt.hasUuid(nativeTag,"UUID")&&owner.equals(com.sss.cryptoeconomy.PortNbt.uuid(nativeTag,"UUID"))
                &&Objects.equals(id,getMark(nativeTag.getCompoundOrEmpty("NeoForgeData").getCompoundOrEmpty(Player.PERSISTED_NBT_TAG)))
                &&verifiedState.test(nativeTag);
    }
    @FunctionalInterface private interface Check{boolean get()throws Exception;}
    private static boolean checked(ServerPlayer p,Check f){
        if(!live(p))return false;
        try{return f.get();}catch(Exception e){
            reject("shop","checkpoint","storage_or_verification_exception");
            LOG.warn("Player shop checkpoint unavailable for {}; no automatic monetary or item adjustment",p.getUUID(),e);
            return false;
        }
    }
    public static boolean ready(ServerPlayer p){return checked(p,()->ShopRecoveryJournal.ready(journal(p).read(),loaded(p)));}

    /** An uncommitted STUDY may already have written the raw item flag. Empty means
     * malformed checkpoint: conservatively withhold every raw unlock until reconciliation. */
    static String unresolvedStudy(ServerPlayer p){
        try{
            var entry=journal(p).read();var mark=loaded(p);
            if(ShopRecoveryJournal.ready(entry,mark))return null;
            if(entry==null||ShopRecoveryJournal.INVALID.equals(mark))return "";
            if(entry.kind()==ShopRecoveryJournal.Kind.STUDY)return entry.item();
            if(java.util.Objects.equals(mark,entry.previous())||java.util.Objects.equals(mark,entry.id()))return null;
            return "";
        }catch(Exception invalid){return "";}
    }

    /** Recheck a durable player file once when an offline owner/peer is first used.
     * The old SavedData mirror may lag a confirmed player-file grant or revoke across a crash. */
    static CompoundTag committedNativeResearch(net.minecraft.server.level.ServerLevel level,UUID owner){
        try{
            var server=level.getServer();
            if(!server.isSameThread())return null;
            var world=server.getWorldPath(LevelResource.ROOT);
            var pd=server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
            if(!Files.isDirectory(pd,LinkOption.NOFOLLOW_LINKS))return null;
            var root=readNative(pd.resolve(owner+".dat"),PLAYER_LIMIT);
            if(!PortNbt.hasUuid(root,"UUID")||!owner.equals(PortNbt.uuid(root,"UUID")))return null;
            var personal=root.getCompoundOrEmpty("NeoForgeData").getCompoundOrEmpty(Player.PERSISTED_NBT_TAG);
            if(!ShopRecoveryJournal.ready(new ShopRecoveryJournal(WorldDataPaths.directory(world),owner).read(),getMark(personal))
                    ||personal.getCompoundOrEmpty(ShopSaleRemovalProof.DEPOSIT).contains("Pending"))return null;
            return personal.getCompoundOrEmpty(CryptoEconomy.ID+"_studied_items").copy();
        }catch(IOException|RuntimeException invalid){return null;}
    }
    public static boolean legacy(ServerPlayer p){return checked(p,()->journal(p).read()==null&&loaded(p)==null);}
    static boolean cursorClear(net.minecraft.world.item.ItemStack stack){return stack!=null&&stack.isEmpty();}
    public static boolean begin(ServerPlayer p,UUID receipt,Kind kind,BigInteger cents,String itemId,int count){
        return checked(p,()->{
            if(!cursorClear(p.containerMenu.getCarried())){
                reject("shop","checkpoint_begin","cursor_not_empty");return false;
            }
            boolean accepted=journal(p).begin(loaded(p),receipt,
                    ShopRecoveryJournal.Kind.valueOf(kind.name()),cents,itemId,count);
            if(!accepted)reject("shop","checkpoint_begin","journal_refused");
            return accepted;
        });
    }
    /** Narrow exception for a proven, matching actual held-stack witness on an inventory sale only. */
    static boolean beginHeldInventorySale(ServerPlayer p,UUID receipt,BigInteger cents,String itemId,int count,CursorSaleWitness witness){
        return checked(p,()->witness!=null&&witness.authorized(p)&&journal(p).begin(loaded(p),receipt,
                ShopRecoveryJournal.Kind.SALE,cents,itemId,count));
    }
    public static boolean abortUntouched(ServerPlayer p,UUID receipt){
        return checked(p,()->{
            var j=journal(p);var e=j.read();
            // The raw study bit can survive while the marker is still previous.
            // Never abort that ambiguous mutation merely because the wallet says absent.
            if(e!=null&&e.kind()==ShopRecoveryJournal.Kind.STUDY&&ShopResearch.rawStudy(p,e.item())){
                reject("shop","checkpoint_abort","study_mutation_present");return false;
            }
            return j.abortUntouched(loaded(p),receipt);
        });
    }
    public static boolean sealed(ServerPlayer p,UUID receipt){
        return checked(p,()->journal(p).matches(loaded(p),receipt,Phase.SEALED));
    }
    public static boolean finished(ServerPlayer p,UUID receipt){
        return checked(p,()->journal(p).matches(loaded(p),receipt,Phase.COMMITTED));
    }
    // An abort never mutates the player or advances their marker. If one or more abandoned
    // attempts superseded the previous terminal record, its exact committed ID is still retained.
    static boolean previousCommit(ShopRecoveryJournal.Entry e,UUID marker,UUID ticket){
        return e!=null&&ticket!=null&&e.phase()==Phase.ABORTED&&ShopRecoveryJournal.ready(e,marker)
                &&ticket.equals(marker)&&ticket.equals(e.previous());
    }
    static boolean canRetireSale(boolean previousMatches,ShopWallet.ReceiptState wallet){
        return previousMatches&&wallet==ShopWallet.ReceiptState.APPLIED;
    }
    static boolean previousCommit(ServerPlayer player,UUID ticket){
        return checked(player,()->previousCommit(journal(player).read(),loaded(player),ticket));
    }
    public static boolean matches(ServerPlayer p,UUID ticket,Kind kind,BigInteger cents,String itemId,int count){
        return checked(p,()->{
            var e=journal(p).read();
            return e!=null&&(e.phase()==Phase.SEALED||e.phase()==Phase.COMMITTED)&&e.id().equals(ticket)
                    &&ticket.equals(loaded(p))&&kind!=null&&e.kind().name().equals(kind.name())
                    &&e.cents().equals(cents)&&e.count()==count&&e.item().equals(itemId);
        });
    }
    public static boolean finish(ServerPlayer p,UUID receipt){return checked(p,()->journal(p).finish(loaded(p),receipt));}

    // NeoForge 1.21.1 uses Mojang names at runtime. Target only PlayerList.save, not saveAll(), which would save every player.
    private static void nativeSave(ServerPlayer p)throws ReflectiveOperationException{
        if(targetedSave==null){targetedSave=PlayerList.class.getDeclaredMethod("save",ServerPlayer.class);targetedSave.setAccessible(true);}
        targetedSave.invoke(p.level().getServer().getPlayerList(),p);
    }
    private static void saveOwnerMeta(ServerPlayer p)throws ReflectiveOperationException,IOException{
        Path existing=p.level().getServer().getWorldPath(LevelResource.ROOT).resolve("level.dat");
        if(readNative(existing,LEVEL_LIMIT).getCompoundOrEmpty("Data").contains("Player"))
            throw new IOException("Unconverted embedded host snapshot; refusing checkpoint mutation");
        if(levelStorage==null){levelStorage=MinecraftServer.class.getDeclaredField("storageSource");levelStorage.setAccessible(true);}
        var access=(LevelStorageSource.LevelStorageAccess)levelStorage.get(p.level().getServer());
        // Same metadata writer as vanilla, using CURRENT world data, never an older level.dat.
        // No chunk/world flush or saveAll; verify the result below because vanilla catches IO errors.
        access.saveDataTag(p.level().getServer().getWorldData(),p.getUUID());
    }
    private static boolean hostMetadataMatches(ServerPlayer p)throws IOException{
        Path file=p.level().getServer().getWorldPath(LevelResource.ROOT).resolve("level.dat");
        return hostMetadataMatches(readNative(file,LEVEL_LIMIT),p.getUUID());
    }
    static boolean hostMetadataMatches(CompoundTag root,UUID owner){
        CompoundTag data=root.getCompoundOrEmpty("Data");
        return !data.contains("Player")&&PortNbt.hasUuid(data,"singleplayer_uuid")
                &&owner.equals(PortNbt.uuid(data,"singleplayer_uuid"));
    }
    static CompoundTag readNative(Path file,long limit)throws IOException{
        if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>limit)
            throw new IOException("Missing, oversized or nonregular player checkpoint");
        try(var raw=Files.newInputStream(file,StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS);
            var zipped=new GZIPInputStream(raw);var input=new DataInputStream(new BufferedInputStream(zipped))){
            return NbtIo.read(input,NbtAccounter.create(limit));
        }
    }
    public static boolean seal(ServerPlayer p,UUID receipt,Predicate<CompoundTag> verifiedNativeState){
        return seal(p,receipt,verifiedNativeState,null);
    }
    static boolean seal(ServerPlayer p,UUID receipt,Predicate<CompoundTag> verifiedNativeState,CursorSaleWitness witness){
        return checked(p,()->{
            if(witness!=null&&!witness.authorized(p))return false;
            var j=journal(p);
            if(verifiedNativeState==null||!j.canSeal(loaded(p),receipt)){
                reject("shop","checkpoint_seal","journal_or_proof_refused");return false;
            }
            stamp(p,receipt);
            nativeSave(p);
            Path pd=p.level().getServer().getWorldPath(LevelResource.PLAYER_DATA_DIR);
            if(!Files.isDirectory(pd,LinkOption.NOFOLLOW_LINKS)||
                    !proof(readNative(pd.resolve(p.getUUID()+".dat"),PLAYER_LIMIT),p.getUUID(),receipt,verifiedNativeState)){
                reject("shop","checkpoint_seal","native_player_proof_failed");return false;
            }
            if(p.level().getServer().isSingleplayerOwner(new net.minecraft.server.players.NameAndId(p.getGameProfile()))){
                // 26.3 loads the integrated host via level.dat's singleplayer_uuid into players/data.
                // The verified native player file remains the sole inventory/checkpoint source.
                // Bind metadata to that exact UUID so restart cannot load an older owner's save.
                saveOwnerMeta(p);
                if(!hostMetadataMatches(p)){
                    reject("shop","checkpoint_seal","host_disk_proof_failed");return false;
                }
            }
            // The separate cursor receipt becomes native-verified before the monetary sale may become SEALED.
            if(witness!=null&&(!witness.authorized(p)||!witness.markNative()))return false;
            boolean sealed=j.markSealed(receipt);
            if(!sealed)reject("shop","checkpoint_seal","seal_mark_refused");
            return sealed;
        });
    }

    /** Verify the actual previously saved native evidence, never rewrite a mismatch before issuing an item. */
    static boolean verifyCursorNative(ServerPlayer p,Predicate<CompoundTag> evidence){
        return checked(p,()->{
            if(evidence==null)return false;
            Path pd=p.level().getServer().getWorldPath(LevelResource.PLAYER_DATA_DIR);
            if(!Files.isDirectory(pd,LinkOption.NOFOLLOW_LINKS)||!evidence.test(readNative(pd.resolve(p.getUUID()+".dat"),PLAYER_LIMIT)))return false;
            if(p.level().getServer().isSingleplayerOwner(new net.minecraft.server.players.NameAndId(p.getGameProfile()))){
                if(!hostMetadataMatches(p))return false;
            }
            return true;
        });
    }

    /** Cursor release/delivery has its own token. It never advances the monetary checkpoint marker. */
    static boolean saveCursorState(ServerPlayer p,Predicate<CompoundTag> evidence){
        return checked(p,()->{
            if(evidence==null||!cursorClear(p.containerMenu.getCarried()))return false;
            nativeSave(p);
            Path pd=p.level().getServer().getWorldPath(LevelResource.PLAYER_DATA_DIR);
            if(!Files.isDirectory(pd,LinkOption.NOFOLLOW_LINKS)||!evidence.test(readNative(pd.resolve(p.getUUID()+".dat"),PLAYER_LIMIT)))return false;
            if(p.level().getServer().isSingleplayerOwner(new net.minecraft.server.players.NameAndId(p.getGameProfile()))){
                saveOwnerMeta(p);
                if(!hostMetadataMatches(p))return false;
            }
            return true;
        });
    }

    private static ShopWallet.ReceiptKind kindOf(ShopRecoveryJournal.Entry e){
        return switch(e.kind()){
            case SALE->ShopWallet.ReceiptKind.SALE;
            case BUY->ShopWallet.ReceiptKind.PURCHASE;
            case STUDY->ShopWallet.ReceiptKind.STUDY;
        };
    }

    enum Reconciliation { KEEP, FINISH, ABORT_UNTOUCHED }
    static Reconciliation decision(ShopRecoveryJournal.Entry e,UUID loaded,ShopWallet.ReceiptState wallet){
        if(e.phase()==Phase.SEALED&&e.id().equals(loaded)&&wallet==ShopWallet.ReceiptState.APPLIED)
            return Reconciliation.FINISH;
        // Paid purchases/studies apply their player mutation ONLY after a new successful debit.
        // Sales reserve before credit; absence of a sale credit says nothing about item removal.
        if(e.phase()==Phase.INTENT&&e.kind()!=ShopRecoveryJournal.Kind.SALE&&Objects.equals(e.previous(),loaded)
                &&wallet==ShopWallet.ReceiptState.ABSENT)return Reconciliation.ABORT_UNTOUCHED;
        return Reconciliation.KEEP;
    }
    /** Sale intent alone does NOT prove removal. For new team pins an unchanged authoritative
     * save with the previous checkpoint and no escrow proves the pre-removal crash boundary.
     * Legacy sales, unavailable storage, and ambiguous native/host evidence remain held. */
    private static boolean untouchedTeamSale(ServerPlayer player,ShopRecoveryJournal.Entry e,UUID mark,
                                             ShopWallet.ReceiptState wallet)throws IOException{
        if(e.phase()!=Phase.INTENT||e.kind()!=ShopRecoveryJournal.Kind.SALE||wallet!=ShopWallet.ReceiptState.ABSENT
                ||!Objects.equals(e.previous(),mark)||ShopDeposit.hasPending(player))return false;
        var server=player.level().getServer();
        Path pd=server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
        if(!Files.isDirectory(pd,LinkOption.NOFOLLOW_LINKS))return false;
        CompoundTag nativeTag=readNative(pd.resolve(player.getUUID()+".dat"),PLAYER_LIMIT);
        if(!proof(nativeTag,player.getUUID(),mark,tag->!tag.getCompoundOrEmpty("NeoForgeData")
                .getCompoundOrEmpty(Player.PERSISTED_NBT_TAG).getCompoundOrEmpty(ShopSaleRemovalProof.DEPOSIT).contains("Pending")))
            return false;
        if(server.isSingleplayerOwner(new net.minecraft.server.players.NameAndId(player.getGameProfile()))&&!hostMetadataMatches(player))
            return false;
        return com.sss.cryptoexchange.economy.TeamWallet.releaseProvenUntouchedSale(server,player.getUUID(),e.id(),e.cents());
    }
    @SubscribeEvent public static void onLogin(PlayerEvent.PlayerLoggedInEvent event){
        if(!(event.getEntity() instanceof ServerPlayer p))return;
        checked(p,()->{
            var e=journal(p).read();
            if(e==null||ShopRecoveryJournal.ready(e,loaded(p)))return false;
            ShopWallet.receiptStatusAsync(p.level().getServer(),p.getUUID(),e.id(),kindOf(e),e.cents()).thenAccept(status->
                p.level().getServer().execute(()->checked(p,()->{
                    var j=journal(p);
                    if(!e.equals(j.read()))return false; // another task already progressed this receipt
                    UUID mark=loaded(p);
                    if(untouchedTeamSale(p,e,mark,status))return j.abortUntouched(mark,e.id());
                    return switch(decision(e,mark,status)){
                        case FINISH->{
                            boolean done=j.finish(mark,e.id());
                            if(done&&p.level().getServer().getPlayerList().getPlayer(p.getUUID())==p)ShopResearch.publishCommitted(p);
                            if(done&&e.kind()==ShopRecoveryJournal.Kind.BUY){
                                var key=net.minecraft.resources.Identifier.tryParse(e.item());
                                var registry=net.minecraft.core.registries.BuiltInRegistries.ITEM;
                                if(key!=null&&registry.containsKey(key)){
                                    var item=registry.getValue(key);
                                    if(item!=null)ShopSaleHistory.recordPurchase(p.level().getServer(),p.getUUID(),e.id(),
                                            new net.minecraft.world.item.ItemStack(item),e.count());
                                }
                            }
                            yield done;
                        }
                        case ABORT_UNTOUCHED->{
                            boolean done=abortUntouched(p,e.id());
                            if(done&&p.level().getServer().getPlayerList().getPlayer(p.getUUID())==p){
                                if(e.kind()==ShopRecoveryJournal.Kind.STUDY)ShopResearch.discardPendingStudy(p,e.item());
                                ShopResearch.publishCommitted(p);
                            }
                            yield done;
                        }
                        case KEEP->{
                            reject("shop","recovery","checkpoint_review_required");
                            LOG.warn("Shop checkpoint requires review: player={}, receipt={}, kind={}, phase={}, journal={}, loaded={}",
                                p.getUUID(),e.id(),e.kind(),e.phase(),status,mark);yield false;
                        }
                    };
                })));
            return true;
        });
    }

    /** Operator-only inspection; no recovery action and no broadcast to other players. */
    static int inspect(net.minecraft.commands.CommandSourceStack source,ServerPlayer p){
        if(!source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)){source.sendFailure(net.minecraft.network.chat.Component.translatable("commands.generic.permission"));return 0;}
        try{
            var e=journal(p).read();
            UUID marker=loaded(p);
            if(e==null){
                source.sendSuccess(()->net.minecraft.network.chat.Component.literal("Shop: no checkpoint record; loaded marker="+marker),false);
                return 1;
            }
            String facts="Shop: player="+p.getUUID()+"; receipt="+e.id()+"; "+e.kind()+"/"+e.phase()+
                    "; cents="+e.cents()+"; item="+e.item()+" x"+e.count()+"; previous="+e.previous()+"; loaded="+marker;
            source.sendSuccess(()->net.minecraft.network.chat.Component.literal(facts),false);
            ShopWallet.receiptStatusAsync(p.level().getServer(),p.getUUID(),e.id(),kindOf(e),e.cents()).thenAccept(status->
                p.level().getServer().execute(()->source.sendSuccess(()->net.minecraft.network.chat.Component.literal(
                        "Shop receipt "+e.id()+": "+status+" (read-only; no items or balance changed)"),false)));
            return 1;
        }catch(Exception e){
            source.sendFailure(net.minecraft.network.chat.Component.literal("Shop recovery record unreadable. Keep the world backup; no changes made."));
            LOG.warn("Could not inspect checkpoint for {}",p.getUUID(),e);
            return 0;
        }
    }
}
