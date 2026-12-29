package com.sss.cryptoeconomy;

import static com.sss.cryptoeconomy.DiagnosticProbe.reject;

import com.sss.cryptoexchange.economy.ShopWallet;
import java.math.BigInteger;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.world.inventory.Slot;
import net.minecraft.core.registries.BuiltInRegistries;
import static com.sss.cryptoeconomy.ShopSaleRemovalProof.DEPOSIT;
import static com.sss.cryptoeconomy.ShopSaleRemovalProof.DEPOSIT_REMAINS;
import static com.sss.cryptoeconomy.ShopSaleRemovalProof.INVENTORY_COUNTS;
import static com.sss.cryptoeconomy.ShopSaleRemovalProof.SLOTS;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.bus.api.SubscribeEvent;

/** One player-owned input slot; deposits and pending sale reservations share the inventory save. */
@net.neoforged.fml.common.EventBusSubscriber(modid=CryptoEconomy.ID)
public final class ShopDeposit extends SimpleContainer {
    private static final String KEY=DEPOSIT;
    private static final String HOLD="RecoveryHold",CAP_WAIT="AwaitingWalletCapacity";
    private static final Map<ServerPlayer,UUID> WARNED=new WeakHashMap<>();
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private static final BigInteger MAX_CENTS=com.sss.cryptoexchange.economy.ExchangeRates.MAX_USDT.movePointRight(2).toBigIntegerExact();
    private static final String STACK="Stack",PENDING="Pending";
    static final int MAX_BULK_COUNT=36*127;
    private static final Map<MinecraftServer,Set<UUID>> IN_FLIGHT=new WeakHashMap<>();
    private final ServerPlayer owner;
    enum Sale{ACCEPTED,REJECTED,PENDING}
    private record Reserved(UUID id,ItemStack stack,BigInteger cents,UUID origin,UUID team){}

    ShopDeposit(ServerPlayer owner){
        super(1);
        this.owner=owner;
        if(owner!=null)setItem(0,PortItemStacks.load(owner.registryAccess(),state(owner).getCompoundOrEmpty(STACK)));
    }

    @Override public void setChanged(){
        super.setChanged();
        if(owner!=null){
            CompoundTag data=state(owner);
            if(getItem(0).isEmpty())data.remove(STACK);
            else data.put(STACK,PortItemStacks.save(owner.registryAccess(),getItem(0)));
            store(owner,data);
        }
    }

    static boolean hasPending(ServerPlayer player){return state(player).contains(PENDING);}

    private static boolean live(ServerPlayer p){
        return p!=null&&p.level().getServer().isSameThread()&&p.isAlive()&&p.level().getServer().getPlayerList().getPlayer(p.getUUID())==p;
    }

    private boolean valid(BigInteger cents,UUID origin){
        return live(owner)&&com.sss.cryptoexchange.economy.TeamWallet.routingAvailable(owner.level().getServer())&&origin!=null&&cents!=null&&cents.signum()>0&&cents.compareTo(MAX_CENTS)<=0;
    }

    Sale sell(int count,BigInteger cents,UUID origin){
        if(!valid(cents,origin)){reject("shop","deposit_sale","invalid_terms_or_owner");return Sale.REJECTED;}
        ItemStack before=getItem(0).copy();
        if(count<1||count>before.getCount()||before.getCount()>127||ShopSaleEligibility.damaged(before)){
            reject("shop","deposit_sale","quantity_or_wear_invalid");return Sale.REJECTED;
        }
        if(hasPending(owner)){reject("shop","sale","recovery_pending");return Sale.PENDING;}
        var team=com.sss.cryptoexchange.economy.TeamWallet.activeShopTeam(owner.level().getServer(),owner.getUUID());
        var held=new Reserved(UUID.randomUUID(),before.copyWithCount(count),cents,origin,team);
        int remainder=before.getCount()-count;
        var pending=describe(held,remainder,null);
        if(!open(held)){reject("shop","sale","checkpoint_begin_refused");return Sale.PENDING;}
        savePending(pending);
        setItem(0,remainder==0?ItemStack.EMPTY:before.copyWithCount(remainder));
        return sealAndSubmit(held,pending);
    }

