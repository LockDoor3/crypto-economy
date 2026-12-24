package com.sss.cryptoeconomy;

import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.*;
import java.util.UUID;

/** Strict 1.21.1-compatible typed NBT checks over the 26.x heterogeneous-list API. */
public final class PortNbt {
    private PortNbt() {}
    public static boolean contains(CompoundTag tag,String key,int type) {
        Tag value=tag.get(key);
        return value!=null && (type==99 ? value instanceof NumericTag : value.getId()==type);
    }
    public static boolean listOf(ListTag list,int elementType) {
        for(Tag item:list) if(item.getId()!=elementType) return false;
        return true;
    }
    public static ListTag list(CompoundTag tag,String key,int elementType) {
        ListTag list=tag.getListOrEmpty(key);
        return listOf(list,elementType) ? list : new ListTag();
    }
    public static boolean hasUuid(CompoundTag tag,String key) {
        return tag.getIntArray(key).map(v->v.length==4).orElse(false);
    }
    public static UUID uuid(CompoundTag tag,String key) {
        int[] value=tag.getIntArray(key).filter(v->v.length==4)
                .orElseThrow(()->new IllegalArgumentException("Invalid UUID field: "+key));
        return UUIDUtil.uuidFromIntArray(value);
    }
    public static void putUuid(CompoundTag tag,String key,UUID value) {
        tag.putIntArray(key,UUIDUtil.uuidToIntArray(value));
    }
    public static byte[] byteArray(CompoundTag tag,String key){return tag.getByteArray(key).orElseGet(()->new byte[0]);}
    public static int[] intArray(CompoundTag tag,String key){return tag.getIntArray(key).orElseGet(()->new int[0]);}
    public static long[] longArray(CompoundTag tag,String key){return tag.getLongArray(key).orElseGet(()->new long[0]);}
}
