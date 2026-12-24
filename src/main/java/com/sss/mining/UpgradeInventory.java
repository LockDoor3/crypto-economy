package com.sss.mining;

import com.sss.cryptoeconomy.PortNbt;

import java.util.function.Predicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** Normalizes old serialized upgrade slots without requiring any external item registration. */
final class UpgradeInventory {
    static final String DORMANT="DormantUpgradeItems";
    private static final String[] PATHS={"upgrade_speed","upgrade_energy","upgrade_muffling"};
    private static final int INPUT=UpgradeCard.END, OUTPUT=INPUT+1;
    record Data(CompoundTag installed,CompoundTag input,CompoundTag output,ListTag dormant){}

    private UpgradeInventory(){}

    static int handInstallCount(int held,int installed,int limit){
        return Math.max(0,Math.min(held,Math.max(0,limit-installed)));
    }

    static String path(int slot){return PATHS[slot-UpgradeCard.FIRST];}

    static CompoundTag migrate(CompoundTag stack){
        String id=stack.getStringOr("id","");
        String canonical=MiningIds.canonicalSavedItemId(id);
        if (!canonical.equals(id)) {
            var migrated=stack.copy();
            migrated.putString("id",canonical);
            return migrated;
        }
        for(int slot=UpgradeCard.FIRST;slot<UpgradeCard.END;slot++){
            String path=path(slot);
            if(id.equals("mekanism:"+path)){
                var migrated=stack.copy();
                migrated.putString("id",Mining.ID+":"+path);
                return migrated;
            }
        }
        return stack;
    }

    static Data load(CompoundTag rig,Predicate<CompoundTag> available){
        var inventory=rig.getCompoundOrEmpty("Items").copy();
        var previousDormant=PortNbt.list(inventory,DORMANT,Tag.TAG_COMPOUND);
        inventory.remove(DORMANT);
        var installed=PortNbt.list(inventory,"Items",Tag.TAG_COMPOUND);
        var dormant=new ListTag();
        var occupied=new boolean[OUTPUT+1];
        boolean valid=inventory.getIntOr("Size",0)==UpgradeCard.END;
        for(int i=0;i<installed.size();){
            var original=installed.getCompoundOrEmpty(i);
            int slot=original.getIntOr("Slot",0);
            if(slot<UpgradeCard.FIRST||slot>=UpgradeCard.END){
                var canonical=MiningIds.canonicalSavedItemId(original.getStringOr("id",""));
                if(!canonical.equals(original.getStringOr("id","")))original.putString("id",canonical);
                i++;
                continue;
            }
            if(!hasItem(original)){installed.remove(i);continue;}
            var migrated=migrate(original);
            if(valid&&!occupied[slot]&&available.test(migrated)){
                installed.set(i++,migrated);
                occupied[slot]=true;
            }else{
                archive(dormant,original,slot);
                installed.remove(i);
            }
        }
        var input=staged(rig.getCompoundOrEmpty("UpgradeInput"),available,dormant,INPUT);
        var output=staged(rig.getCompoundOrEmpty("UpgradeOutput"),available,dormant,OUTPUT);
        occupied[INPUT]=hasItem(input);
        occupied[OUTPUT]=hasItem(output);
        // An unavailable stack can be restored if its item is known again and its slot is still empty.
        for(int i=0;i<previousDormant.size();i++){
            var original=previousDormant.getCompoundOrEmpty(i);
            int slot=original.getIntOr("Slot",0);
            var migrated=migrate(original);
            if(slot<UpgradeCard.FIRST||slot>OUTPUT||occupied[slot]||slot<INPUT&&!valid
                    ||!available.test(migrated)){
                dormant.add(original.copy());
                continue;
            }
            if(slot<INPUT)installed.add(migrated);
            else{
                var stack=migrated.copy();
                stack.remove("Slot");
                if(slot==INPUT)input=stack;else output=stack;
            }
            occupied[slot]=true;
        }
        if(valid)inventory.put("Items",installed);
        return new Data(inventory,input,output,dormant);
    }

    private static CompoundTag staged(CompoundTag original,Predicate<CompoundTag> available,ListTag dormant,int slot){
        if(!hasItem(original))return new CompoundTag();
        var migrated=migrate(original);
        if(available.test(migrated))return migrated;
        archive(dormant,original,slot);
        return new CompoundTag();
    }
    private static boolean hasItem(CompoundTag stack){
        return !stack.isEmpty()&&!"minecraft:air".equals(stack.getStringOr("id",""));
    }
    private static void archive(ListTag dormant,CompoundTag original,int slot){
        var preserved=original.copy();
        preserved.putInt("Slot",slot);
        dormant.add(preserved);
    }
}
