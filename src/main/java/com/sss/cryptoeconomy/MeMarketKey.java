package com.sss.cryptoeconomy;
import net.minecraft.world.item.ItemStack;
/** Immutable canonical item and data component identity, count is not part of the key. */
record MeMarketKey(ItemStack exemplar) {
    MeMarketKey { exemplar = exemplar.copyWithCount(1); }
    static MeMarketKey of(ItemStack stack) { return new MeMarketKey(stack); }
    ItemStack toStack() {return exemplar.copy();}
    @Override public ItemStack exemplar() {return exemplar.copy();}
    boolean isEmpty(){return exemplar.isEmpty();}
    @Override public boolean equals(Object other) {return this==other || other instanceof MeMarketKey key && ItemStack.isSameItemSameComponents(exemplar,key.exemplar);}
    @Override public int hashCode(){return ItemStack.hashItemAndComponents(exemplar);}
}
