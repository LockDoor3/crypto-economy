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

/** Real item tags, persisted round trips, cosmetic-only comparison and tooltip style. */
public final class MarketItemOwnerTest {
    private static void ok(boolean b,String why){if(!b)throw new AssertionError(why);}
    private static void custom(ItemStack stack,Consumer<CompoundTag> edit){edit.accept(stack.getOrCreateTag());}
    public static void main(String[] args)throws Exception{
        SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var items=(net.minecraftforge.registries.ForgeRegistry<Item>)net.minecraftforge.registries.ForgeRegistries.ITEMS;
        items.unfreeze();((MappedRegistry<Item>)BuiltInRegistries.ITEM).unfreeze();
        var owner=UUID.randomUUID();
        for(String path:List.of("market_interface","advanced_market_interface","me_market_interface")){
            var id=new net.minecraft.resources.ResourceLocation("crypto_economy",path);
            var item=new BlockItem(net.minecraft.world.level.block.Blocks.STONE,new Item.Properties());
            items.register(id,item);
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
            ok(sample.getTagElement("BlockEntityTag")==null,"display snapshot must not be BE ownership data");
            var restored=ItemStack.of(sample.save(new CompoundTag()));
            ok(restored.getCount()==3&&ItemStack.isSameItemSameTags(sample,restored),"native stack save/load retains metadata");
            ok(ShopSaleEligibility.matches(sample,canonical),"valid cosmetic owner preserves catalogue sale");
            ok(MarketItemOwner.matchesCanonical(sample,canonical),"valid owner preserves exact prototype match");
            var normalized=MarketItemOwner.without(sample);
            ok(normalized!=sample&&normalized.getCount()==3&&ItemStack.isSameItemSameTags(normalized,canonical),"only cosmetic marker removed on copy");
            ok(ItemStack.isSameItemSameTags(sample,restored),"source stack untouched by quote normalization");
            Tag snapshot=(sample.getTag().get(MarketItemOwner.TAG)).copy();
            var bad=sample.copy();custom(bad,t->t.putString("Other","unknown"));
            ok(!ShopSaleEligibility.matches(bad,canonical)&&!MarketItemOwner.matchesCanonical(bad,canonical),"unrelated custom tag retained and refused");
            bad=sample.copy();bad.setHoverName(Component.literal("distinct"));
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
