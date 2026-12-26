package com.sss.mining;

import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.items.*;

final class Ports implements ComputeItemPort.Endpoint {
    final Rig rig;
    int energy;
    final ItemStackHandler slots=new ItemStackHandler(9){
        @Override public net.minecraft.nbt.CompoundTag serializeNBT(){
            var data=new net.minecraft.nbt.CompoundTag();var rows=new net.minecraft.nbt.ListTag();
            for(int i=0;i<getSlots();i++){var stack=getStackInSlot(i);if(!stack.isEmpty())rows.add(InstalledSpeedData.row(i,stack));}
            data.putInt("Size",getSlots());data.put("Items",rows);return data;
        }
        @Override public void deserializeNBT(net.minecraft.nbt.CompoundTag data){
            // Preserve a fixed nine-slot machine; rows from an invalid index cannot become inventory.
            setSize(9);var rows=data.getList("Items",net.minecraft.nbt.Tag.TAG_COMPOUND);
            for(int n=0;n<rows.size();n++){var row=rows.getCompound(n);int index=row.getInt("Slot");
                if(index>=0&&index<9)stacks.set(index,InstalledSpeedData.read(row));}
            onLoad();
        }
        public int getSlotLimit(int i){return rig.upgradeLimit(i);}
        @Override protected int getStackLimit(int slot,ItemStack stack){
            // Installed speed cards are machine state, not a player-inventory stack.
            return slot==UpgradeCard.FIRST&&UpgradeCard.slotOf(stack)==slot
                    ?getSlotLimit(slot):super.getStackLimit(slot,stack);
        }
        public boolean isItemValid(int i,ItemStack s){
            if(i<6)return !rig.asic()&&rig.accepts(s);
            return rig.canChangeUpgrades()&&UpgradeCard.slotOf(s)==i;
        }
        @Override public ItemStack extractItem(int slot,int amount,boolean simulate){
            if(slot>=UpgradeCard.FIRST&&!rig.canChangeUpgrades())return ItemStack.EMPTY;
            return super.extractItem(slot,amount,simulate);
        }
        protected void onContentsChanged(int i){rig.changed();}
    };
    Ports(Rig rig){this.rig=rig;}
    // Explicit player shortcut only. GUI/capability insertion and removal keep their existing locks.
    int installFromHand(ItemStack held){
        if(!live())return 0;
        int slot=UpgradeCard.slotOf(held);
        if(slot<UpgradeCard.FIRST||slot>=UpgradeCard.END)return 0;
        ItemStack existing=slots.getStackInSlot(slot);
        if(!existing.isEmpty()&&!ItemStack.isSameItemSameTags(existing,held))return 0;
        int limit=rig.upgradeLimit(slot);
        if(slot!=UpgradeCard.FIRST)limit=Math.min(limit,held.getMaxStackSize());
        int count=UpgradeInventory.handInstallCount(held.getCount(),existing.getCount(),limit);
        if(count>0)slots.setStackInSlot(slot,held.copyWithCount(existing.getCount()+count));
        return count;
    }
    public IItemHandler storage(){return slots;}
    public boolean accepts(ItemStack stack){return rig.accepts(stack);}
    public boolean switchedOn(){return rig.enabled;}
    private boolean valid=true;
    boolean live(){return valid&&!rig.isRemoved()&&rig.getLevel()!=null&&!rig.getLevel().isClientSide
            &&rig.getLevel().getServer()!=null&&rig.getLevel().getServer().isSameThread();}
    final LazyOptional<IItemHandler> compute=LazyOptional.of(()->new ComputeItemPort(()->live()?this:null));
    final LazyOptional<IEnergyStorage> power=LazyOptional.of(()->new IEnergyStorage(){
        public int receiveEnergy(int n,boolean simulate){
            if(!live()||n<=0)return 0;
            int accept=Math.max(0,Math.min(n,getMaxEnergyStored()-energy));
            if(!simulate&&accept>0){energy+=accept;rig.markProgressDirty();}
            return accept;
        }
        public int extractEnergy(int n,boolean simulate){return 0;}
        public int getEnergyStored(){return rig.visibleStoredEnergy();}
        public int getMaxEnergyStored(){return rig.capacity();}
        public boolean canExtract(){return false;}
        public boolean canReceive(){return true;}
    });
    void invalidate(){valid=false;power.invalidate();compute.invalidate();}
}