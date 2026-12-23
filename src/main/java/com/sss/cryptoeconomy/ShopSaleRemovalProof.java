package com.sss.cryptoeconomy;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** Verifies the seller's actual native save; neither a live menu nor an escrow flag alone proves removal. */
final class ShopSaleRemovalProof {
    static final String DEPOSIT="crypto_economy_shop_deposit";
    static final String INVENTORY_COUNTS="SourceInventoryCounts", DEPOSIT_REMAINS="SourceDepositRemainder";
    static final int SLOTS=36;
    private ShopSaleRemovalProof(){}

    static boolean matches(CompoundTag root,UUID owner,CompoundTag expected){
        if(!root.hasUUID("UUID")||!owner.equals(root.getUUID("UUID"))||!expected.hasUUID("Owner")
                ||!owner.equals(expected.getUUID("Owner"))||!expected.hasUUID("Id")
                ||!expected.contains("Count",Tag.TAG_INT)||!expected.contains("Stack",Tag.TAG_COMPOUND)
                ||!expected.contains(DEPOSIT_REMAINS,Tag.TAG_INT))return false;
        int sold=expected.getInt("Count"),remainder=expected.getInt(DEPOSIT_REMAINS);
        if(sold<1||sold>36*127)return false;
        CompoundTag sample=expected.getCompound("Stack");
        if(sample.getString("id").isBlank()||!sample.contains("Count",Tag.TAG_BYTE)||sample.getByte("Count")!=1)return false;
        var deposit=root.getCompound("ForgeData").getCompound("PlayerPersisted").getCompound(DEPOSIT);
        if(!deposit.contains("Pending",Tag.TAG_COMPOUND)||!deposit.getCompound("Pending").equals(expected))return false;
        if(remainder>=0){
            if(remainder>127||remainder+sold>127||expected.contains(INVENTORY_COUNTS))return false;
            if(remainder==0)return !deposit.contains("Stack");
            var left=sample.copy();
            left.putByte("Count",(byte)remainder);
            return left.equals(deposit.get("Stack"));
        }
        if(remainder!=-1||!expected.contains(INVENTORY_COUNTS,Tag.TAG_INT_ARRAY))return false;
        int[] counts=expected.getIntArray(INVENTORY_COUNTS);
        if(counts.length!=SLOTS)return false;
        int total=0;
        for(int count:counts){if(count<0||count>127)return false;total+=count;}
        if(total!=sold||!(root.get("Inventory") instanceof ListTag slots)
                ||(!slots.isEmpty()&&slots.getElementType()!=Tag.TAG_COMPOUND))return false;
        for(Tag entry:slots){
            var row=(CompoundTag)entry;
            if(!row.contains("Slot",Tag.TAG_BYTE))return false;
            int slot=Byte.toUnsignedInt(row.getByte("Slot"));
            if(slot<SLOTS&&counts[slot]!=0)return false;
        }
        return true;
    }
}
