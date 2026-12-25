package com.sss.cryptoeconomy;

import java.math.BigInteger;
import java.util.Comparator;
import java.util.LinkedHashMap;
import net.minecraft.server.MinecraftServer;
import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.minecraft.core.registries.BuiltInRegistries;

/** Only the server sets the catalogue contents and prices. */
final class LaptopCatalog {
    private static final ModConfigSpec.Builder BUILDER=UnifiedConfig.serverBuilder();
    private static final ModConfigSpec.ConfigValue<List<? extends String>> ROWS=
        BUILDER.comment("Laptop shop author-defined entries: item_id|quantity|price_in_USDT_cents")
            .defineListAllowEmpty("offers",List.of(),LiteOffer::wellFormed);
    static void contributeConfig(){ ShopViewPreferences.contribute(); } // Define both the offers and view preferences before the shared specs are built.

    static void setWorldUnitPrice(Identifier id,BigInteger cents){
        if(!ShopPriceLimits.valid(cents))throw new IllegalArgumentException("Invalid unit price");
        id=Identifier.tryParse(LegacyPriceBaseline.canonicalId(id.toString()));
        var item=BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR);
        if(item==Items.AIR||ShopPriceEligibility.unpricedVanillaItem(id)||ShopPriceEligibility.unpricedItem(item)){
            throw new IllegalArgumentException("This item has no USDT price");
        }
        var previous=List.copyOf(ROWS.get());
        var next=new java.util.ArrayList<String>();
        for(String row:previous){
            var offer=LiteOffer.parse(row);
            if(offer==null||!id.equals(Identifier.tryParse(offer.id())))next.add(row);
        }
        next.add(id+"|1|"+cents);
        // This is a Forge SERVER config, in this world's serverconfig, not defaultconfigs.
        ROWS.set(List.copyOf(next));
        try{
            ROWS.save();
            ShopMaterialPrice.pricesChanged();
        }catch(RuntimeException error){
            ROWS.set(previous);
            throw error;
        }
    }
    record Offer(ItemStack stack,BigInteger cents) {}

    private record LiteOffer(String id,int count,BigInteger price) {
        static LiteOffer parse(String s){
            String[] fields=s.split("\\|",-1);
            if(fields.length!=3||Identifier.tryParse(fields[0])==null)return null;
            try{
                int count=Integer.parseInt(fields[1]);
                BigInteger price=ShopPriceLimits.parseConfigured(fields[2]);
                return count>0&&count<=64&&price!=null?
                        new LiteOffer(LegacyPriceBaseline.canonicalId(com.sss.mining.MiningIds.canonicalSavedItemId(fields[0])),count,price):null;
            }catch(NumberFormatException invalid){return null;}
        }
        static boolean wellFormed(Object value){return value instanceof String s&&parse(s)!=null;}
    }


    /** One authoritative offer without rebuilding and sorting the entire laptop catalogue on every hopper tick. */
    static Offer marketOffer(MinecraftServer server,ItemStack input){
        var item=input.getItem();
        if(item==CryptoEconomy.LAPTOP.get()||item==CryptoEconomy.MARKET_ITEM.get())return null;
        return shopOffer(server,input);
    }

    /** Single-row equivalent of snapshot(), including items that cannot be traded through automation. */
    static Offer shopOffer(MinecraftServer server,ItemStack input){
        var quote=baseOffer(server,input);
        return quote!=null&&ItemStack.isSameItemSameComponents(input,quote.stack())?quote:null;
    }

    /** Selling can accept ordinary enchantments; purchasing, research, previews and sample selection remain exact. */
    static Offer saleOffer(MinecraftServer server,ItemStack actual){
        if(actual==null||actual.isEmpty()||ShopSaleEligibility.damaged(actual))return null;
        var quote=baseOffer(server,actual);
        return quote!=null&&ShopSaleEligibility.matches(actual,quote.stack())?quote:null;
    }

    private static Offer baseOffer(MinecraftServer server,ItemStack input){
        var item=input.getItem();
        if(input.isEmpty()||MiningEquipmentTrade.blocked(item)||ShopPriceEligibility.unpricedItem(item))return null;
        if(item==Items.FIREWORK_ROCKET&&FireworkPrices.flight(input)<1)return null;
        Offer quote=null;
        for(String row:ROWS.get()){
            var rule=LiteOffer.parse(row);
            if(rule==null||BuiltInRegistries.ITEM.getValue(Identifier.tryParse(rule.id()))!=item)continue;
            var stack=new ItemStack(item,rule.count());
            if(stack.getCount()<=stack.getMaxStackSize())quote=new Offer(stack,rule.price());
        }
        if(quote==null){
            BigInteger cents=ShopPriceOverrides.snapshot(server).get(item);
            if(cents==null){
                if(ReviewedShopPrices.hasDerivedBucketPrice(item)){
                    // Explicit full-bucket prices (world or TOML) always win. Otherwise
                    // derive from the same authoritative empty-bucket offer used for trade.
                    var bucket=baseOffer(server,new ItemStack(Items.BUCKET));
                    cents=bucket==null?null:ReviewedShopPrices.filledBucketCents(item,bucket.cents(),bucket.stack().getCount());
                }else cents=RecipePrices.unitPrices(server).get(item);
            }
            if(cents==null)return null;
            quote=new Offer(new ItemStack(item),cents);
        }
        if(item==Items.FIREWORK_ROCKET)return rocketOffer(server,FireworkPrices.flight(input),quote);
        return quote;
    }

    /** Keep a configured base price, adding only additional gunpowder per three-rocket recipe. */
    private static Offer rocketOffer(MinecraftServer server,int flight,Offer base){
        if(flight<1||flight>3||base==null)return null;
        var prices=RecipePrices.unitPrices(server);
        var paper=prices.get(Items.PAPER); var powder=prices.get(Items.GUNPOWDER);
        var normal=FireworkPrices.cents(paper,powder,1);
        var variant=FireworkPrices.cents(paper,powder,flight);
        if(flight==1)return new Offer(FireworkPrices.rocket(1).copyWithCount(base.stack().getCount()),base.cents());
        if(normal==null||variant==null)return null;
        var cents=base.cents().add(variant.subtract(normal).multiply(BigInteger.valueOf(base.stack().getCount())));
        return ShopPriceLimits.valid(cents)?new Offer(FireworkPrices.rocket(flight).copyWithCount(base.stack().getCount()),cents):null;
    }

    static boolean samePurchasedOffer(Offer displayed,Offer live){
        return live!=null&&displayed.cents().equals(live.cents())
                &&displayed.stack().getCount()==live.stack().getCount()
                &&ItemStack.isSameItemSameComponents(displayed.stack(),live.stack());
    }

    static List<Offer> snapshot(MinecraftServer server){
        var offers=new LinkedHashMap<net.minecraft.world.item.Item,Offer>();
        RecipePrices.unitPrices(server).entrySet().stream()
            .filter(entry->!ShopPriceEligibility.unpricedItem(entry.getKey()))
            .sorted(Comparator.comparing(entry->BuiltInRegistries.ITEM.getKey(entry.getKey()).toString()))
            .forEach(entry->offers.put(entry.getKey(),new Offer(new ItemStack(entry.getKey()),entry.getValue())));
        ShopPriceOverrides.snapshot(server).entrySet().stream()
            .sorted(Comparator.comparing(entry->BuiltInRegistries.ITEM.getKey(entry.getKey()).toString()))
            .forEach(entry->offers.put(entry.getKey(),new Offer(new ItemStack(entry.getKey()),entry.getValue())));
        for(String row:ROWS.get()){
            var offer=LiteOffer.parse(row);
            if(offer==null)continue;
            var item=BuiltInRegistries.ITEM.getValue(Identifier.tryParse(offer.id()));
            // Do not remove legacy authored rows from disk; ignore them only while the ore rule applies.
            if(item==null||item==Items.AIR||ShopPriceEligibility.unpricedItem(item))continue;
            var stack=new ItemStack(item,offer.count());
            if(stack.getCount()>stack.getMaxStackSize())continue;
            offers.put(item,new Offer(stack,offer.price()));
        }
        // Derived filled-bucket rows must match live buy/sell quotes when the empty
        // bucket is overridden. baseOffer preserves an explicit full-bucket override.
        for(var filled:ReviewedShopPrices.filledBuckets()){
            var offer=baseOffer(server,new ItemStack(filled));
            if(offer==null)offers.remove(filled);
            else offers.put(filled,offer);
        }
        var rows=new java.util.ArrayList<Offer>();
        for(var offer:offers.values()){
            if(!offer.stack().is(Items.FIREWORK_ROCKET)){rows.add(offer);continue;}
            for(int flight=1;flight<=3;flight++){
                var variant=rocketOffer(server,flight,offer);
                if(variant!=null)rows.add(variant);
            }
        }
        return List.copyOf(rows);
    }
}