    Sale sellInventory(ItemStack stack,BigInteger cents,UUID origin,Map<Slot,ItemStack> selected){
        return sellInventory(stack,cents,origin,selected,null);
    }
    boolean readyForHeldSale(BigInteger cents,UUID origin){
        return valid(cents,origin)&&!hasPending(owner)&&ShopRecovery.ready(owner);
    }
    Sale sellInventoryHeld(ItemStack stack,BigInteger cents,UUID origin,Map<Slot,ItemStack> selected,CursorSaleWitness witness){
        if(witness==null||!witness.authorized(owner)||!witness.matchesSelected(stack)){
            reject("shop","held_sale","cursor_witness_mismatch");return Sale.REJECTED;
        }
        return sellInventory(stack,cents,origin,selected,witness);
    }
    private Sale sellInventory(ItemStack stack,BigInteger cents,UUID origin,Map<Slot,ItemStack> selected,CursorSaleWitness witness){
        if(!valid(cents,origin)||stack.isEmpty()||ShopSaleEligibility.damaged(stack)||stack.getCount()>MAX_BULK_COUNT||selected.isEmpty()
                ||selected.size()>SLOTS){reject("shop","inventory_sale","invalid_terms_or_selection");return Sale.REJECTED;}
        if(hasPending(owner)){reject("shop","sale","recovery_pending");return Sale.PENDING;}
        int[] counts=new int[SLOTS];
        int total=0;
        for(var row:selected.entrySet()){
            Slot slot=row.getKey();
            ItemStack expected=row.getValue();
            if(slot==null||expected==null||expected.isEmpty()||slot.container!=owner.getInventory()
                    ||!slot.mayPickup(owner)||!ItemStack.matches(slot.getItem(),expected)
                    ||witness!=null&&witness.isCarriedReference(slot.getItem())
                    ||!ItemStack.isSameItemSameComponents(stack,expected)){
                reject("shop","inventory_sale","slot_or_stack_changed");return Sale.REJECTED;
            }
            int index=slot.getContainerSlot(),count=expected.getCount();
            if(index<0||index>=SLOTS||counts[index]!=0||count>127){
                reject("shop","inventory_sale","duplicate_or_invalid_slot");return Sale.REJECTED;
            }
            counts[index]=count;
            total+=count;
        }
        if(total!=stack.getCount()){reject("shop","inventory_sale","count_mismatch");return Sale.REJECTED;}
        var team=com.sss.cryptoexchange.economy.TeamWallet.activeShopTeam(owner.level().getServer(),owner.getUUID());
        var held=new Reserved(UUID.randomUUID(),stack.copy(),cents,origin,team);
        var pending=describe(held,-1,counts);
        if(witness!=null)com.sss.cryptoeconomy.PortNbt.putUuid(pending,"CursorWitness",witness.token());
        if(!open(held,witness)){reject("shop","sale","checkpoint_begin_refused");return Sale.PENDING;}
        savePending(pending);
        selected.keySet().forEach(slot->slot.set(ItemStack.EMPTY));
        owner.getInventory().setChanged();
        return sealAndSubmit(held,pending,witness);
    }

    private boolean open(Reserved held){return open(held,null);}
    private boolean open(Reserved held,CursorSaleWitness witness){
        var item=BuiltInRegistries.ITEM.getKey(held.stack().getItem());
        // Before taking ownership only; records already in escrow must still settle.
        if(item==null||MiningEquipmentTrade.blocked(held.stack()))return false;
        UUID ticket=receipt(owner,held);
        boolean begun=witness==null?ShopRecovery.begin(owner,ticket,ShopRecovery.Kind.SALE,
                held.cents(),item.toString(),held.stack().getCount()):
                ShopRecovery.beginHeldInventorySale(owner,ticket,held.cents(),item.toString(),held.stack().getCount(),witness);
        if(!begun)return false;
        if(held.team()==null)return true;
        // A durable, capacity-reserving team pin must exist before touching any inventory.
        var result=com.sss.cryptoexchange.economy.TeamWallet.pinShopSale(owner.level().getServer(),owner.getUUID(),held.team(),ticket,held.cents());
        if(result==com.sss.cryptoexchange.economy.TeamWallet.Result.APPLIED)return true;
        if(result==com.sss.cryptoexchange.economy.TeamWallet.Result.REJECTED)ShopRecovery.abortUntouched(owner,ticket);
        // Ambiguous storage failure leaves intent/possible pin in place, never removes items.
        return false;
    }

