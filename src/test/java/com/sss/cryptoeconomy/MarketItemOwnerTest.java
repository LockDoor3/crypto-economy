package com.sss.cryptoeconomy;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;

/** Real item tags, persisted round trips, cosmetic-only comparison and tooltip style. */
public final class MarketItemOwnerTest {
    private static void ok(boolean b,String why){if(!b)throw new AssertionError(why);}
    private static void custom(ItemStack stack,Consumer<CompoundTag> edit){CustomData.update(DataComponents.CUSTOM_DATA,stack,edit);}
    public static void main(String[] args)throws Exception{
        com.sss.cryptoeconomy.realty.PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var items=(MappedRegistry<Item>)BuiltInRegistries.ITEM;items.unfreeze(false);
        var lookup=net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
        com.sss.cryptoeconomy.realty.PortRealtyBootstrap.bindTestItems(lookup,Items.STONE);
        var owner=UUID.randomUUID();
        for(String path:List.of("market_interface","advanced_market_interface","me_market_interface")){
            var id=net.minecraft.resources.Identifier.fromNamespaceAndPath("crypto_economy",path);
            var item=new BlockItem(net.minecraft.world.level.block.Blocks.STONE,new Item.Properties().setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ITEM,id)));
            Registry.register(items,id,item);
            com.sss.cryptoeconomy.realty.PortRealtyBootstrap.bindTestItems(lookup,item);
            var canonical=new ItemStack(item);
            var sample=new ItemStack(item,3);
            var lines=new ArrayList<Component>();
            MarketItemOwner.append(sample,lines::add);ok(lines.isEmpty(),"fresh item has no previous owner");
            MarketItemOwner.remember(sample,owner,"SSS_Loc");
            MarketItemOwner.append(sample,lines::add);ok(lines.size()==1,"one owner line");
            var line=lines.get(0);
            ok(line.getStyle().getColor().equals(net.minecraft.network.chat.TextColor.fromLegacyFormat(ChatFormatting.GRAY)),"gray label");
            var content=(TranslatableContents)line.getContents();
            ok(content.getKey().equals("crypto_economy.market.owner_label"),"localized label");
            var name=(Component)content.getArgs()[0];
            ok(name.getString().equals("SSS_Loc")&&name.getStyle().getColor().equals(net.minecraft.network.chat.TextColor.fromLegacyFormat(ChatFormatting.GREEN)),"green name");
            ok(!sample.has(DataComponents.BLOCK_ENTITY_DATA),"display snapshot must not be BE ownership data");
            var restored=PortItemStacks.load(lookup,PortItemStacks.save(lookup,sample));
            ok(restored.getCount()==3&&ItemStack.isSameItemSameComponents(sample,restored),"native stack save/load retains metadata");
            ok(ShopSaleEligibility.matches(sample,canonical),"valid cosmetic owner preserves catalogue sale");
            ok(MarketItemOwner.matchesCanonical(sample,canonical),"valid owner preserves exact prototype match");
            var normalized=MarketItemOwner.without(sample);
            ok(normalized!=sample&&normalized.getCount()==3&&ItemStack.isSameItemSameComponents(normalized,canonical),"only cosmetic marker removed on copy");
            ok(ItemStack.isSameItemSameComponents(sample,restored),"source stack untouched by quote normalization");
            Tag snapshot=(sample.get(DataComponents.CUSTOM_DATA).copyTag().get(MarketItemOwner.TAG)).copy();
            var bad=sample.copy();custom(bad,t->t.putString("Other","unknown"));
            ok(!ShopSaleEligibility.matches(bad,canonical)&&!MarketItemOwner.matchesCanonical(bad,canonical),"unrelated custom tag retained and refused");
            bad=sample.copy();bad.set(DataComponents.CUSTOM_NAME,Component.literal("distinct"));
            ok(!ShopSaleEligibility.matches(bad,canonical)&&!MarketItemOwner.matchesCanonical(bad,canonical),"unrelated component retained and refused");
            bad=sample.copy();custom(bad,t->t.putString("Damage","zero"));
            ok(!ShopSaleEligibility.matches(bad,canonical)&&!MarketItemOwner.matchesCanonical(bad,canonical),"invalid damage rejected");
            bad=sample.copy();custom(bad,t->t.putString("Enchantments","not a list"));
            ok(!ShopSaleEligibility.matches(bad,canonical)&&!MarketItemOwner.matchesCanonical(bad,canonical),"invalid enchant rejected");
            bad=sample.copy();custom(bad,t->{var marker=(CompoundTag)snapshot.copy();marker.putString("Name","bad name");t.put(MarketItemOwner.TAG,marker);});
            ok(!ShopSaleEligibility.matches(bad,canonical)&&!MarketItemOwner.matchesCanonical(bad,canonical),"malformed owner name not whitelisted");
            bad=sample.copy();custom(bad,t->{var marker=(CompoundTag)snapshot.copy();marker.putString("Machine","not cosmetic");t.put(MarketItemOwner.TAG,marker);});
            ok(!ShopSaleEligibility.matches(bad,canonical)&&!MarketItemOwner.matchesCanonical(bad,canonical),"extra owner payload field rejected");
            var nonMarket=new ItemStack(Items.STONE);custom(nonMarket,t->t.put(MarketItemOwner.TAG,snapshot.copy()));
            ok(!ShopSaleEligibility.matches(nonMarket,new ItemStack(Items.STONE))&&!MarketItemOwner.matchesCanonical(nonMarket,new ItemStack(Items.STONE)),"marker cannot normalize non-market items");
            lines.clear();MarketItemOwner.append(nonMarket,lines::add);ok(lines.isEmpty(),"non-market tooltip unchanged");
        }
        System.out.println("PASS: MarketItemOwner native stack persistence, localized green owner, cosmetic-only quote/study, malformed and unrelated payloads rejected");
    }
}
