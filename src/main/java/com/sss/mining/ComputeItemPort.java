package com.sss.mining;

import java.util.function.Supplier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/** All faces expose the same six compute bays, never the upgrade or staging inventory. */
final class ComputeItemPort implements IItemHandler {
    interface Endpoint {
        IItemHandler storage();
        boolean accepts(ItemStack stack);
        boolean switchedOn();
    }
    private static final int BAYS=6;
    private final Supplier<Endpoint> target;
    ComputeItemPort(Supplier<Endpoint> target){this.target=target;}

    private boolean bay(int i){return i>=0&&i<BAYS;}
    @Override public int getSlots(){return BAYS;}
    @Override public int getSlotLimit(int i){return bay(i)?1:0;}
    @Override public ItemStack getStackInSlot(int i){
        var e=bay(i)?target.get():null;
        return e==null?ItemStack.EMPTY:e.storage().getStackInSlot(i).copy();
    }
    private boolean installable(Endpoint e,ItemStack s){
        return e!=null&&!s.isEmpty()&&e.accepts(s)&&s.getItem() instanceof Gpu g&&g.good(s);
    }
    @Override public boolean isItemValid(int i,ItemStack s){
        return bay(i)&&installable(target.get(),s);
    }
    @Override public ItemStack insertItem(int i,ItemStack stack,boolean simulate){
        var e=bay(i)?target.get():null;
        if(!installable(e,stack))return stack;
        // The installed slot limit is one. Preserve the caller's stack and the exact per-item NBT.
        return e.storage().insertItem(i,stack.copy(),simulate);
    }
    @Override public ItemStack extractItem(int i,int amount,boolean simulate){
        var e=bay(i)&&amount>0?target.get():null;
        if(e==null||e.switchedOn())return ItemStack.EMPTY;
        var storage=e.storage();
        // Both worn and fresh components may be removed, but only after explicit shutdown.
        return e.accepts(storage.getStackInSlot(i))?storage.extractItem(i,1,simulate):ItemStack.EMPTY;
    }
}
