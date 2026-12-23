package com.sss.cryptoeconomy;

import com.sss.mining.MiningItemWear;
import java.math.BigInteger;
import java.nio.file.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.*;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.core.Registry;

/** Isolated Forge item registry and actual item stacks; never opens a game or player save. */
public final class ShopSaleEligibilityTest {
    static void ok(boolean v,String s){if(!v)throw new AssertionError(s);}
    public static void main(String[] args)throws Exception{
        SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);
        PortVanillaFixtures.prepareOfflineLoader();
        BuiltInRegistries.bootStrap();
        var sword=new ItemStack(Items.DIAMOND_SWORD); var fresh=sword.copy();fresh.enchant(PortVanillaFixtures.enchant(Enchantments.SHARPNESS),3);
        ok(ShopSaleEligibility.matches(fresh,sword),"intact enchanted sword");
        fresh.set(DataComponents.REPAIR_COST,7);
        var original=PortVanillaFixtures.saved(fresh);ok(ShopSaleEligibility.matches(fresh,sword),"intact anvil-enchanted sword");
        ok(original.equals(PortVanillaFixtures.saved(fresh)),"sale eligibility cannot strip player stack tags");
        var bad=fresh.copy();bad.setDamageValue(1);
        ok(ShopSaleEligibility.damaged(bad)&&!ShopSaleEligibility.matches(bad,sword),"1 damage, enchanted");
        bad.set(DataComponents.UNBREAKABLE,new Unbreakable(true));
        ok(ShopSaleEligibility.damaged(bad),"unbreakable flag cannot mask positive damage");
        bad=fresh.copy();bad.setDamageValue(bad.getMaxDamage()-1);ok(!ShopSaleEligibility.matches(bad,sword),"near break");
        bad.setDamageValue(0);ok(ShopSaleEligibility.matches(bad,sword),"fully repaired");
        PortVanillaFixtures.custom(bad,tag->tag.putString("Damage","zero"));ok(!ShopSaleEligibility.matches(bad,sword),"invalid vanilla wear tag");
        bad=fresh.copy();PortVanillaFixtures.custom(bad,tag->tag.putString("RepairCost","zero"));ok(!ShopSaleEligibility.matches(bad,sword),"invalid anvil cost");
        bad=fresh.copy();PortVanillaFixtures.custom(bad,tag->tag.putString("custom_owner","fixture"));ok(!ShopSaleEligibility.matches(bad,sword),"custom item identity");
        bad=fresh.copy();PortVanillaFixtures.custom(bad,tag->tag.putString("Enchantments","not a list"));ok(!ShopSaleEligibility.matches(bad,sword),"malformed enchant list");
        var shulker=new ItemStack(Items.SHULKER_BOX);shulker.set(DataComponents.CONTAINER_LOOT,new net.minecraft.world.item.component.SeededContainerLoot(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,net.minecraft.resources.ResourceLocation.parse("test:loot")),0L));
        ok(!ShopSaleEligibility.matches(shulker,new ItemStack(Items.SHULKER_BOX)),"container metadata not ignored");
        var book=new ItemStack(Items.ENCHANTED_BOOK);var charged=book.copy();
        charged=EnchantedBookItem.createForEnchantment(new net.minecraft.world.item.enchantment.EnchantmentInstance(PortVanillaFixtures.enchant(Enchantments.MENDING),1));
        ok(ShopSaleEligibility.matches(charged,book),"book base registry item, stored enchantments");
        ok(!ShopSaleEligibility.matches(charged,new ItemStack(Items.BOOK)),"enchanted books are not priced as ordinary books");
        ok(!ItemStack.isSameItemSameComponents(fresh,sword),"study and sweep identity stay strict");
        var offer=new LaptopCatalog.Offer(sword,BigInteger.valueOf(103));
        ok(ShopSaleQuote.unit(offer.cents(),offer.stack().getCount()).equals(BigInteger.valueOf(103)),"same base unit");
        // Test objects are the actual production class used by both registry suppliers.
        var ctor=Class.forName("com.sss.mining.Gpu").getDeclaredConstructor(int.class,int.class,boolean.class);
        ctor.setAccessible(true);
        var registry=(net.minecraft.core.MappedRegistry<Item>)BuiltInRegistries.ITEM;
        registry.unfreeze();
        for(boolean module:new boolean[]{false,true}){
            Item ig=(Item)ctor.newInstance(5,module?3:1,module);
            Registry.register(registry,net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("fixture",module?"cassette":"gpu"),ig);
            var canon=new ItemStack(ig);var item=canon.copy();
            ok(MiningItemWear.tracked(ig)&&ShopSaleEligibility.matches(item,canon),"fresh mining hardware");
            PortVanillaFixtures.custom(item,tag->tag.putLong("Work",0));ok(ShopSaleEligibility.matches(item,canon),"zero custom wear");
            PortVanillaFixtures.custom(item,tag->tag.putLong("Work",1));ok(ShopSaleEligibility.damaged(item)&&!ShopSaleEligibility.matches(item,canon),"first wear unit");
            PortVanillaFixtures.custom(item,tag->tag.putLong("Work",-1));ok(!ShopSaleEligibility.matches(item,canon),"negative wear");
            PortVanillaFixtures.custom(item,tag->tag.putString("Work","0"));ok(!ShopSaleEligibility.matches(item,canon),"malformed work");
        }
        String menu=Files.readString(Path.of("src/main/java/com/sss/cryptoeconomy/LaptopMenu.java"));
        ok(menu.contains("LaptopCatalog.saleOffer(seller.server,stack)")&&menu.contains("ShopSaleEligibility.matches(stack,rows.get(id).stack())"),"actual quote and UI paths");
        ok(menu.contains("ItemStack.isSameItemSameComponents(chosen,held)")&&menu.contains("depositStudyId()!=id"),"sweep and study retain exact sample");
        System.out.println("Shop sale eligibility passed: intact/anvil/damaged, exact NBT, books, GPU/cassette wear, base price and menu routes.");
    }
}
