package com.sss.cryptoeconomy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;
import java.util.UUID;
import net.minecraft.nbt.*;

/** Runs on the native 26.3 NBT implementation, not a mock. */
public final class PortNbtCompatibilityTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        var parent=new CompoundTag();
        parent.putInt("number",7);parent.putString("wrong","7");
        check(PortNbt.contains(parent,"number",Tag.TAG_INT)&&PortNbt.contains(parent,"number",99),"typed numeric");
        check(!PortNbt.contains(parent,"wrong",99)&&!PortNbt.contains(parent,"missing",Tag.TAG_INT),"reject malformed/missing types");
        UUID uuid=UUID.randomUUID();PortNbt.putUuid(parent,"uuid",uuid);
        check(PortNbt.hasUuid(parent,"uuid")&&PortNbt.uuid(parent,"uuid").equals(uuid),"UUID old four-int representation");
        parent.putIntArray("broken",new int[]{1,2,3});check(!PortNbt.hasUuid(parent,"broken"),"reject malformed UUID");
        try{PortNbt.uuid(parent,"broken");throw new AssertionError("accepted malformed UUID");}catch(IllegalArgumentException accepted){}
        var child=new CompoundTag();child.putInt("x",3);
        var list=new ListTag();list.add(child);parent.put("rows",list);
        check(PortNbt.list(parent,"rows",Tag.TAG_COMPOUND)==list,"valid native list reused, not copied");
        list.add(StringTag.valueOf("wrong"));check(PortNbt.list(parent,"rows",Tag.TAG_COMPOUND).isEmpty(),"reject heterogeneous records");
        check(list.size()==2,"validation must not alter stored data");
        check(PortNbt.intArray(parent,"missing").length==0&&PortNbt.byteArray(parent,"wrong").length==0,"missing arrays keep old empty default");
        Path root=Files.createTempDirectory("ce-263-saved-data-test-");
        Path data=Files.createDirectory(root.resolve("data"));
        Files.writeString(data.resolve("crypto_economy_mining_claims.dat"),"mining receipt bytes");
        Files.writeString(data.resolve("crypto_economy_market_unlocks.dat"),"unlock bytes");
        Files.writeString(data.resolve("crypto_economy_shop_receipt_items.dat"),"sale bytes");
        Files.writeString(data.resolve("unrelated.dat"),"unrelated");
        WorldDataPaths.prepare(root);WorldDataPaths.prepare(root);
        check(Files.readString(data.resolve("crypto_economy/mining_claims.dat")).equals("mining receipt bytes"),"mining persisted bytes");
        check(Files.readString(data.resolve("crypto_economy/market_unlocks.dat")).equals("unlock bytes"),"research persisted bytes");
        check(Files.readString(data.resolve("crypto_economy/shop_receipt_items.dat")).equals("sale bytes"),"sale persisted bytes");
        check(Files.readString(data.resolve("unrelated.dat")).equals("unrelated"),"unrelated data unaffected");
        Files.writeString(data.resolve("crypto_economy_mining_claims.dat"),"conflict");
        try{WorldDataPaths.prepare(root);throw new AssertionError("conflicting copies accepted");}catch(IOException accepted){}
        check(Files.readString(data.resolve("crypto_economy_mining_claims.dat")).equals("conflict"),"no overwrite on conflict");
        System.out.println("26.3 native typed NBT + namespaced saved-data migration PASS (malformed records/collision protected)");
    }
}
