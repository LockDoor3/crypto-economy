package com.sss.mining;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

final class Ports implements ComputeItemPort.Endpoint {
    final Rig rig;
    int energy;
    final RigSlots slots;
    Ports(Rig rig){this.rig=rig;slots=new RigSlots(rig);}
    // Explicit player shortcut only. GUI/capability insertion and removal keep their existing locks.
    int installFromHand(ItemStack held){
        if(!live())return 0;
        int slot=UpgradeCard.slotOf(held);
        if(slot<UpgradeCard.FIRST||slot>=UpgradeCard.END)return 0;
        ItemStack existing=slots.getStackInSlot(slot);
        if(!existing.isEmpty()&&!ItemStack.isSameItemSameComponents(existing,held))return 0;
        int limit=rig.upgradeLimit(slot);
        if(!(slot==UpgradeCard.FIRST&&rig.serverRack()))limit=Math.min(limit,held.getMaxStackSize());
        int count=UpgradeInventory.handInstallCount(held.getCount(),existing.getCount(),limit);
        if(count>0)slots.setStackInSlot(slot,held.copyWithCount(existing.getCount()+count));
        return count;
    }
    public ResourceHandler<ItemResource> storage(){return slots;}
    public boolean accepts(ItemStack stack){return rig.accepts(stack);}
    public boolean switchedOn(){return rig.enabled;}
    private boolean valid=true;
    boolean live(){return valid&&!rig.isRemoved()&&rig.getLevel()!=null&&!rig.getLevel().isClientSide()
            &&rig.getLevel().getServer()!=null&&rig.getLevel().getServer().isSameThread();}
    final ResourceHandler<ItemResource> compute=new ComputeItemPort(()->live()?this:null);
    private final SnapshotJournal<Integer> energyJournal=new SnapshotJournal<>(){
        @Override protected Integer createSnapshot(){return energy;}
        @Override protected void revertToSnapshot(Integer old){energy=old;}
        @Override protected void onRootCommit(Integer old){if(energy!=old)rig.markProgressDirty();}
    };
    final EnergyHandler power=new EnergyHandler(){
        public int insert(int n,TransactionContext tx){
            if(n<0)throw new IllegalArgumentException("Negative energy insertion");
            if(!live()||n==0)return 0;
            int accept=Math.max(0,Math.min(n,rig.capacity()-energy));
            if(accept>0){energyJournal.updateSnapshots(tx);energy+=accept;}
            return accept;
        }
        public int extract(int n,TransactionContext tx){if(n<0)throw new IllegalArgumentException("Negative energy extraction");return 0;}
        public long getAmountAsLong(){return Math.max(0,energy);}
        public long getCapacityAsLong(){return rig.capacity();}
    };
    void invalidate(){valid=false;}
}