    private Sale sealAndSubmit(Reserved held,CompoundTag proof){return sealAndSubmit(held,proof,null);}
    private Sale sealAndSubmit(Reserved held,CompoundTag proof,CursorSaleWitness witness){
        if(!ShopRecovery.seal(owner,receipt(owner,held),root->ShopSaleRemovalProof.matches(root,owner.getUUID(),proof)
                &&(witness==null||witness.nativeProof(root)),witness)){
            warn(owner,held.id(),"unverified inventory checkpoint");
            return Sale.PENDING;
        }
        submitCredit(owner,held,proof);
        return Sale.ACCEPTED;
    }

    private static UUID receipt(ServerPlayer p,Reserved held){return ShopWallet.saleReceipt(p.getUUID(),held.id());}

    private CompoundTag describe(Reserved held,int remainder,int[] counts){
        var pending=new CompoundTag();
        com.sss.cryptoeconomy.PortNbt.putUuid(pending,"Owner",owner.getUUID());
        com.sss.cryptoeconomy.PortNbt.putUuid(pending,"Id",held.id());
        com.sss.cryptoeconomy.PortNbt.putUuid(pending,"ShopSession",held.origin());
        if(held.team()!=null)com.sss.cryptoeconomy.PortNbt.putUuid(pending,"TeamAccount",held.team());
        pending.put(STACK,PortItemStacks.save(owner.registryAccess(),held.stack().copyWithCount(1)));
        pending.putInt("Count",held.stack().getCount());
        pending.putString("Cents",held.cents().toString());
        pending.putInt(DEPOSIT_REMAINS,remainder);
        if(counts!=null)pending.putIntArray(INVENTORY_COUNTS,counts);
        return pending;
    }

    private void savePending(CompoundTag pending){
        var data=state(owner);
        data.put(PENDING,pending.copy());
        store(owner,data);
    }

    private static synchronized boolean claim(MinecraftServer server,UUID receipt){
        return IN_FLIGHT.computeIfAbsent(server,key->new HashSet<>()).add(receipt);
    }

    private static synchronized void release(MinecraftServer server,UUID receipt){
        var pending=IN_FLIGHT.get(server);
        if(pending!=null&&pending.remove(receipt)&&pending.isEmpty())IN_FLIGHT.remove(server);
    }

    private static void warn(ServerPlayer p,UUID id,String reason){
        if(id.equals(WARNED.put(p,id)))return;
        reject("shop","recovery",switch(reason){
            case "unverified inventory checkpoint" -> "inventory_checkpoint_unverified";
            case "wallet rejected; escrow retained" -> "wallet_receipt_refused";
            case "wallet acknowledged but final checkpoint unconfirmed" -> "final_checkpoint_unconfirmed";
            case "legacy, held or incomplete sale record" -> "incomplete_or_held_record";
            case "sale terms or native marker disagree with recovery record" -> "terms_or_marker_conflict";
            case "no matching sealed inventory checkpoint" -> "sealed_checkpoint_missing";
            case "previous sale not confirmed by exact wallet receipt" -> "previous_receipt_unconfirmed";
            default -> "manual_review";
        });
        LOG.warn("Shop sale held for review: player={}, operation={}, reason={}",p.getUUID(),id,reason);
        p.sendSystemMessage(Component.translatable("crypto_economy.shop.sell_held"),false);
    }

