package com.sss.cryptoeconomy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import static com.sss.cryptoeconomy.ShopSaleRemovalProof.*;

/** Uses the production verifier on real compressed native-player NBT fixtures; no game world needed. */
public final class ShopSaleRemovalProofTest {
    private static final UUID OWNER=new UUID(21,8), OP=new UUID(31,9);
    private static CompoundTag item(int count){
        var t=new CompoundTag();t.putString("id","minecraft:granite");t.putInt("count",count);
        var tag=new CompoundTag();tag.putString("variant","fixture");var components=new CompoundTag();components.put("minecraft:custom_data",tag);t.put("components",components);return t;
    }
    private static CompoundTag sale(int count,int remainder){
        var s=new CompoundTag();
        PortNbt.putUuid(s,"Owner",OWNER);PortNbt.putUuid(s,"Id",OP);PortNbt.putUuid(s,"ShopSession",new UUID(2,7));
        s.put("Stack",item(1));s.putString("Cents","123");s.putInt("Count",count);s.putInt(DEPOSIT_REMAINS,remainder);
        return s;
    }
    private static CompoundTag save(CompoundTag pending,CompoundTag left){
        var root=new CompoundTag();PortNbt.putUuid(root,"UUID",OWNER);root.put("Inventory",new ListTag());
        var forge=new CompoundTag();var persistent=new CompoundTag();var deposit=new CompoundTag();
        deposit.put("Pending",pending.copy());if(left!=null)deposit.put("Stack",left);
        persistent.put(DEPOSIT,deposit);forge.put("PlayerPersisted",persistent);root.put("NeoForgeData",forge);return root;
    }
    private static void addSlot(CompoundTag root,int index){
        var s=item(7);s.putByte("Slot",(byte)index);((ListTag)root.get("Inventory")).add(s);
    }
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        Path file=Files.createTempFile("eco-sale-proof-", ".dat");
        try{
            var dep=sale(5,2);
            var nativeSave=save(dep,item(2));
            NbtIo.writeCompressed(nativeSave,file);
            check(matches(NbtIo.readCompressed(file,net.minecraft.nbt.NbtAccounter.create(1024*1024)),OWNER,dep),"exact deposit/escrow after native round trip");
            check(!matches(save(dep,item(7)),OWNER,dep),"old deposit not sealed");
            var renamed=item(2);renamed.remove("components");
            check(!matches(save(dep,renamed),OWNER,dep),"stack NBT identity not just count");
            check(!matches(nativeSave,UUID.randomUUID(),dep),"different owner");
            var other=dep.copy();other.putString("Cents","124");
            check(!matches(nativeSave,OWNER,other),"escrow quote mismatch");
            var empty=sale(7,0);
            check(matches(save(empty,null),OWNER,empty)&&!matches(save(empty,item(2)),OWNER,empty),"fully consumed deposit");

            var bulk=sale(67,-1);int[] counts=new int[SLOTS];counts[35]=64;counts[3]=3;
            bulk.putIntArray(INVENTORY_COUNTS,counts);
            var bulkSave=save(bulk,null);addSlot(bulkSave,4);
            var equipment=new CompoundTag();equipment.put("offhand",item(7));bulkSave.put("equipment",equipment); // 26.3 equipment is not part of Inventory
            NbtIo.writeCompressed(bulkSave,file);
            check(matches(NbtIo.readCompressed(file,net.minecraft.nbt.NbtAccounter.create(1024*1024)),OWNER,bulk),"bulk after removal, unrelated slots untouched");
            var invalidSlot=bulkSave.copy();addSlot(invalidSlot,150);
            check(!matches(invalidSlot,OWNER,bulk),"legacy equipment index in native 26.3 Inventory is malformed");
            addSlot(bulkSave,35);
            check(!matches(bulkSave,OWNER,bulk),"one selected slot still occupied");
            var lost=save(bulk,null);lost.remove("Inventory");check(!matches(lost,OWNER,bulk),"missing inventory not empty");
            var malformed=save(bulk,null);var list=new ListTag();list.add(StringTag.valueOf("wrong"));malformed.put("Inventory",list);
            check(!matches(malformed,OWNER,bulk),"wrong inventory type not empty");
            var bad=bulk.copy();bad.putInt("Count",64);check(!matches(save(bad,null),OWNER,bad),"count disagreement");
            var old=bulk.copy();old.remove("Owner");check(!matches(save(old,null),OWNER,old),"legacy without proof is held");
            System.out.println("Shop sale native reserve proof: deposit, bulk, owner, quantity, tag and legacy checks passed.");
        }finally{Files.deleteIfExists(file);}
    }
}
