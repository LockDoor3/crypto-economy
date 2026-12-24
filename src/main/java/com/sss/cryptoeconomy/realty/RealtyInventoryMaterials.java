package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.PortNbt;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** An inventory supply is deliberately limited to plain items for the exact target block. */
final class RealtyInventoryMaterials {
    private static final String CHECKPOINT = "CryptoEconomyRealtyInventory";
    private static final String RESERVES = "CryptoEconomyRealtyReserves";
    static final int CAPACITY = 17_280;
    private RealtyInventoryMaterials() {}

    static Item item(BlockState state) {
        var material = RealtyBlockMaterial.of(state);
        if (state.hasBlockEntity() || RealtyContainerRemoval.bed(state) || material == null || material.special()) return null;
        return material.first() instanceof BlockItem item && item.getBlock() == state.getBlock() ? item : null;
    }

    static Map<Block,Item> resolve(Collection<String> ids) {
        var result = new HashMap<Block,Item>();
        for (String id : ids) {
            var key = Identifier.tryParse(id);
            if (key == null) throw new IllegalArgumentException("Invalid realty inventory material id");
            var block = BuiltInRegistries.BLOCK.getOptional(key).orElseThrow();
            var item = item(block.defaultBlockState());
            if (item == null || result.put(block,item) != null)
                throw new IllegalArgumentException("Invalid realty inventory material: " + id);
        }
        return Map.copyOf(result);
    }

    static boolean accepts(Collection<String> ids, Item item) {
        if (!(item instanceof BlockItem blockItem) || ids.isEmpty()) return false;
        Block block = blockItem.getBlock();
        return item(block.defaultBlockState()) == item && ids.size() == 1
                && ids.contains(BuiltInRegistries.BLOCK.getKey(block).toString());
    }

    static boolean matching(ItemStack stack, Item item) {
        // A 1.21 stack carries per-stack data in its component patch. Only an untouched
        // default stack is eligible; a name, enchantment, custom data or changed component is protected.
        try { return !stack.isEmpty() && stack.is(item) && stack.isComponentsPatchEmpty(); }
        catch (RuntimeException invalidComponents) { return false; }
    }

