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
        if(!com.sss.cryptoeconomy.PortNbt.hasUuid(root,"UUID")||!owner.equals(com.sss.cryptoeconomy.PortNbt.uuid(root,"UUID"))||!com.sss.cryptoeconomy.PortNbt.hasUuid(expected,"Owner")
                ||!owner.equals(com.sss.cryptoeconomy.PortNbt.uuid(expected,"Owner"))||!com.sss.cryptoeconomy.PortNbt.hasUuid(expected,"Id")
                ||!com.sss.cryptoeconomy.PortNbt.contains(expected,"Count",Tag.TAG_INT)||!com.sss.cryptoeconomy.PortNbt.contains(expected,"Stack",Tag.TAG_COMPOUND)
                ||!com.sss.cryptoeconomy.PortNbt.contains(expected,DEPOSIT_REMAINS,Tag.TAG_INT))return false;
        int sold=expected.getIntOr("Count", 0),remainder=expected.getIntOr(DEPOSIT_REMAINS, 0);
        if(sold<1||sold>36*127)return false;
        CompoundTag sample=expected.getCompoundOrEmpty("Stack");
        if(sample.getStringOr("id", "").isBlank()||!com.sss.cryptoeconomy.PortNbt.contains(sample,"count",Tag.TAG_INT)||sample.getIntOr("count", 0)!=1)return false;
        var deposit=root.getCompoundOrEmpty("NeoForgeData").getCompoundOrEmpty("PlayerPersisted").getCompoundOrEmpty(DEPOSIT);
        if(!com.sss.cryptoeconomy.PortNbt.contains(deposit,"Pending",Tag.TAG_COMPOUND)||!deposit.getCompoundOrEmpty("Pending").equals(expected))return false;
        if(remainder>=0){
            if(remainder>127||remainder+sold>127||expected.contains(INVENTORY_COUNTS))return false;
            if(remainder==0)return !deposit.contains("Stack");
            var left=sample.copy();
            left.putInt("count",remainder);
            return left.equals(deposit.get("Stack"));
        }
        if(remainder!=-1||!com.sss.cryptoeconomy.PortNbt.contains(expected,INVENTORY_COUNTS,Tag.TAG_INT_ARRAY))return false;
        int[] counts=com.sss.cryptoeconomy.PortNbt.intArray(expected,INVENTORY_COUNTS);
        if(counts.length!=SLOTS)return false;
        int total=0;
        for(int count:counts){if(count<0||count>127)return false;total+=count;}
        if(total!=sold||!(root.get("Inventory") instanceof ListTag slots)
                ||(!slots.isEmpty()&&!com.sss.cryptoeconomy.PortNbt.listOf(slots,Tag.TAG_COMPOUND)))return false;
        for(Tag entry:slots){
            var row=(CompoundTag)entry;
            if(!com.sss.cryptoeconomy.PortNbt.contains(row,"Slot",Tag.TAG_BYTE))return false;
            int slot=Byte.toUnsignedInt(row.getByteOr("Slot", (byte)0));
            if(slot>=SLOTS||counts[slot]!=0)return false;
        }
        return true;
    }
}
