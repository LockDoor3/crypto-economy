package com.sss.cryptoeconomy;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.*;

/** Exercise the real sale predicate, actual vanilla stacks, enchantment/repair tags and save bytes. */
public final class ShopSaleEligibilityMatrixTest {
    private static int cases;
    private static void expect(ItemStack actual,ItemStack base,boolean allowed,String label){
        var before=actual.save(new CompoundTag());
        var canonical=base.save(new CompoundTag());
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
                            if(enchant>=1)actual.enchant(Enchantments.UNBREAKING,enchant==1?1:3);
                            if(enchant>=2)actual.enchant(Enchantments.MENDING,1);
                            if(enchant>=3)actual.enchant(Enchantments.VANISHING_CURSE,1);
                            actual.getOrCreateTag().putInt("RepairCost",repair);
                            if(other==1)actual.setHoverName(Component.literal("named"));
                            if(other==2)actual.getOrCreateTag().putString("fixture","unpriced");
                            if(other==3)actual.getOrCreateTag().putBoolean("Unbreakable",true);
                            if(other==4)actual.getOrCreateTag().putInt("CustomModelData",5);
                            expect(actual,base,damage==0&&repair>=0&&other==0,"wear/enchant/anvil/extra "+item);
                        }
        }
        var sword=new ItemStack(Items.DIAMOND_SWORD);
        for(Tag raw:new Tag[]{IntTag.valueOf(-1),LongTag.valueOf(0),StringTag.valueOf("0"),
                              DoubleTag.valueOf(0.0),IntTag.valueOf(1)}){
            var actual=sword.copy();actual.getOrCreateTag().put("Damage",raw);
            expect(actual,sword,false,"malformed or nonzero raw Damage");
        }
        for(Tag raw:new Tag[]{LongTag.valueOf(0),StringTag.valueOf("1"),IntTag.valueOf(-1)}){
            var actual=sword.copy();actual.enchant(Enchantments.UNBREAKING,1);actual.getOrCreateTag().put("RepairCost",raw);
            expect(actual,sword,false,"malformed anvil repair metadata");
        }
        var book=new ItemStack(Items.ENCHANTED_BOOK);
        for(Enchantment enchant:new Enchantment[]{Enchantments.MENDING,Enchantments.SHARPNESS,Enchantments.BLOCK_EFFICIENCY}){
            var actual=book.copy();EnchantedBookItem.addEnchantment(actual,new EnchantmentInstance(enchant,1));actual.setRepairCost(1);
            expect(actual,book,true,"priced enchanted-book identity, no price is invented");
            expect(actual,new ItemStack(Items.BOOK),false,"enchanted book is not a normal book");
        }
        var bad=sword.copy();bad.getOrCreateTag().putString("Enchantments","not a list");expect(bad,sword,false,"malformed enchant list");
        var list=new ListTag();var row=new CompoundTag();row.putString("id","minecraft:unbreaking");row.putShort("lvl",(short)0);list.add(row);
        bad=sword.copy();bad.getOrCreateTag().put("Enchantments",list);expect(bad,sword,false,"zero enchant level");
        row.putShort("lvl",(short)1);row.putString("payload","unknown");
        bad=sword.copy();bad.getOrCreateTag().put("Enchantments",list);expect(bad,sword,false,"nested unrelated metadata");
        var plain=new ItemStack(Items.STONE);
        var empty=plain.copy();empty.setTag(new CompoundTag());expect(empty,plain,true,"empty NBT");
        var custom=plain.copy();custom.getOrCreateTag().putLong("Work",0);expect(custom,plain,false,"Work does not become an allowed generic tag");
        var container=new ItemStack(Items.SHULKER_BOX);var withContents=container.copy();
        var contents=new CompoundTag();var stacks=new ListTag();var st=new ItemStack(Items.DIAMOND,64).save(new CompoundTag());st.putByte("Slot",(byte)0);stacks.add(st);contents.put("Items",stacks);
        withContents.getOrCreateTag().put("BlockEntityTag",contents);
        expect(withContents,container,false,"container with stored items cannot be sold at empty-item price");
        var variant=plain.copy();variant.getOrCreateTag().putString("Variant","A");
        var wrong=variant.copy();wrong.getOrCreateTag().putString("Variant","B");
        expect(wrong,variant,false,"unrelated canonical variants cannot be normalized");
        expect(variant.copy(),variant,true,"exact canonical variant remains eligible");
        System.out.println("Real vanilla ItemStack durability/enchantment/NBT matrix: "+cases+" checks; all exact, no mutation.");
    }
}
