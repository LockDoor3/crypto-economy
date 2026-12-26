package com.sss.mining;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/** Native stacks have a narrower persisted/wire count than the 128-card rack.
 * Only the machine-owned speed slot can store bounded extra cards. No item or inventory stack is modified. */
final class InstalledSpeedData {
    private InstalledSpeedData(){}
    static ItemStack base(int slot,ItemStack stack){
        return slot==UpgradeCard.FIRST && stack.getCount()>96 && UpgradeCard.slotOf(stack)==slot
            ?stack.copyWithCount(96):stack;
    }
    static CompoundTag row(int slot,ItemStack stack){
        ItemStack stored=base(slot,stack);
        CompoundTag row=stored.save(new CompoundTag());
        row.putInt("Slot",slot);
        if(stored!=stack)row.putInt("SpeedOverflow",Math.min(32,stack.getCount()-96));
        return row;
    }
    static ItemStack read(CompoundTag row){
        var stack=ItemStack.of(row);int extra=row.getInt("SpeedOverflow");
        return row.contains("Slot",Tag.TAG_ANY_NUMERIC)&&row.getInt("Slot")==UpgradeCard.FIRST&&stack.getCount()==96
            && UpgradeCard.slotOf(stack)==UpgradeCard.FIRST && extra>=1&&extra<=32?stack.copyWithCount(96+extra):stack;
    }
}
