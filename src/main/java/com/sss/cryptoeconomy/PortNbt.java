package com.sss.cryptoeconomy;
import net.minecraft.nbt.*;
import java.util.UUID;
/** Typed NBT compatibility for Teams persistence on the 1.21.1 API. */
public final class PortNbt {
    private PortNbt(){}
    public static boolean contains(CompoundTag t,String k,int type){return t.contains(k,type);}
    public static ListTag anyList(CompoundTag t,String k){Tag v=t.get(k);return v instanceof ListTag l?l:new ListTag();}
    public static ListTag list(CompoundTag t,String k,int type){return t.getList(k,type);}
    public static boolean hasUuid(CompoundTag t,String k){return t.hasUUID(k);}
    public static UUID uuid(CompoundTag t,String k){if(!t.hasUUID(k))throw new IllegalArgumentException("Invalid UUID field: "+k);return t.getUUID(k);}
    public static void putUuid(CompoundTag t,String k,UUID v){t.putUUID(k,v);}
    public static int getIntOr(CompoundTag t,String k,int d){return t.contains(k,99)?t.getInt(k):d;}
    public static long getLongOr(CompoundTag t,String k,long d){return t.contains(k,99)?t.getLong(k):d;}
    public static byte getByteOr(CompoundTag t,String k,byte d){return t.contains(k,99)?t.getByte(k):d;}
    public static boolean getBooleanOr(CompoundTag t,String k,boolean d){return t.contains(k,99)?t.getBoolean(k):d;}
    public static String getStringOr(CompoundTag t,String k,String d){return t.contains(k,Tag.TAG_STRING)?t.getString(k):d;}
}
