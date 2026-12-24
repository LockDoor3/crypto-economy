package com.sss.mining;

import java.util.function.Supplier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/** All faces expose the same six compute bays, never the upgrade or staging inventory. */
final class ComputeItemPort implements ResourceHandler<ItemResource> {
    interface Endpoint {
        ResourceHandler<ItemResource> storage();
        boolean accepts(ItemStack stack);
        boolean switchedOn();
    }
    private static final int BAYS=6;
    private final Supplier<Endpoint> target;
    ComputeItemPort(Supplier<Endpoint> target){this.target=target;}

    private boolean bay(int i){return i>=0&&i<BAYS;}
    @Override public int size(){return BAYS;}
    @Override public ItemResource getResource(int i){
        var e=bay(i)?target.get():null;
        return e==null?ItemResource.EMPTY:e.storage().getResource(i);
    }
    @Override public long getAmountAsLong(int i){
        var e=bay(i)?target.get():null;
        return e==null?0:e.storage().getAmountAsLong(i);
    }
    @Override public long getCapacityAsLong(int i,ItemResource resource){
        return bay(i)&&(resource.isEmpty()||isValid(i,resource))?1:0;
    }
    private boolean installable(Endpoint e,ItemStack s){
        return e!=null&&!s.isEmpty()&&e.accepts(s)&&s.getItem() instanceof Gpu g&&g.good(s);
    }
    @Override public boolean isValid(int i,ItemResource resource){
        return bay(i)&&installable(target.get(),resource.toStack());
    }
    @Override public int insert(int i,ItemResource resource,int amount,TransactionContext tx){
        TransferPreconditions.checkNonEmptyNonNegative(resource,amount);
        var e=bay(i)?target.get():null;
        if(!installable(e,resource.toStack()))return 0;
        // Native transaction journal belongs to the underlying shared rig slots. Rollback restores exact data.
        return e.storage().insert(i,resource,Math.min(1,amount),tx);
    }
    @Override public int extract(int i,ItemResource resource,int amount,TransactionContext tx){
        TransferPreconditions.checkNonEmptyNonNegative(resource,amount);
        var e=bay(i)&&amount>0?target.get():null;
        if(e==null||e.switchedOn())return 0;
        var storage=e.storage();
        // Both worn and fresh components may be removed, but only after explicit shutdown.
        return e.accepts(storage.getResource(i).toStack())?storage.extract(i,resource,1,tx):0;
    }
}
