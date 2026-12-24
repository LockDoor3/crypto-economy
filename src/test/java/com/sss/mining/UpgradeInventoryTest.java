package com.sss.mining;

import com.sss.cryptoeconomy.PortNbt;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** Serialized migration coverage without launching a Minecraft world or loading Mekanism. */
public final class UpgradeInventoryTest {
    public static void main(String[] args) {
        CompoundTag rig=new CompoundTag();
        var inventory=new CompoundTag();
        inventory.putInt("Size",9);
        var installed=new ListTag();
        installed.add(stack("project_mining:rtx_2060_ti",0,1));
        installed.add(stack("mekanism:upgrade_speed",6,32));
        installed.add(stack("removed_mod:custom_upgrade",7,3));
        inventory.put("Items",installed);
        rig.put("Items",inventory);
        rig.put("UpgradeInput",stack("mekanism:upgrade_energy",-1,7));
        rig.put("UpgradeOutput",stack("mekanism:upgrade_muffling",-1,1));
        rig.putInt("Install",17);
        var original=rig.copy();

        var migrated=UpgradeInventory.load(rig,UpgradeInventoryTest::nativeItem);
        check(original.equals(rig),"Loading changed the original serialized world data");
        var ready=PortNbt.list(migrated.installed(),"Items",Tag.TAG_COMPOUND);
        check(ready.size()==2,"Installed item count changed");
        assertStack(ready.getCompoundOrEmpty(0),"crypto_economy:rtx_2060_super",0,1);
        check(MiningIds.legacySavedItemId("crypto_economy:basic_mining_rig").equals("project_mining:basic_mining_rig"),
                "Old unlocks must remain usable");
        check(MiningIds.canonicalSavedItemId("project_mining:retired_item").equals("project_mining:retired_item"),
                "Unrecognized items must not be remapped");
        assertStack(ready.getCompoundOrEmpty(1),"crypto_economy:upgrade_speed",6,32);
        assertStack(migrated.input(),"crypto_economy:upgrade_energy",-1,7);
        assertStack(migrated.output(),"crypto_economy:upgrade_muffling",-1,1);
        assertStack(migrated.dormant().getCompoundOrEmpty(0),"removed_mod:custom_upgrade",7,3);
        check(rig.getIntOr("Install",0)==17,"Installation timer was consumed during NBT migration");

        var persisted=save(migrated);
        var rows=PortNbt.list(persisted.getCompoundOrEmpty("Items"),"Items",Tag.TAG_COMPOUND);
        rows.add(stack("project_mining:upgrade_energy",7,32));
        persisted.put("UpgradeInput",stack("removed_mod:staged_upgrade",-1,4));
        var reloaded=UpgradeInventory.load(persisted,UpgradeInventoryTest::nativeItem);
        ready=PortNbt.list(reloaded.installed(),"Items",Tag.TAG_COMPOUND);
        assertStack(ready.getCompoundOrEmpty(2),"crypto_economy:upgrade_energy",7,32);
        check(reloaded.input().isEmpty(),"Unavailable staging input became active");
        check(reloaded.dormant().size()==2,"Unavailable item or input was lost");
        var unchanged=UpgradeInventory.load(save(reloaded),UpgradeInventoryTest::nativeItem);
        check(reloaded.equals(unchanged),"Dormant item data drifted on a second load");

        var withAddon=UpgradeInventory.load(save(reloaded),tag->true);
        assertStack(withAddon.input(),"removed_mod:staged_upgrade",-1,4);
        assertStack(withAddon.dormant().getCompoundOrEmpty(0),"removed_mod:custom_upgrade",7,3);
        var cleared=save(withAddon);
        PortNbt.list(cleared.getCompoundOrEmpty("Items"),"Items",Tag.TAG_COMPOUND).remove(2);
        var resumed=UpgradeInventory.load(cleared,tag->true);
        assertStack(PortNbt.list(resumed.installed(),"Items",Tag.TAG_COMPOUND).getCompoundOrEmpty(2),
                "removed_mod:custom_upgrade",7,3);
        check(resumed.dormant().isEmpty(),"Restored item stayed in dormant storage");
        assertServerSpeedCards();
        check(UpgradeInventory.handInstallCount(8,0,96)==8,"Whole held speed stack should be installed");
        check(UpgradeInventory.handInstallCount(2,0,1)==1,"Muffling must stop at one");
        check(UpgradeInventory.handInstallCount(8,93,96)==3,"Server speed must stop at 96");
        check(UpgradeInventory.handInstallCount(8,16,16)==0,"Full slot consumes nothing");
        check(Yield.power(100,100,16*2)==68,"Full energy upgrade should use 68 percent of stock power");
        System.out.println("PASS: preserved old installed counts and checked energy multiplier");
    }

    private static void assertServerSpeedCards(){
        int[] cards={0,64,65,80,81,96};
        int[] expected={100,228,233,308,318,468};
        for(int i=0;i<cards.length;i++)
            check(MiningSpeedTiers.powerPercent(cards[i],2,true)==expected[i],"Incorrect server power tier at "+cards[i]);
        check(MiningSpeedTiers.powerPercent(64,2,false)==228,"Other rigs must keep their power behavior");
        check(MiningSpeedTiers.effectColor(64,true)==0&&MiningSpeedTiers.effectColor(65,true)==0xffa34d
                &&MiningSpeedTiers.effectColor(80,true)==0xffa34d&&MiningSpeedTiers.effectColor(81,true)==0xff5961
                &&MiningSpeedTiers.effectColor(96,true)==0xff5961&&MiningSpeedTiers.effectColor(65,false)==0,
                "Incorrect thresholds for the server speed tint");
        var rig=new CompoundTag();
        var inventory=new CompoundTag();
        inventory.putInt("Size",9);
        var installed=new ListTag();
        installed.add(stack("crypto_economy:upgrade_speed",6,96));
        inventory.put("Items",installed);
        rig.put("Items",inventory);
        var restored=UpgradeInventory.load(rig,UpgradeInventoryTest::nativeItem);
        assertStack(PortNbt.list(restored.installed(),"Items",Tag.TAG_COMPOUND).getCompoundOrEmpty(0),"crypto_economy:upgrade_speed",6,96);
        assertStack(PortNbt.list(UpgradeInventory.load(save(restored),UpgradeInventoryTest::nativeItem).installed()
                ,"Items",Tag.TAG_COMPOUND).getCompoundOrEmpty(0),"crypto_economy:upgrade_speed",6,96);
    }

    private static CompoundTag save(UpgradeInventory.Data data){
        var saved=new CompoundTag();
        var inventory=data.installed().copy();
        inventory.put(UpgradeInventory.DORMANT,data.dormant().copy());
        saved.put("Items",inventory);
        saved.put("UpgradeInput",data.input().copy());
        saved.put("UpgradeOutput",data.output().copy());
        return saved;
    }
    private static boolean nativeItem(CompoundTag stack){
        return stack.getStringOr("id","").startsWith("crypto_economy:");
    }
    private static CompoundTag stack(String id,int slot,int count){
        var stack=new CompoundTag();
        stack.putString("id",id);
        stack.putByte("Count",(byte)count);
        if(slot>=0)stack.putInt("Slot",slot);
        var custom=new CompoundTag();
        custom.putString("AuditMarker","keep");
        stack.put("tag",custom);
        return stack;
    }
    private static void assertStack(CompoundTag stack,String id,int slot,int count){
        check(stack.equals(stack(id,slot,count)),"Unexpected stack: "+stack);
    }
    private static void check(boolean passed,String error){
        if(!passed)throw new AssertionError(error);
    }
}