    static int available(Inventory inventory, Item item) {
        int count = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            var stack = inventory.getItem(i);
            if (matching(stack,item)) count += stack.getCount();
        }
        return count;
    }

    static Map<Item,Integer> availableCounts(Inventory inventory) {
        var counts = new HashMap<Item,Integer>();
        for (int i=0;i<inventory.getContainerSize();i++) {
            var stack = inventory.getItem(i);
            if (matching(stack,stack.getItem())) counts.merge(stack.getItem(),stack.getCount(),Math::addExact);
        }
        return counts;
    }

    static int reserved(CompoundTag forge, Item item) {
        return Math.max(0,balance(forge,item));
    }

    static int remainingCapacity(CompoundTag forge, Item item) {
        int count=balance(forge,item);
        return count<0 ? 0 : CAPACITY-count;
    }

    // Invalid serialized balances are locked, never clamped into spendable stock or overwritten by deposits.
    private static int balance(CompoundTag forge, Item item) {
        if(forge.contains(Player.PERSISTED_NBT_TAG) && !PortNbt.contains(forge,Player.PERSISTED_NBT_TAG,Tag.TAG_COMPOUND))return -1;
        var persisted=forge.getCompoundOrEmpty(Player.PERSISTED_NBT_TAG);
        if(persisted.contains(RESERVES) && !PortNbt.contains(persisted,RESERVES,Tag.TAG_COMPOUND))return -1;
        var wallet=persisted.getCompoundOrEmpty(RESERVES);
        String key=itemKey(item);
        if(!wallet.contains(key))return 0;
        if(!PortNbt.contains(wallet,key,Tag.TAG_INT))return -1;
        int count=wallet.getIntOr(key,0);
        return count>=0 && count<=CAPACITY ? count : -1;
    }

    private static String itemKey(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    private static void setReserved(CompoundTag persisted, Item item, int count) {
        var reserves = persisted.getCompoundOrEmpty(RESERVES);
        if (count > 0) reserves.putInt(itemKey(item), count);
        else reserves.remove(itemKey(item));
        if (reserves.isEmpty()) persisted.remove(RESERVES);
        else persisted.put(RESERVES, reserves);
    }

    /** The inventory debit and wallet credit belong to the same player record. */
    static int deposit(Inventory inventory, Item item, CompoundTag forge, int needed) {
        if (needed <= 0) return 0;
        int previous = balance(forge, item);
        if(previous<0)return 0;
        int bound = Math.min(needed,CAPACITY-previous);
        if (bound <= 0) return 0;
        int left = bound;
        var debits = new java.util.IdentityHashMap<ItemStack,Integer>();
        for (int i=0;i<inventory.getContainerSize() && left>0;i++) {
            var stack = inventory.getItem(i);
            if (!matching(stack,item) || debits.containsKey(stack)) continue;
            int taken = Math.min(left,stack.getCount());
            debits.put(stack,taken);
            left -= taken;
        }
        int amount=bound-left;
        if(amount<=0)return 0;
        var persisted = forge.getCompoundOrEmpty(Player.PERSISTED_NBT_TAG);
        setReserved(persisted,item,previous+amount);
        forge.put(Player.PERSISTED_NBT_TAG,persisted);
        debits.forEach(ItemStack::shrink);
        inventory.setChanged();
        return amount;
    }

    /**
     * A plain stock step can use the exact missing units from the player's actual inventory.
     * This is a read-only check, never a deposit at catalogue/quote/preview time.
     */
    static boolean canSupply(Inventory inventory,Item item,CompoundTag data,int units){
        int previous=balance(data,item);
        return units>0&&units<=CAPACITY&&previous>=0
                &&(previous>=units||planExact(inventory,item,units-previous)!=null);
    }

    private record Debit(int slot,ItemStack stack,int before,int amount){}
    private static java.util.List<Debit> planExact(Inventory inventory,Item item,int units){
        var aliases=new java.util.IdentityHashMap<ItemStack,Integer>();
        for(int i=0;i<inventory.getContainerSize();i++){
            var stack=inventory.getItem(i);
            if(!stack.isEmpty())aliases.merge(stack,1,Integer::sum);
        }
        var debits=new java.util.ArrayList<Debit>();
        for(int i=0;i<inventory.getContainerSize()&&units>0;i++){
            var stack=inventory.getItem(i);
            // Aliased stacks are not valid ordinary inventory data. Do not spend or restore them.
            if(aliases.getOrDefault(stack,0)!=1||!matching(stack,item))continue;
            int amount=Math.min(units,stack.getCount());
            debits.add(new Debit(i,stack,stack.getCount(),amount));units-=amount;
        }
        return units==0?debits:null;
    }

    /** The temporary transfer uses the existing player-data reserve and never grants placement itself. */
    static final class PlacementReservation {
        private final Item item;
        private final int previous,added;
        private final java.util.List<Debit> debits;
        private PlacementReservation(Item item,int previous,int added,java.util.List<Debit> debits){
            this.item=item;this.previous=previous;this.added=added;this.debits=debits;
        }
        boolean changed(){return added>0;}

        /**
         * A definitively failed, unpaid placement can return its automatic transfer to the exact
         * source slots. If a third-party callback changed those slots or the reserve, retain the
         * existing persisted stock instead; never overwrite another item's state or mint a refund.
         */
        boolean rollback(Inventory inventory,CompoundTag data){
            if(!changed())return true;
            if(balance(data,item)!=previous+added)return false;
            for(var debit:debits){
                var stack=inventory.getItem(debit.slot());
                if(stack!=debit.stack()||stack.getCount()!=debit.before()-debit.amount()
                        ||(!stack.isEmpty()&&!matching(stack,item)))return false;
                for(int i=0;i<inventory.getContainerSize();i++)
                    if(i!=debit.slot()&&inventory.getItem(i)==stack)return false;
            }
            var persisted=data.getCompoundOrEmpty(Player.PERSISTED_NBT_TAG);
            setReserved(persisted,item,previous);data.put(Player.PERSISTED_NBT_TAG,persisted);
            for(var debit:debits)inventory.setItem(debit.slot(),new ItemStack(item,debit.before()));
            inventory.setChanged();
            return true;
        }
    }

    /** Call just before a funded, revalidated mutation; the all-or-nothing debit is exact per cell. */
    static PlacementReservation reserveForPlacement(Inventory inventory,Item item,CompoundTag data,int units){
        int previous=balance(data,item);
        if(units<=0||units>CAPACITY||previous<0)return null;
        int needed=Math.max(0,units-previous);
        if(needed==0)return new PlacementReservation(item,previous,0,java.util.List.of());
        var debits=planExact(inventory,item,needed);
        if(debits==null)return null;
        var persisted=data.getCompoundOrEmpty(Player.PERSISTED_NBT_TAG);
        setReserved(persisted,item,previous+needed);data.put(Player.PERSISTED_NBT_TAG,persisted);
        for(var debit:debits)debit.stack().shrink(debit.amount());
        inventory.setChanged();
        return new PlacementReservation(item,previous,needed,debits);
    }

    enum PlacementReceipt { NONE, EXACT, AMBIGUOUS }

    static PlacementReceipt receiptState(CompoundTag forge, UUID order, int step, Item expectedItem, int expectedUnits) {
        if (forge.contains(Player.PERSISTED_NBT_TAG) && !PortNbt.contains(forge,Player.PERSISTED_NBT_TAG,Tag.TAG_COMPOUND))
            return PlacementReceipt.AMBIGUOUS;
        var persisted=forge.getCompoundOrEmpty(Player.PERSISTED_NBT_TAG);
        if (!persisted.contains(CHECKPOINT)) return PlacementReceipt.NONE;
        if (!PortNbt.contains(persisted,CHECKPOINT,Tag.TAG_COMPOUND)) return PlacementReceipt.AMBIGUOUS;
        var tag=persisted.getCompoundOrEmpty(CHECKPOINT);
        if (!PortNbt.hasUuid(tag,"order")) return PlacementReceipt.AMBIGUOUS;
        if (!order.equals(PortNbt.uuid(tag,"order"))) return PlacementReceipt.NONE;
        if (!PortNbt.contains(tag,"step",Tag.TAG_INT) || tag.getIntOr("step",0)<0) return PlacementReceipt.AMBIGUOUS;
        int position=tag.getIntOr("step",0);
        if (position<step) return PlacementReceipt.NONE;
        // Old two-field markers are harmless behind the cursor, but cannot prove a pending debit's contents.
        if (position!=step || expectedItem==null || expectedUnits<=0
                || !PortNbt.contains(tag,"item",Tag.TAG_STRING) || !PortNbt.contains(tag,"units",Tag.TAG_INT)
                || !itemKey(expectedItem).equals(tag.getStringOr("item","")) || expectedUnits!=tag.getIntOr("units",0))
            return PlacementReceipt.AMBIGUOUS;
        return PlacementReceipt.EXACT;
    }

    /** Called only after Minecraft confirms the exact new block, on the same server thread. */
    static void consumeReserved(Item item, CompoundTag forge, UUID order, int step, int units) {
        var receipt=receiptState(forge,order,step,item,units);
        if (receipt==PlacementReceipt.EXACT) return;
        if (receipt==PlacementReceipt.AMBIGUOUS) throw new IllegalStateException("Ambiguous realty placement receipt");
        int amount = reserved(forge, item);
        if (units <= 0 || amount < units) throw new IllegalStateException("Realty reserve changed during placement");
        var persisted = forge.getCompoundOrEmpty(Player.PERSISTED_NBT_TAG);
        setReserved(persisted,item,amount-units);
        var tag = new CompoundTag();
        PortNbt.putUuid(tag,"order",order);
        tag.putInt("step",step);
        tag.putString("item",itemKey(item));
        tag.putInt("units",units);
        persisted.put(CHECKPOINT,tag);
        forge.put(Player.PERSISTED_NBT_TAG,persisted);
    }
}
