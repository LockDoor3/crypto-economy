package com.sss.cryptoeconomy;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;

/** Sale-only service tag regression coverage on real vanilla stacks. */
public final class ShopSafeServiceMetadataTest {
    private static int cases;
    private static void expect(ItemStack actual,ItemStack base,boolean allowed,String label){
        var before=actual.save(new CompoundTag());var canonical=base.save(new CompoundTag());
        if(ShopSaleEligibility.matches(actual,base)!=allowed)
            throw new AssertionError(label+" actual="+before+" base="+canonical+" expected="+allowed);
        if(!before.equals(actual.save(new CompoundTag()))||!canonical.equals(base.save(new CompoundTag())))
            throw new AssertionError("price matching mutated stack: "+label);
        cases++;
    }
    public static void main(String[] args)throws Exception{
        SharedConstants.tryDetectVersion();
        var bootstrap=Bootstrap.class.getDeclaredField("isBootstrapped");bootstrap.setAccessible(true);bootstrap.setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var plain=new ItemStack(Items.STONE);var sword=new ItemStack(Items.DIAMOND_SWORD);
        var stacks=new ListTag();var stored=new ItemStack(Items.DIAMOND,64).save(new CompoundTag());stored.putByte("Slot",(byte)0);stacks.add(stored);
        // Empty storage bookkeeping is not valuable content. Exercise actual vanilla item registries.
        Item[] emptyContainers={Items.BLUE_SHULKER_BOX,Items.SHULKER_BOX,Items.CHEST,Items.TRAPPED_CHEST,
                Items.BARREL,Items.HOPPER,Items.DISPENSER,Items.DROPPER};
        String[] entityIds={"shulker_box","shulker_box","chest","trapped_chest","barrel","hopper","dispenser","dropper"};
        for(int i=0;i<emptyContainers.length;i++){
            var base=new ItemStack(emptyContainers[i]);
            var actual=base.copy();var be=actual.getOrCreateTagElement("BlockEntityTag");
            expect(actual,base,true,"empty vanilla container tag");
            be.putString("id","minecraft:"+entityIds[i]);be.put("ForgeCaps",new CompoundTag());
            expect(actual,base,true,"compatible type and empty ForgeCaps");
            for(String marker:new String[]{"(+NBT)","\"(+NBT)\"","{\"text\":\"(+NBT)\"}"}){
                var lore=new ListTag();lore.add(StringTag.valueOf(marker));actual.getOrCreateTagElement("display").put("Lore",lore);
                expect(actual,base,true,"observed harmless lore and empty storage");
            }
            be.put("Items",new ListTag());expect(actual,base,true,"explicit empty contents");
            var changed=actual.copy();changed.getTagElement("BlockEntityTag").putString("id","minecraft:furnace");
            expect(changed,base,false,"mismatched type");
            changed=actual.copy();changed.getTagElement("BlockEntityTag").putString("Items","");expect(changed,base,false,"malformed contents");
            changed=actual.copy();changed.getTagElement("BlockEntityTag").put("Items",stacks.copy());expect(changed,base,false,"filled container");
            changed=actual.copy();changed.getTagElement("BlockEntityTag").putString("LootTable","fixture:loot");expect(changed,base,false,"loot table");
            changed=actual.copy();changed.getTagElement("BlockEntityTag").putString("Lock","secret");expect(changed,base,false,"lock");
            changed=actual.copy();changed.getTagElement("BlockEntityTag").getCompound("ForgeCaps").putInt("energy",1);expect(changed,base,false,"nonempty capability");
            changed=actual.copy();changed.getTagElement("BlockEntityTag").putInt("modded",0);expect(changed,base,false,"unknown nested field");
            changed=actual.copy();changed.getTagElement("display").putString("Name","custom");expect(changed,base,false,"custom display name");
            changed=actual.copy();var otherLore=new ListTag();otherLore.add(StringTag.valueOf("{\"text\":\"not marker\"}"));changed.getTagElement("display").put("Lore",otherLore);expect(changed,base,false,"custom lore");
            changed=actual.copy();changed.getTagElement("display").putString("Lore","(+NBT)");expect(changed,base,false,"malformed lore");
        }
        var pseudoContainer=plain.copy();pseudoContainer.getOrCreateTagElement("BlockEntityTag").putString("id","minecraft:chest");
        expect(pseudoContainer,plain,false,"container tag on another item");
        var service=plain.copy();service.getOrCreateTag().put("ForgeCaps",new CompoundTag());
        service.getOrCreateTag().putInt("HideFlags",127);service.getOrCreateTagElement("display").put("Lore",new ListTag());
        expect(service,plain,true,"empty ForgeCaps, valid tooltip visibility and empty lore on plain item");
        var unsafe=service.copy();unsafe.getTag().getCompound("ForgeCaps").putInt("state",1);expect(unsafe,plain,false,"nonempty capability bookkeeping");
        unsafe=service.copy();unsafe.getTag().putInt("HideFlags",256);expect(unsafe,plain,false,"unknown tooltip flag bits");
        unsafe=service.copy();unsafe.getTag().putString("HideFlags","127");expect(unsafe,plain,false,"malformed tooltip flags");
        unsafe=service.copy();unsafe.getTag().putInt("CustomModelData",5);expect(unsafe,plain,false,"custom model variants stay protected");
        var damageWithService=sword.copy();damageWithService.setDamageValue(1);damageWithService.getOrCreateTag().putInt("HideFlags",2);
        expect(damageWithService,sword,false,"harmless metadata cannot bypass wear");
        var priced=plain.copy();priced.getOrCreateTag().putInt("HideFlags",1);
        var pricedDifferent=plain.copy();pricedDifferent.getOrCreateTag().putInt("HideFlags",2);
        expect(pricedDifferent,priced,false,"explicitly priced metadata cannot be normalized");
        expect(plain,priced,false,"missing explicitly priced metadata");
        System.out.println("Safe service metadata sale eligibility: "+cases+" checks; strict content and identity preserved.");
    }
}
