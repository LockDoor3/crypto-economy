package com.sss.cryptoeconomy;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import static com.sss.cryptoeconomy.CursorEscrowJournal.Phase.*;
import static com.sss.cryptoeconomy.DiagnosticProbe.reject;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/** The actual held item remains on the menu cursor. This exact receipt is only recovery evidence. */
@net.neoforged.fml.common.EventBusSubscriber(modid=CryptoEconomy.ID)
public final class CursorSaleWitness {
    static final String KEY="crypto_economy_shop_cursor";
    private static final java.util.Set<ServerPlayer> WAITING=java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private final ServerPlayer owner;
    private final LaptopMenu menu;
    private final CursorEscrowJournal journal;
    private final ItemStack original,expected;
    private CursorEscrowJournal.Entry entry;
    private CursorEscrowJournal.Phase releaseFrom;
    private CursorSaleWitness(ServerPlayer p,LaptopMenu menu,CursorEscrowJournal journal,CursorEscrowJournal.Entry e,ItemStack held){
        owner=p;this.menu=menu;this.journal=journal;entry=e;original=held;expected=held.copy();
    }

    static CursorEscrowJournal journal(ServerPlayer p){
        return new CursorEscrowJournal(WorldDataPaths.directory(p.level().getServer().getWorldPath(LevelResource.ROOT)),p.getUUID());
    }
    private static CompoundTag persistent(ServerPlayer p){return p.getPersistentData().getCompoundOrEmpty(Player.PERSISTED_NBT_TAG);}
    private static CompoundTag nativePersistent(CompoundTag root){return root.getCompoundOrEmpty("NeoForgeData").getCompoundOrEmpty(Player.PERSISTED_NBT_TAG);}
    static CompoundTag marker(ServerPlayer p){return persistent(p).getCompoundOrEmpty(KEY);}
    private static boolean markerPresent(ServerPlayer p){return persistent(p).contains(KEY);}
    private static void setMarker(ServerPlayer p,CompoundTag marker){
        CompoundTag parent=persistent(p);
        if(marker==null)parent.remove(KEY);else parent.put(KEY,marker);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG,parent);
    }
    private static CompoundTag encode(ServerPlayer p,ItemStack stack){return PortItemStacks.save(p.registryAccess(),stack);}
    private static ItemStack decode(ServerPlayer p,CompoundTag tag){return PortItemStacks.load(p.registryAccess(),tag);}
    private static boolean same(ItemStack a,ItemStack b){return ItemStack.isSameItemSameComponents(a,b);}
    UUID token(){return entry.token();}
    boolean exact(ServerPlayer p,ItemStack carried){
        return p==owner&&p.containerMenu==menu&&carried==original&&ItemStack.matches(carried,expected);
    }
    private static boolean exclusive(ServerPlayer p,LaptopMenu menu,ItemStack held){
        if(held.isEmpty()||menu.deposited()==held)return false;
        for(int i=0;i<p.getInventory().getContainerSize();i++)if(p.getInventory().getItem(i)==held)return false;
        return true;
    }
    boolean matchesSelected(ItemStack stack){return !stack.isEmpty()&&same(stack,expected);}
    boolean isCarriedReference(ItemStack stack){return stack==original;}
    void invalidate(){dispute();}
    boolean authorized(ServerPlayer p){
        try{
            return exact(p,menu.getCarried())&&exclusive(p,menu,menu.getCarried())&&entry.equals(journal.read())
                    &&(entry.phase()==HELD_INTENT||entry.phase()==HELD_NATIVE)
                    &&CursorEscrowJournal.nativeMatches(entry,HELD_NATIVE,marker(p));
        }catch(Exception unavailable){reject("shop","cursor_escrow","evidence_unavailable");return false;}
    }
    static CursorSaleWitness arm(ServerPlayer p,LaptopMenu menu,CursorSaleWitness current){
        if(p==null||p.containerMenu!=menu||menu.getCarried().isEmpty())return null;
        if(current!=null)return current.authorized(p)?current:null;
        // A previous orphan/mismatched native marker must never be replaced by a fresh gesture.
        if(markerPresent(p))return null;
        ItemStack held=menu.getCarried();
        if(held.getCount()>held.getMaxStackSize()||held.getCount()>127||!exclusive(p,menu,held))return null;
        try{
            var sidecar=journal(p);
            var e=sidecar.begin(UUID.randomUUID(),encode(p,held));
            if(e==null){reject("shop","cursor_escrow","recovery_pending");return null;}
            setMarker(p,CursorEscrowJournal.marker(e,HELD_NATIVE));
            return new CursorSaleWitness(p,menu,sidecar,e,held);
        }catch(Exception unavailable){reject("shop","cursor_escrow","intent_write_failed");return null;}
    }
    boolean nativeProof(CompoundTag root){
        return CursorEscrowJournal.nativeMatches(entry,HELD_NATIVE,nativePersistent(root).getCompoundOrEmpty(KEY));
    }
    /** Called only after BOTH native player and integrated-owner checkpoints verified the exact item. */
    boolean markNative(){
        try{
            if(entry.phase()==HELD_NATIVE)return entry.equals(journal.read());
            return advance(HELD_NATIVE,-1);
        }catch(Exception unavailable){reject("shop","cursor_escrow","native_mark_failed");return false;}
    }
    private boolean advance(CursorEscrowJournal.Phase phase,int slot)throws java.io.IOException{
        var next=journal.transition(entry,phase,slot);
        if(next==null)return false;
        entry=next;return true;
    }
    boolean retireUntouched(){
        try{
            if(entry.phase()!=HELD_INTENT||!authorized(owner)||!advance(RELEASED,-1))return false;
            setMarker(owner,null);return true;
        }catch(Exception unavailable){reject("shop","cursor_escrow","untouched_retirement_failed");return false;}
    }
    private void dispute(){
        try{if(entry.phase()!=DISPUTED&&entry.phase()!=RELEASED)advance(DISPUTED,entry.destination());}
        catch(Exception unavailable){reject("shop","cursor_escrow","dispute_write_failed");}
    }
    private static void notice(ServerPlayer p){
        p.sendSystemMessage(Component.translatableWithFallback("crypto_economy.shop.cursor_recovery_pending",
                "Cursor item evidence is reserved for recovery; no automatic duplicate will be issued."),false);
    }

    /** Before ANY ordinary cursor release. A failed sidecar write must not permit an outside drop. */
    boolean beforeRelease(){
        if(!exact(owner,menu.getCarried())||!exclusive(owner,menu,menu.getCarried())
                ||!CursorEscrowJournal.nativeMatches(entry,HELD_NATIVE,marker(owner))){
            dispute();return false;
        }
        try{
            if(entry.phase()==RELEASE_INTENT)return entry.equals(journal.read());
            releaseFrom=entry.phase();
            return advance(RELEASE_INTENT,-1);
        }catch(Exception unavailable){reject("shop","cursor_escrow","release_intent_write_failed");return false;}
    }
    /** Only the already recorded actual carried object may be removed on a mandatory failed release. */
    void mandatoryHold(){
        if(exact(owner,menu.getCarried())){
            // The token and full item already exist in the sidecar (or its sealed native mirror).
            // Do not publish a second item/drop while the release cannot be proven.
            menu.setCarried(ItemStack.EMPTY);
            dispute();notice(owner);
        }else dispute();
    }
    int localMatchingCount(){
        int total=0;
        for(int i=0;i<36;i++){var stack=owner.getInventory().getItem(i);if(!stack.isEmpty()&&same(stack,expected))total+=stack.getCount();}
        var deposited=menu.deposited();
        if(!deposited.isEmpty()&&same(deposited,expected))total+=deposited.getCount();
        return total;
    }
    /** True means the very same held object still owns the live witness after a proven internal no-op. */
    boolean finishRelease(int localBefore,boolean internal){
        if(entry.phase()!=RELEASE_INTENT){dispute();return false;}
        try{
            if(internal&&exact(owner,menu.getCarried())&&localMatchingCount()==localBefore
                    &&releaseFrom!=null&&(releaseFrom==HELD_NATIVE||releaseFrom==HELD_INTENT)){
                // Native menu left the carried item untouched; do not claim new custody.
                if(advance(releaseFrom,-1))return true;
                dispute();return false;
            }
            if(internal&&menu.getCarried().isEmpty()&&localMatchingCount()-localBefore==expected.getCount()){
                CompoundTag released=CursorEscrowJournal.marker(entry,RELEASED);
                setMarker(owner,released);
                if(ShopRecovery.saveCursorState(owner,snapshotProof(owner,released))&&advance(RELEASED,-1)){
                    setMarker(owner,null);return false;
                }
                dispute();notice(owner);return false;
            }
            // Outside drop, death, split/swap, or otherwise unproven release. The receipt is audit-only.
            // Retain full original item evidence; never recreate it merely from this record after a crash.
            if(advance(RELEASE_OBSERVED,-1))setMarker(owner,null);
            else {dispute();notice(owner);}
        }catch(Exception unavailable){dispute();notice(owner);}
        return false;
    }

    /** Disconnect is a known transfer to guarded evidence, not the unsafe vanilla unsaved cursor. */
    void reserveLogout(){
        if(!exact(owner,menu.getCarried())){dispute();return;}
        try{
            if(entry.phase()!=HELD_NATIVE||!authorized(owner)||!advance(RESERVE_INTENT,-1)){mandatoryHold();return;}
            menu.setCarried(ItemStack.EMPTY);
            CompoundTag reserved=CursorEscrowJournal.marker(entry,RESERVED);
            setMarker(owner,reserved);
            if(!ShopRecovery.saveCursorState(owner,snapshotProof(owner,reserved))||!advance(RESERVED,-1)){
                dispute();notice(owner);
            }
        }catch(Exception unavailable){mandatoryHold();}
    }
    private static java.util.function.Predicate<CompoundTag> snapshotProof(ServerPlayer p,CompoundTag expectedMarker){
        UUID actor=p.getUUID();
        ListTag inventory=PortItemStacks.inventory(p.registryAccess(),p.getInventory());
        var problems=new net.minecraft.util.ProblemReporter.Collector();
        var snapshot=net.minecraft.world.level.storage.TagValueOutput.createWithContext(problems,p.registryAccess());
        p.saveWithoutId(snapshot);
        if(!problems.isEmpty())throw new IllegalStateException("Cannot encode exact native cursor equipment proof");
        var equipment=snapshot.buildResult().get("equipment");
        CompoundTag deposit=persistent(p).getCompoundOrEmpty(ShopSaleRemovalProof.DEPOSIT).copy();
        return root->root!=null&&com.sss.cryptoeconomy.PortNbt.hasUuid(root,"UUID")&&actor.equals(com.sss.cryptoeconomy.PortNbt.uuid(root,"UUID"))
                &&expectedMarker.equals(nativePersistent(root).getCompoundOrEmpty(KEY))
                &&inventory.equals(root.get("Inventory"))
                &&java.util.Objects.equals(equipment,root.get("equipment"))
                &&deposit.equals(nativePersistent(root).getCompoundOrEmpty(ShopSaleRemovalProof.DEPOSIT));
    }

    private static boolean readyToDeliver(ServerPlayer p){
        return p.containerMenu==p.inventoryMenu&&p.containerMenu.getCarried().isEmpty()&&!ShopDeposit.hasPending(p)
                &&p.getInventory().getFreeSlot()>=0&&ShopRecovery.ready(p);
    }
    private static void waitReserved(ServerPlayer p){if(WAITING.add(p))notice(p);}
    private static void retryReserved(ServerPlayer p){
        if(!WAITING.contains(p)||p.tickCount%100!=0||p.containerMenu!=p.inventoryMenu||
                !p.containerMenu.getCarried().isEmpty()||ShopDeposit.hasPending(p)||p.getInventory().getFreeSlot()<0)return;
        recoverLogin(p);
    }
    private static boolean issueDelivery(ServerPlayer p,CursorEscrowJournal journal,CursorEscrowJournal.Entry delivery,ItemStack stack)throws java.io.IOException{
        // Call only AFTER the unique durable DELIVERY_INTENT, and never retry issuance from that phase.
        int slot=delivery.destination();
        if(slot<0||slot>=36||!p.getInventory().getItem(slot).isEmpty()){
            journal.transition(delivery,DISPUTED,slot);return false;
        }
        var deliveryMarker=CursorEscrowJournal.marker(delivery,DELIVERY_INTENT);
        setMarker(p,deliveryMarker);
        p.getInventory().setItem(slot,stack);p.getInventory().setChanged();
        if(ShopRecovery.saveCursorState(p,snapshotProof(p,deliveryMarker))&&journal.transition(delivery,RELEASED,slot)!=null){
            setMarker(p,null);p.containerMenu.broadcastChanges();return true;
        }
        journal.transition(delivery,DISPUTED,slot);return false;
    }
    static void recoverLogin(ServerPlayer p){
        try{
            var j=journal(p);var e=j.read();var m=marker(p);
            if(e==null){WAITING.remove(p);if(markerPresent(p))notice(p);return;}
            if(e.phase()==RELEASED){
                WAITING.remove(p);
                if(CursorEscrowJournal.nativeMatches(e,RELEASED,m)||
                        e.destination()>=0&&CursorEscrowJournal.nativeMatches(e,DELIVERY_INTENT,m))setMarker(p,null);
                else if(markerPresent(p))notice(p);
                return;
            }
            if(e.phase()==RELEASE_OBSERVED&&!markerPresent(p)){WAITING.remove(p);return;}
            if(e.phase()==DELIVERY_INTENT&&CursorEscrowJournal.nativeMatches(e,DELIVERY_INTENT,m)
                    &&ItemStack.matches(p.getInventory().getItem(e.destination()),decode(p,e.stack()))){
                // Finalize a proven persisted delivery, not re-issue it and not repair mismatching files.
                WAITING.remove(p);
                if(ShopRecovery.verifyCursorNative(p,snapshotProof(p,m))&&j.transition(e,RELEASED,e.destination())!=null)
                    setMarker(p,null);
                else {j.transition(e,DISPUTED,e.destination());notice(p);}
                return;
            }
            if(!CursorEscrowJournal.deliverable(e,m)){
                WAITING.remove(p);
                if(e.phase()!=DISPUTED)j.transition(e,DISPUTED,e.destination());
                notice(p);return;
            }
            // Only a verified, intentionally reserved clean disconnect can deliver automatically.
            // Check both existing native files before issuing, without making a fresh save to conceal divergence.
            if(!readyToDeliver(p)){waitReserved(p);return;}
            if(!ShopRecovery.verifyCursorNative(p,root->root!=null&&com.sss.cryptoeconomy.PortNbt.hasUuid(root,"UUID")&&p.getUUID().equals(com.sss.cryptoeconomy.PortNbt.uuid(root,"UUID"))
                    &&CursorEscrowJournal.nativeMatches(e,RESERVED,nativePersistent(root).getCompoundOrEmpty(KEY)))){
                WAITING.remove(p);j.transition(e,DISPUTED,e.destination());notice(p);return;
            }
            int slot=p.getInventory().getFreeSlot();
            var stack=decode(p,e.stack());
            if(slot<0||slot>=36||stack.isEmpty()||stack.getCount()>stack.getMaxStackSize()
                    ||!encode(p,stack).equals(e.stack())){
                WAITING.remove(p);j.transition(e,DISPUTED,e.destination());notice(p);return;
            }
            WAITING.remove(p);
            var delivery=j.transition(e,DELIVERY_INTENT,slot);
            if(delivery==null){notice(p);return;}
            if(!issueDelivery(p,j,delivery,stack))notice(p);
        }catch(Exception unavailable){WAITING.remove(p);reject("shop","cursor_escrow","recovery_unavailable");notice(p);}
    }

    /** Explicit operator confirmation only, after independently verifying whether the item exists.
        Ambiguous records never auto-issue. A previous delivery attempt is not restored twice. */
    static int reconcile(net.minecraft.commands.CommandSourceStack source,ServerPlayer p,UUID token,boolean restore){
        if(!source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))return 0;
        try{
            var j=journal(p);var e=j.read();var m=marker(p);
            if(p.containerMenu!=p.inventoryMenu||!p.containerMenu.getCarried().isEmpty()||
                    ShopDeposit.hasPending(p)||!ShopRecovery.ready(p)){
                source.sendFailure(Component.literal("Cursor reconciliation refused: check empty cursor and wallet recovery."));
                return 0;
            }
            if(e==null||e.phase()!=DISPUTED||!e.token().equals(token)){
                // An observed external/native release is not a grant. Only explicit operator
                // confirmation may move that exact token into the ordinary disputed workflow.
                // No existing unresolved active receipt or conflicting native marker is replaced.
                if(markerPresent(p)||(e=j.promoteObserved(token))==null){
                    source.sendFailure(Component.literal("Cursor reconciliation refused: check exact receipt token, phase and existing active evidence."));
                    return 0;
                }
            }
            boolean knownMarker=!markerPresent(p)||CursorEscrowJournal.nativeMatches(e,HELD_NATIVE,m)
                    ||CursorEscrowJournal.nativeMatches(e,RESERVED,m)||CursorEscrowJournal.nativeMatches(e,RELEASED,m)
                    ||e.destination()>=0&&CursorEscrowJournal.nativeMatches(e,DELIVERY_INTENT,m);
            // A confirmed-present acknowledgement can retire a failed DELIVERY_INTENT whose older
            // exact native marker is still RESERVED/HELD; it can never authorize another delivery.
            if(!restore&&e.destination()>=0){
                var predecessor=e.next(e.phase(),-1);
                knownMarker=knownMarker||CursorEscrowJournal.nativeMatches(predecessor,RESERVED,m)
                        ||CursorEscrowJournal.nativeMatches(predecessor,HELD_NATIVE,m);
            }
            if(!knownMarker){source.sendFailure(Component.literal("Cursor marker conflicts with the exact receipt; preserve it for review."));return 0;}
            if(!restore){
                CompoundTag acknowledged=CursorEscrowJournal.marker(e,RELEASED);
                setMarker(p,acknowledged);
                if(!ShopRecovery.saveCursorState(p,snapshotProof(p,acknowledged))||j.acknowledgePresent(token)==null){
                    source.sendFailure(Component.literal("Cursor acknowledgement could not be proven; evidence retained."));return 0;
                }
                setMarker(p,null);WAITING.remove(p);
                source.sendSuccess(()->Component.literal("Cursor evidence acknowledged. No item or balance issued."),false);return 1;
            }
            if(e.destination()!=-1||CursorEscrowJournal.nativeMatches(e,RELEASED,m)){
                source.sendFailure(Component.literal("Prior delivery/release evidence; another issuance is refused."));return 0;
            }
            int slot=p.getInventory().getFreeSlot();var stack=decode(p,e.stack());
            if(slot<0||slot>=36||stack.isEmpty()||stack.getCount()>stack.getMaxStackSize()||!encode(p,stack).equals(e.stack())){
                source.sendFailure(Component.literal("No safe empty slot or invalid exact cursor item; evidence retained."));return 0;
            }
            var delivery=j.beginDisputedDelivery(token,slot);
            if(delivery==null||!issueDelivery(p,j,delivery,stack)){
                source.sendFailure(Component.literal("Cursor delivery unconfirmed; never retry a disputed delivery."));return 0;
            }
            WAITING.remove(p);
            source.sendSuccess(()->Component.literal("Exact cursor item delivered once under the confirmed recovery receipt."),false);return 1;
        }catch(Exception unavailable){
            reject("shop","cursor_escrow","manual_reconciliation_failed");
            source.sendFailure(Component.literal("Cursor reconciliation unavailable; preserve the evidence."));return 0;
        }
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event){
        if(event.getEntity() instanceof ServerPlayer p){
            WAITING.remove(p);
            if(p.containerMenu instanceof LaptopMenu laptop)laptop.cursorLogout();
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event){
        if(event.getEntity() instanceof ServerPlayer p&&p.containerMenu instanceof LaptopMenu laptop)laptop.cursorDeath();
    }
    @SubscribeEvent public static void onLogin(PlayerEvent.PlayerLoggedInEvent event){
        if(event.getEntity() instanceof ServerPlayer p)recoverLogin(p);
    }
    @SubscribeEvent public static void onRespawn(PlayerEvent.PlayerRespawnEvent event){
        if(event.getEntity() instanceof ServerPlayer p)recoverLogin(p);
    }

    @SubscribeEvent public static void onTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event){
        if(event.getEntity() instanceof ServerPlayer p)retryReserved(p);
    }
    static int inspectArchives(net.minecraft.commands.CommandSourceStack source,ServerPlayer p){
        if(!source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))return 0;
        try{
            var j=journal(p);var ids=j.archiveTokens();
            if(ids.isEmpty())source.sendSuccess(()->Component.literal("No archived observed cursor receipts."),false);
            else for(UUID id:ids)source.sendSuccess(()->Component.literal("Observed cursor receipt: "+id),false);
            return 1;
        }catch(Exception unavailable){
            source.sendFailure(Component.literal("Cursor archive unavailable: preserve its records for reconciliation."));
            return 0;
        }
    }
    static int inspectToken(net.minecraft.commands.CommandSourceStack source,ServerPlayer p,UUID token){
        if(!source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))return 0;
        try{
            var j=journal(p);var e=j.read();
            boolean archived=e==null||!e.token().equals(token);
            if(archived)e=j.readArchive(token);
            if(e==null){source.sendFailure(Component.literal("No exact owner-scoped cursor receipt with that token."));return 0;}
            String facts=(archived?"Archived":"Active")+" cursor receipt: token="+e.token()+"; phase="+e.phase()
                    +"; item="+decode(p,e.stack()).getItem().getDescriptionId()+"; count="+decode(p,e.stack()).getCount()
                    +"; destination="+e.destination()+" (read-only; exact item data is retained in the world record)";
            source.sendSuccess(()->Component.literal(facts),false);return 1;
        }catch(Exception unavailable){
            source.sendFailure(Component.literal("Cursor receipt unavailable: preserve its records for reconciliation."));
            return 0;
        }
    }
    static int inspect(net.minecraft.commands.CommandSourceStack source,ServerPlayer p){
        if(!source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))return 0;
        try{
            var j=journal(p);var e=j.read();long archive=j.archiveCount();
            String facts=e==null?"Cursor escrow: no active record; archive="+archive:
                    "Cursor escrow: token="+e.token()+"; phase="+e.phase()+"; item="+decode(p,e.stack()).getItem().getDescriptionId()
                            +"; count="+decode(p,e.stack()).getCount()+"; archive="+archive;
            source.sendSuccess(()->Component.literal(facts+" (read-only; no automatic issue from disputed records)"),false);
            return 1;
        }catch(Exception unavailable){
            source.sendFailure(Component.literal("Cursor escrow unavailable: preserve its records for reconciliation."));
            return 0;
        }
    }
}
