package com.sss.mining;

import net.minecraft.world.inventory.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.items.SlotItemHandler;

final class Panel extends AbstractContainerMenu {
    final Rig rig;
    private final Ports openedPorts;
    final Player user;
    boolean upgrades,queued,canManageSecurity;
    // Client-only while the popup handles pointer input. Draw the underlying inventory normally.
    boolean popupHitTest;
    final net.minecraft.world.SimpleContainer staging;
    int progress;
    int type(ItemStack item){return rig.upgradeType(item);}
    void uninstall(int index,boolean all){
        if(!upgrades||!rig.canChangeUpgrades()||index<UpgradeCard.FIRST||index>=UpgradeCard.END)return;
        ItemStack installed=rig.slot(index),out=staging.getItem(1);
        if(installed.isEmpty()||!out.isEmpty()&&!ItemStack.isSameItemSameComponents(out,installed))return;
        int n=Math.min(all?installed.getCount():1,installed.getMaxStackSize()-out.getCount());
        if(n<=0)return;
        var stack=rig.io.slots.extractItem(index,n,false);
        stack.grow(out.getCount());staging.setItem(1,stack);force=true;
    }
    int online;
    long sent=-100;
    boolean force=true;
    Panel(int id,Inventory inv,Rig rig){
        super(Mining.MENU.get(),id);
        this.rig=rig;openedPorts=rig.io;staging=rig.staging;user=inv.player;
        for(int i=0;i<9;i++){
            boolean mod=i>=6;
            addSlot(new SlotItemHandler(openedPorts.slots,i,30+i%3*18,mod?47:38+i/3*18){
                // Installed upgrade slots are display-only. Never put a 128-count
                // stack on a vanilla container packet; the exact count travels in Wire.sync.
                @Override public ItemStack getItem(){return mod?InstalledSpeedData.base(getSlotIndex(),super.getItem()):super.getItem();}
                public boolean isActive(){return !popupHitTest&&!rig.asic()&&!mod;}
                public boolean mayPlace(ItemStack s){return isActive()&&!upgrades&&!rig.enabled&&super.mayPlace(s);}
                public boolean mayPickup(Player p){return isActive()&&!upgrades&&!rig.enabled&&super.mayPickup(p);}
            });
        }
        for(int i=0;i<2;i++)addSlot(stagingSlot(i,177,i==0?43:98));
        for(int i=0;i<36;i++)addSlot(new Slot(inv,(i+9)%36,39+i%9*18,137+i/9*18+(i>=27?4:0)){
            @Override public boolean isActive(){return !popupHitTest;}
        });
    }
    private Slot stagingSlot(int i,int x,int y){
        return new Slot(staging,i,x,y){
            public boolean isActive(){return upgrades;}
            public boolean mayPickup(Player p){return upgrades&&rig.canChangeUpgrades();}
            public boolean mayPlace(ItemStack s){return upgrades&&rig.canChangeUpgrades()&&i==0&&type(s)>=6&&getMaxStackSize(s)>0;}
            @Override public int getMaxStackSize(ItemStack s){
                if(i==0&&type(s)==7)return Math.max(0,rig.upgradeLimit(7)-rig.slot(7).getCount());
                return super.getMaxStackSize(s);
            }
        };
    }
    void positionUpgradeSlots(int x,int y){
        if(!user.level().isClientSide)return;
        for(int i=0;i<2;i++){
            int index=9+i, sx=x+135, sy=y+19+i*55;
            Slot old=slots.get(index);
            if(old.x==sx&&old.y==sy)continue;
            Slot next=stagingSlot(i,sx,sy);
            next.index=index;
            slots.set(index,next);
        }
    }
    public boolean stillValid(Player p){
        // SlotItemHandlers belong to the port set present when this menu opened.
        return rig.io==openedPorts&&!rig.isRemoved()&&rig.getLevel()==p.level()
                &&(p.level().isClientSide||rig.canAccess(p))&&p.distanceToSqr(rig.getBlockPos().getCenter())<=64;
    }
    public ItemStack quickMoveStack(Player p,int index){
        if(!stillValid(p)||index<0||index>=slots.size()||rig.asic()&&!upgrades)return ItemStack.EMPTY;
        if(upgrades&&!rig.canChangeUpgrades())return ItemStack.EMPTY;
        var slot=slots.get(index);
        if(!slot.mayPickup(p)||!slot.hasItem())return ItemStack.EMPTY;
        var s=slot.getItem();var copy=s.copy();
        if(index<11?!moveItemStackTo(s,11,47,true):upgrades?(type(s)<6||!moveItemStackTo(s,9,10,false)):rig.enabled||!(s.getItem() instanceof Gpu)||!moveItemStackTo(s,0,6,false))return ItemStack.EMPTY;
        if(s.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();
        slot.onTake(p,s);rig.changed();return copy;
    }
    @Override public boolean canTakeItemForPickAll(ItemStack stack,Slot slot){
        return (rig.canChangeUpgrades()||slot.index<UpgradeCard.FIRST||slot.index>=11)
                &&super.canTakeItemForPickAll(stack,slot);
    }
    public void clicked(int id,int key,ClickType type,Player p){
        if(!p.level().isClientSide&&!stillValid(p))return;
        if(id>=0&&id<11&&(!slots.get(id).isActive()||id<6&&(rig.enabled||upgrades)
                ||id>=UpgradeCard.END&&!rig.canChangeUpgrades()))return;
        force=true;
        super.clicked(id,key,type,p);
        rig.changed();
    }
    public void broadcastChanges(){
        boolean changedProgress=upgrades&&progress!=rig.installTicks;
        if(user instanceof ServerPlayer)progress=rig.installTicks;
        if(force||changedProgress||!rig.enabled||user.level().getGameTime()-sent>=5)super.broadcastChanges();
        force=false;
        if(user instanceof ServerPlayer sp&&stillValid(sp)&&(changedProgress||sp.level().getGameTime()-sent>=5)){
            sent=sp.level().getGameTime();
            Wire.sync(this,sp);
        }
    }
}