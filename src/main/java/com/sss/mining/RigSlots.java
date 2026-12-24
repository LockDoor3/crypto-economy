package com.sss.mining;

import com.sss.cryptoeconomy.PortNbt;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/** Native transactional slots; installed stacks retain the legacy flat Items/Size/Slot encoding. */
final class RigSlots extends ItemStacksResourceHandler {
    private final Rig rig;
    private record Row(int slot,ItemStack stack){}
    private static final Codec<Row> ROW=RecordCodecBuilder.create(i->i.group(
            Codec.INT.fieldOf("Slot").forGetter(Row::slot),ItemStack.MAP_CODEC.forGetter(Row::stack)
        ).apply(i,Row::new));
    RigSlots(Rig rig){super(9);this.rig=rig;}
    int getSlots(){return size();}
    // Internal only: GPU wear mutates the owned stack, never a capability consumer's copy.
    ItemStack getStackInSlot(int i){return stacks.get(i);}
    void setStackInSlot(int i,ItemStack stack){set(i,ItemResource.of(stack),stack.getCount());}
    int getSlotLimit(int i){return rig.upgradeLimit(i);}
    @Override protected int getCapacity(int slot,ItemResource resource){
        if(resource.isEmpty())return getSlotLimit(slot);
        return slot==UpgradeCard.FIRST&&rig.serverRack()&&UpgradeCard.slotOf(resource.toStack())==slot
                ?getSlotLimit(slot):Math.min(getSlotLimit(slot),super.getCapacity(slot,resource));
    }
    @Override public boolean isValid(int i,ItemResource resource){
        ItemStack s=resource.toStack();
        if(i<6)return !rig.asic()&&rig.accepts(s);
        return rig.canChangeUpgrades()&&UpgradeCard.slotOf(s)==i;
    }
    @Override public int extract(int slot,ItemResource resource,int amount,TransactionContext tx){
        if(slot>=UpgradeCard.FIRST&&!rig.canChangeUpgrades())return 0;
        return super.extract(slot,resource,amount,tx);
    }
    @Override protected void onContentsChanged(int i,ItemStack previous){rig.changed();}
    ItemStack insertItem(int i,ItemStack s,boolean simulate){
        if(s.isEmpty())return ItemStack.EMPTY;
        try(var tx=Transaction.openRoot()){
            int moved=insert(i,ItemResource.of(s),s.getCount(),tx);
            if(!simulate)tx.commit();
            return s.copyWithCount(s.getCount()-moved);
        }
    }
    ItemStack extractItem(int i,int amount,boolean simulate){
        ItemResource resource=getResource(i);
        if(resource.isEmpty()||amount<=0)return ItemStack.EMPTY;
        try(var tx=Transaction.openRoot()){
            int moved=extract(i,resource,amount,tx);
            if(!simulate)tx.commit();
            return resource.toStack(moved);
        }
    }
    void writeLegacy(ValueOutput out,ListTag dormant){
        out.putInt("Size",size());
        var entries=out.list("Items",ROW);
        for(int i=0;i<size();i++)if(!stacks.get(i).isEmpty())entries.add(new Row(i,stacks.get(i)));
        if(!dormant.isEmpty())out.store(UpgradeInventory.DORMANT,CompoundTag.CODEC.listOf(),dormant.compoundStream().toList());
    }
    void readLegacy(HolderLookup.Provider lookup,CompoundTag inventory){
        var items=PortNbt.list(inventory,"Items",Tag.TAG_COMPOUND);
        for(int i=0;i<size();i++)stacks.set(i,ItemStack.EMPTY);
        for(Tag raw:items){
            CompoundTag row=(CompoundTag)raw;
            int slot=row.getIntOr("Slot",-1);
            if(slot>=0&&slot<size())stacks.set(slot,MiningStackData.parse(lookup,row));
        }
    }
}