    private static boolean sameTerms(ServerPlayer p,Reserved held){
        var item=BuiltInRegistries.ITEM.getKey(held.stack().getItem());
        return item!=null&&ShopRecovery.matches(p,receipt(p,held),ShopRecovery.Kind.SALE,
                held.cents(),item.toString(),held.stack().getCount());
    }

    private static void submitCredit(ServerPlayer player,Reserved held,CompoundTag expected){
        MinecraftServer server=player.level().getServer();
        UUID actor=player.getUUID(),ticket=receipt(player,held);
        if(!live(player)||!state(player).getCompoundOrEmpty(PENDING).equals(expected)
                ||expected.contains(HOLD)||!com.sss.cryptoeconomy.PortNbt.hasUuid(expected,"Owner")||!actor.equals(com.sss.cryptoeconomy.PortNbt.uuid(expected,"Owner"))
                ||!ShopRecovery.sealed(player,ticket)||!sameTerms(player,held))return;
        if(!claim(server,ticket))return;
        // Exact wallet receipt is reused only with the proven inventory checkpoint. No worker touches slots.
        ShopWallet.creditReservedAsync(server,actor,held.id(),held.cents(),held.team()).whenComplete((result,failure)->
            server.execute(()->{
                release(server,ticket);
                if(!live(player)||!state(player).getCompoundOrEmpty(PENDING).equals(expected)||!ShopRecovery.sealed(player,ticket)||!sameTerms(player,held))return;
                if(failure!=null||result==null||result==ShopWallet.ReservedCredit.RETRY){
                    reject("shop","credit","wallet_retry");return;
                }
                if(result==ShopWallet.ReservedCredit.FULL){
                    if(!expected.getBooleanOr(CAP_WAIT, false)){
                        reject("shop","credit","balance_capacity_wait");
                        var data=state(player);
                        data.getCompoundOrEmpty(PENDING).putBoolean(CAP_WAIT,true);
                        store(player,data);
                        player.sendSystemMessage(Component.translatable("crypto_economy.shop.sell_wait_capacity"),false);
                    }
                    return;
                }
                if(result!=ShopWallet.ReservedCredit.APPLIED){
                    // An incompatible existing wallet receipt must never pay a second time in items.
                    var data=state(player);
                    data.getCompoundOrEmpty(PENDING).putString(HOLD,"wallet_rejected");
                    store(player,data);
                    warn(player,held.id(),"wallet rejected; escrow retained");
                    return;
                }
                if(!ShopRecovery.finish(player,ticket)){
                    warn(player,held.id(),"wallet acknowledged but final checkpoint unconfirmed");
                    return;
                }
                complete(player,held);
                player.containerMenu.broadcastChanges();
            }));
    }

    private static void complete(ServerPlayer p,Reserved held){
        ShopSaleHistory.recordSale(p.level().getServer(),p.getUUID(),receipt(p,held),held.stack(),held.stack().getCount());
        clearPending(p);
        if(held.origin()!=null&&p.containerMenu instanceof LaptopMenu shop)
            shop.confirmedSale(held.origin(),held.id(),held.cents());
    }

    @SubscribeEvent public static void update(PlayerTickEvent.Post event){
        if(!(event.getEntity() instanceof ServerPlayer player)
                ||player.tickCount%40!=0||!live(player)||!hasPending(player))return;
        var held=readReserved(player);
        var expected=state(player).getCompoundOrEmpty(PENDING).copy();
        if(held==null||!com.sss.cryptoeconomy.PortNbt.hasUuid(expected,"Owner")||!player.getUUID().equals(com.sss.cryptoeconomy.PortNbt.uuid(expected,"Owner"))
                ||!expected.contains(DEPOSIT_REMAINS)||expected.contains(HOLD)){
            warn(player,held!=null?held.id():player.getUUID(),"legacy, held or incomplete sale record");
            return;
        }
        // A known wallet-cap wait needs only one read/check per ten seconds, not one per slot or tick.
        if(expected.getBooleanOr(CAP_WAIT, false)&&player.tickCount%200!=0)return;
        if(!sameTerms(player,held)){
            // A successful sale clears Pending in RAM, not by forcing yet another player/host
            // save. A later rejected request can replace its terminal sidecar before autosave.
            // Retire that old marker ONLY with an exact previously committed ID and paid receipt.
            UUID ticket=receipt(player,held);
            if(ShopRecovery.previousCommit(player,ticket)){
                clearRetiredSale(player,held,expected,ticket);
            }else{
                warn(player,held.id(),"sale terms or native marker disagree with recovery record");
            }
            return;
        }
        if(ShopRecovery.finished(player,receipt(player,held))){
            complete(player,held); // only clear leftover, already-committed escrow after restart
            return;
        }
        if(!ShopRecovery.sealed(player,receipt(player,held))){
            warn(player,held.id(),"no matching sealed inventory checkpoint");
            return;
        }
        submitCredit(player,held,expected);
    }

