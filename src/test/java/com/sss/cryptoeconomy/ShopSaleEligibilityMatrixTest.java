package com.sss.cryptoeconomy;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.*;

/** Exercise the real sale predicate, actual vanilla stacks, enchantment/repair tags and save bytes. */
public final class ShopSaleEligibilityMatrixTest {
    private static int cases;
    private static void expect(ItemStack actual,ItemStack base,boolean allowed,String label){
        var before=PortVanillaFixtures.saved(actual);
        var canonical=PortVanillaFixtures.saved(base);
        if(ShopSaleEligibility.matches(actual,base)!=allowed)
            throw new AssertionError(label+" actual="+before+" base="+canonical+" expected="+allowed);
        if(!before.equals(PortVanillaFixtures.saved(actual))||!canonical.equals(PortVanillaFixtures.saved(base)))
            throw new AssertionError("price matching mutated stack: "+label);
        cases++;
    }
    public static void main(String[] args)throws Exception{
        PortVanillaFixtures.ensureBootstrapped();
        Item[] items={Items.DIAMOND_SWORD,Items.NETHERITE_AXE,Items.IRON_PICKAXE,Items.GOLDEN_SHOVEL,
            Items.DIAMOND_HOE,Items.BOW,Items.CROSSBOW,Items.FISHING_ROD,Items.SHIELD,Items.SHEARS,
            Items.TRIDENT,Items.ELYTRA,Items.DIAMOND_HELMET,Items.NETHERITE_CHESTPLATE,
            Items.CHAINMAIL_BOOTS,Items.TURTLE_HELMET};
        for(Item item:items){
            var base=new ItemStack(item);
            int max=base.getMaxDamage();
            for(int damage:new int[]{0,1,Math.max(1,max/2),max-1,max,max+1})
                for(int enchant=0;enchant<4;enchant++)
                    for(int repair:new int[]{-1,0,1,63,Integer.MAX_VALUE})
                        for(int other=0;other<5;other++){
                            var actual=base.copy();
                            actual.setDamageValue(damage);
                            if(enchant>=1)actual.enchant(PortVanillaFixtures.enchant(Enchantments.UNBREAKING),enchant==1?1:3);
                            if(enchant>=2)actual.enchant(PortVanillaFixtures.enchant(Enchantments.MENDING),1);
                            if(enchant>=3)actual.enchant(PortVanillaFixtures.enchant(Enchantments.VANISHING_CURSE),1);
                            if(repair<0)PortVanillaFixtures.custom(actual,tag->tag.putInt("RepairCost",repair));
                            else actual.set(DataComponents.REPAIR_COST,repair);
                            if(other==1)actual.set(DataComponents.CUSTOM_NAME,Component.literal("named"));
                            if(other==2)PortVanillaFixtures.custom(actual,tag->tag.putString("fixture","unpriced"));
                            if(other==3)actual.set(DataComponents.UNBREAKABLE,net.minecraft.util.Unit.INSTANCE);
                            if(other==4)actual.set(DataComponents.CUSTOM_MODEL_DATA,new CustomModelData(java.util.List.of(5f),java.util.List.of(),java.util.List.of(),java.util.List.of()));
                            expect(actual,base,damage==0&&repair>=0&&other==0,"wear/enchant/anvil/extra "+item);
                        }
        }
        var sword=new ItemStack(Items.DIAMOND_SWORD);
        for(Tag raw:new Tag[]{IntTag.valueOf(-1),LongTag.valueOf(0),StringTag.valueOf("0"),
                              DoubleTag.valueOf(0.0),IntTag.valueOf(1)}){
            var actual=sword.copy();PortVanillaFixtures.custom(actual,tag->tag.put("Damage",raw));
            expect(actual,sword,false,"malformed or nonzero raw Damage");
        }
        for(Tag raw:new Tag[]{LongTag.valueOf(0),StringTag.valueOf("1"),IntTag.valueOf(-1)}){
            var actual=sword.copy();actual.enchant(PortVanillaFixtures.enchant(Enchantments.UNBREAKING),1);PortVanillaFixtures.custom(actual,tag->tag.put("RepairCost",raw));
            expect(actual,sword,false,"malformed anvil repair metadata");
        }
        var book=new ItemStack(Items.ENCHANTED_BOOK);
        for(net.minecraft.resources.ResourceKey<Enchantment> enchant:java.util.List.of(Enchantments.MENDING,Enchantments.SHARPNESS,Enchantments.EFFICIENCY)){
            var actual=book.copy();actual=bookWith(PortVanillaFixtures.enchant(enchant));actual.set(DataComponents.REPAIR_COST,1);
            expect(actual,book,true,"priced enchanted-book identity, no price is invented");
            expect(actual,new ItemStack(Items.BOOK),false,"enchanted book is not a normal book");
        }
        var bad=sword.copy();PortVanillaFixtures.custom(bad,tag->tag.putString("Enchantments","not a list"));expect(bad,sword,false,"malformed enchant list");
        var list=new ListTag();var row=new CompoundTag();row.putString("id","minecraft:unbreaking");row.putShort("lvl",(short)0);list.add(row);
        bad=sword.copy();PortVanillaFixtures.custom(bad,tag->tag.put("Enchantments",list));expect(bad,sword,false,"zero enchant level");
        row.putShort("lvl",(short)1);row.putString("payload","unknown");
        bad=sword.copy();PortVanillaFixtures.custom(bad,tag->tag.put("Enchantments",list));expect(bad,sword,false,"nested unrelated metadata");
        var plain=new ItemStack(Items.STONE);
        var empty=plain.copy();empty.set(DataComponents.CUSTOM_DATA,CustomData.of(new CompoundTag()));expect(empty,plain,true,"empty NBT");
        var custom=plain.copy();PortVanillaFixtures.custom(custom,tag->tag.putLong("Work",0));expect(custom,plain,false,"Work does not become an allowed generic tag");
        var container=new ItemStack(Items.SHULKER_BOX);var withContents=container.copy();
        withContents.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(java.util.List.of(new ItemStack(Items.DIAMOND,64))));
        expect(withContents,container,false,"container with stored items cannot be sold at empty-item price");
        var variant=plain.copy();PortVanillaFixtures.custom(variant,tag->tag.putString("Variant","A"));
        var wrong=variant.copy();PortVanillaFixtures.custom(wrong,tag->tag.putString("Variant","B"));
        expect(wrong,variant,false,"unrelated canonical variants cannot be normalized");
        expect(variant.copy(),variant,true,"exact canonical variant remains eligible");
        System.out.println("Real vanilla ItemStack durability/enchantment/NBT matrix: "+cases+" checks; all exact, no mutation.");
    }
    private static ItemStack bookWith(net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> enchant){
        var result=new ItemStack(Items.ENCHANTED_BOOK);
        var mutable=new net.minecraft.world.item.enchantment.ItemEnchantments.Mutable(net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
        mutable.set(enchant,1);
        result.set(DataComponents.STORED_ENCHANTMENTS,mutable.toImmutable());
        return result;
    }
}
