package com.sss.cryptoeconomy;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** Local market custody storage. Saved slot indices and fixed bounds match the original handler.
 * External transfers are independently journaled by MarketInterfaceEntity.Port. */
class MarketInventory extends SimpleContainer {
    private final net.neoforged.neoforge.transfer.transaction.SnapshotJournal<java.util.List<ItemStack>> stockJournal=new net.neoforged.neoforge.transfer.transaction.SnapshotJournal<>(){
        @Override protected java.util.List<ItemStack> createSnapshot(){return getItems().stream().map(ItemStack::copy).toList();}
        @Override protected void revertToSnapshot(java.util.List<ItemStack> before){
            for(int i=0;i<before.size();i++)setItem(i,before.get(i),true);
        }
        @Override protected void onRootCommit(java.util.List<ItemStack> before){setChanged();}
    };
    /** Native transport transactions mutate tentative custody only. Root commit marks the block dirty;
     * abort restores stock exactly, including nested transactions. No wallet callbacks here. */
    void replaceInTransaction(int slot,ItemStack stack,net.neoforged.neoforge.transfer.transaction.TransactionContext transaction){
        if(slot<0||slot>=getSlots())throw new IndexOutOfBoundsException(slot);
        stockJournal.updateSnapshots(transaction);
        setItem(slot,stack,true);
    }
    MarketInventory(int size){super(size);}
    @Override public int getMaxStackSize(){return 64;}
    int getSlots(){return getContainerSize();}
    int getSlotLimit(int slot){return getMaxStackSize();}
    ItemStack getStackInSlot(int slot){return getItem(slot);}
    void setStackInSlot(int slot,ItemStack stack){setItem(slot,stack);}
    boolean isItemValid(int slot,ItemStack stack){return true;}
    boolean mayExtract(int slot){return true;}
    @Override public boolean canPlaceItem(int slot,ItemStack stack){return isItemValid(slot,stack);}
    @Override public ItemStack removeItem(int slot,int amount){return mayExtract(slot)?super.removeItem(slot,amount):ItemStack.EMPTY;}
    @Override public ItemStack removeItemNoUpdate(int slot){return mayExtract(slot)?super.removeItemNoUpdate(slot):ItemStack.EMPTY;}
    ItemStack insertItem(int slot,ItemStack stack,boolean simulate){
        if(stack.isEmpty()||!isItemValid(slot,stack))return stack;
        ItemStack old=getItem(slot);
        if(!old.isEmpty()&&!ItemStack.isSameItemSameComponents(old,stack))return stack;
        int accepted=Math.max(0,Math.min(stack.getCount(),getMaxStackSize(stack)-old.getCount()));
        if(accepted>0&&!simulate)setItem(slot,stack.copyWithCount(old.getCount()+accepted));
        return stack.copyWithCount(stack.getCount()-accepted);
    }
    ItemStack extractItem(int slot,int amount,boolean simulate){
        ItemStack old=getItem(slot);
        if(old.isEmpty()||!mayExtract(slot)||amount<=0)return ItemStack.EMPTY;
        int count=Math.min(amount,old.getCount());
        if(!simulate)setItem(slot,old.copyWithCount(old.getCount()-count));
        return old.copyWithCount(count);
    }
    CompoundTag serializeNBT(HolderLookup.Provider lookup){
        CompoundTag tag=new CompoundTag();ListTag rows=new ListTag();
        for(int i=0;i<getSlots();i++)if(!getItem(i).isEmpty()){
            CompoundTag row=PortItemStacks.save(lookup,getItem(i));row.putInt("Slot",i);rows.add(row);
        }
        tag.putInt("Size",getSlots());tag.put("Items",rows);return tag;
    }
    void deserializeNBT(HolderLookup.Provider lookup,CompoundTag tag){
        for(int i=0;i<getSlots();i++)setItem(i,ItemStack.EMPTY,true);
        for(Tag row:PortNbt.list(tag,"Items",Tag.TAG_COMPOUND)){
            CompoundTag c=(CompoundTag)row;int slot=c.getIntOr("Slot",-1);
            if(slot<0||slot>=getSlots())continue;
            setItem(slot,PortItemStacks.load(lookup,c),true);
        }
    }
}