    private static void clearRetiredSale(ServerPlayer player,Reserved held,CompoundTag expected,UUID ticket){
        var server=player.level().getServer();
        if(!claim(server,ticket))return;
        ShopWallet.receiptStatusAsync(server,player.getUUID(),ticket,ShopWallet.ReceiptKind.SALE,held.cents())
                .whenComplete((wallet,error)->server.execute(()->{
                    release(server,ticket);
                    if(!live(player)||!state(player).getCompoundOrEmpty(PENDING).equals(expected))return;
                    if(error!=null||!ShopRecovery.canRetireSale(ShopRecovery.previousCommit(player,ticket),wallet)){
                        warn(player,held.id(),"previous sale not confirmed by exact wallet receipt");
                        return;
                    }
                    // Metadata cleanup only: do not touch the new sidecar, issue a credit, return
                    // items, or send an extra sale notification for an earlier successful sale.
                    clearPending(player);
                    player.containerMenu.broadcastChanges();
                }));
    }


    private static Reserved readReserved(ServerPlayer player){
        CompoundTag pending=state(player).getCompoundOrEmpty(PENDING);
        if(!com.sss.cryptoeconomy.PortNbt.hasUuid(pending,"Id"))return null;
        ItemStack stack=PortItemStacks.load(player.registryAccess(),pending.getCompoundOrEmpty(STACK));
        int count=com.sss.cryptoeconomy.PortNbt.contains(pending,"Count",net.minecraft.nbt.Tag.TAG_INT)?pending.getIntOr("Count", 0):stack.getCount();
        if(count<1||count>MAX_BULK_COUNT)return null;
        stack.setCount(count);
        String digits=pending.getStringOr("Cents", "");
        if(stack.isEmpty()||digits.isEmpty()||digits.length()>32)return null;
        try{
            BigInteger cents=new BigInteger(digits);
            UUID origin=com.sss.cryptoeconomy.PortNbt.hasUuid(pending,"ShopSession")?com.sss.cryptoeconomy.PortNbt.uuid(pending,"ShopSession"):null;
            UUID team=null;
            if(pending.contains("TeamAccount")){
                if(!PortNbt.hasUuid(pending,"TeamAccount"))return null;
                team=PortNbt.uuid(pending,"TeamAccount");
                if(team.version()!=8)return null;
            }
            return cents.signum()>0?new Reserved(com.sss.cryptoeconomy.PortNbt.uuid(pending,"Id"),stack,cents,origin,team):null;
        }catch(NumberFormatException invalid){return null;}
    }

    private static void clearPending(ServerPlayer player){
        CompoundTag data=state(player);
        data.remove(PENDING);
        store(player,data);
    }

    private static CompoundTag state(ServerPlayer player){
        return player.getPersistentData().getCompoundOrEmpty(Player.PERSISTED_NBT_TAG).getCompoundOrEmpty(KEY);
    }

    private static void store(ServerPlayer player,CompoundTag data){
        CompoundTag forge=player.getPersistentData();
        CompoundTag parent=forge.getCompoundOrEmpty(Player.PERSISTED_NBT_TAG);
        if(data.isEmpty())parent.remove(KEY);
        else parent.put(KEY,data);
        forge.put(Player.PERSISTED_NBT_TAG,parent);
    }
}
