package com.sss.cryptoeconomy;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Optional overlays such as JEI use the same Forge stack tooltips as the vanilla inventory. */
@Mod.EventBusSubscriber(modid=CryptoEconomy.ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.FORGE)
public final class LaptopPriceTooltips {
    private static final String LABEL="crypto_economy.shop.tooltip_price_label";
    private static final String PRICE="crypto_economy.shop.tooltip_price";
    private static final String BUNDLE="crypto_economy.shop.tooltip_price_bundle";
    private static final String UNPRICED="crypto_economy.shop.tooltip_no_price";
    private record IndexedOffer(int id,LaptopCatalog.Offer offer){}
    private static final Map<LaptopMenu,Map<FireworkPrices.Key,IndexedOffer>> INDEXES=new WeakHashMap<>();

    private static final String STACK_PRICE="crypto_economy.shop.tooltip_stack_price";
    private record DisplayPrice(LaptopCatalog.Offer offer,boolean studied){}
    private static final Map<FireworkPrices.Key,DisplayPrice> outside=new java.util.HashMap<>();
    private static Object connection;
    private static LaptopMenu lastShop;
    private static int lastLearned=-1, nextChunk;
    private static boolean requested;
    private static java.util.UUID snapshotToken;

    private LaptopPriceTooltips(){}

    private static LaptopMenu currentShop(Minecraft client){
        // The launcher shares LaptopMenu and its empty offer list is "ready";
        // it must neither replace the outside snapshot nor shadow it during hover.
        return client.player.containerMenu instanceof LaptopMenu menu&&menu.shop?menu:null;
    }

    @SubscribeEvent
    public static void onClientTick(net.minecraftforge.event.TickEvent.ClientTickEvent event){
        if(event.phase!=net.minecraftforge.event.TickEvent.Phase.END)return;
        var client=Minecraft.getInstance();
        if(connection!=client.getConnection()){
            connection=client.getConnection();
            outside.clear();
            lastShop=null;
            lastLearned=-1;
            requested=false;
            snapshotToken=null;
        }
        if(client.player==null||connection==null)return;
        var menu=currentShop(client);
        if(menu!=null&&menu.offersReady()){
            int learned=menu.learnedCount();
            if(lastShop!=menu||lastLearned!=learned){
                outside.clear();
                var offers=menu.offers();
                for(int i=0;i<offers.size();i++){
                    var offer=offers.get(i);
                    outside.put(FireworkPrices.key(offer.stack()),new DisplayPrice(offer,menu.isPriceOfferStudied(i)));
                }
                lastShop=menu;
                lastLearned=learned;
                snapshotToken=null;
            }
        }
        if(!requested&&lastShop==null&&(CryptoEconomy.OUTSIDE_PRICES.get()||LaptopClientSettings.jadePricesEnabled())){
            requested=true;
            ShopWire.requestPrices();
        }
    }

    static void acceptPrices(java.util.UUID token,int start,List<LaptopCatalog.Offer> offers,long mask){
        if(connection!=Minecraft.getInstance().getConnection()||lastShop!=null)return;
        if(start==0){outside.clear();nextChunk=0;snapshotToken=token;}
        if(!token.equals(snapshotToken)||start!=nextChunk)return;
        for(int i=0;i<offers.size();i++){
            var offer=offers.get(i);
            outside.put(FireworkPrices.key(offer.stack()),new DisplayPrice(offer,(mask&(1L<<i))!=0L));
        }
        nextChunk+=offers.size();
    }

    @SubscribeEvent
    public static void onTagsUpdated(net.minecraftforge.event.TagsUpdatedEvent event){
        if(event.getUpdateCause()!=net.minecraftforge.event.TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED)return;
        Minecraft.getInstance().execute(LaptopPriceTooltips::invalidatePriceSnapshot);
    }

    static void invalidatePriceSnapshot(){
        outside.clear();
        lastShop=null;
        lastLearned=-1;
        requested=false;
        snapshotToken=null;
        nextChunk=0;
    }

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event){
        Minecraft client=Minecraft.getInstance();
        if(!client.isSameThread()||client.screen==null||client.player==null)return;
        LaptopMenu menu=currentShop(client);
        boolean inShop=menu!=null;
        if(!inShop&&!CryptoEconomy.OUTSIDE_PRICES.get())return;
        if(event.getEntity()!=null&&event.getEntity()!=client.player)return;
        ItemStack item=event.getItemStack();
        if(item.isEmpty())return;
        List<Component> lines=event.getToolTip();
        for(Component line:lines){
            if(line.getContents() instanceof TranslatableContents contents){
                String key=contents.getKey();
                if(PRICE.equals(key)||BUNDLE.equals(key)||UNPRICED.equals(key))return;
            }
        }
        if(menu==null?MiningEquipmentTrade.blocked(item):MiningEquipmentTrade.blocked(item,menu.miningEquipmentEnabled())){
            lines.add(Component.translatable("crypto_economy.shop.mining_disabled").withStyle(ChatFormatting.GRAY));
            return;
        }
        DisplayPrice shown=null;
        boolean prerequisiteMissing=false;
        if(menu!=null&&menu.offersReady()){
            var indexed=INDEXES.computeIfAbsent(menu,LaptopPriceTooltips::index).get(FireworkPrices.key(item));
            if(indexed!=null){
                shown=new DisplayPrice(indexed.offer(),menu.isPriceOfferStudied(indexed.id()));
                prerequisiteMissing=!shown.studied()&&!menu.missingStudyPrerequisite(indexed.id()).isEmpty();
            }
        }else if(!inShop&&connection==client.getConnection()){
            shown=outside.get(FireworkPrices.key(item));
            if(shown!=null&&!shown.studied()){
                Item prerequisite=LaptopMenu.studyPrerequisiteItem(item);
                var state=prerequisite==null?null:outside.get(FireworkPrices.key(new ItemStack(prerequisite)));
                prerequisiteMissing=prerequisite!=null&&(state==null||!state.studied());
            }
        }
        boolean variant=shown!=null&&!ItemStack.isSameItemSameTags(item,shown.offer().stack());
        if(shown!=null&&ShopSaleEligibility.damaged(item)){
            lines.add(Component.translatable("crypto_economy.shop.damaged_not_for_sale").withStyle(ChatFormatting.GRAY));
            return;
        }
        if(shown==null||(variant&&inShop&&!ShopSaleEligibility.matches(item,shown.offer().stack()))){
            if(inShop&&menu.offersReady())lines.add(Component.translatable(UNPRICED).withStyle(ChatFormatting.GRAY));
            return;
        }
        var offer=shown.offer();
        lines.add(price(offer,shown.studied(),prerequisiteMissing,variant).copy().withStyle(ChatFormatting.GRAY));
        if(item.getCount()>1){
            BigDecimal numerator=new BigDecimal(offer.cents(),2).multiply(BigDecimal.valueOf(item.getCount()));
            BigDecimal denominator=BigDecimal.valueOf(offer.stack().getCount());
            String total;
            try{
                BigDecimal exact=numerator.divide(denominator).stripTrailingZeros();
                total=ShopPriceDisplay.dollars(exact);
            }catch(ArithmeticException repeatingDecimal){
                total="\u2248"+ShopPriceDisplay.dollars(numerator.divide(denominator,8,java.math.RoundingMode.HALF_UP).stripTrailingZeros());
            }
            lines.add(Component.translatable(STACK_PRICE,
                    Component.literal(total).withStyle(ChatFormatting.GRAY)).withStyle(ChatFormatting.GOLD));
        }
    }

    /** Uses only the already-synchronized shop price and research status for this local viewer.
     * Jade can be installed client-only; no Jade server provider or hover packet is needed.
     */
    static Component jadeBlockPrice(ItemStack item,net.minecraft.world.entity.player.Player viewer){
        var client=Minecraft.getInstance();
        if(!client.isSameThread()||client.player==null||viewer!=client.player
                ||connection==null||connection!=client.getConnection()
                ||!LaptopClientSettings.jadePricesEnabled()||item==null||item.isEmpty()
                ||MiningEquipmentTrade.blocked(item)||ShopSaleEligibility.damaged(item))return null;
        var shown=outside.get(FireworkPrices.key(item));
        if(shown==null)return null;
        boolean variant=!ItemStack.isSameItemSameTags(item,shown.offer().stack());
        // The HUD is a quote, not a sale operation: meaningful variants retain the base-value label.
        return price(shown.offer(),shown.studied(),false,variant).copy().withStyle(ChatFormatting.GRAY);
    }

    private static Map<FireworkPrices.Key,IndexedOffer> index(LaptopMenu menu){
        Map<FireworkPrices.Key,IndexedOffer> result=new java.util.HashMap<>();
        var offers=menu.offers();
        for(int i=0;i<offers.size();i++){
            var offer=offers.get(i);
            result.put(FireworkPrices.key(offer.stack()),new IndexedOffer(i,offer));
        }
        return result;
    }

    private static Component price(LaptopCatalog.Offer offer,boolean studied,boolean prerequisiteMissing,boolean variant){
        Component label=(variant?Component.translatableWithFallback("crypto_economy.shop.tooltip_base_price_label","Base value"):
                Component.translatable(LABEL)).withStyle(ChatFormatting.GREEN);
        // Both glyphs are guaranteed by Minecraft 1.20.1's default bitmap font.
        Component status=Component.literal(studied?"\u2714":"\u2718")
                .withStyle(studied?ChatFormatting.GREEN:prerequisiteMissing?ChatFormatting.GOLD:ChatFormatting.RED);
        BigDecimal total=new BigDecimal(offer.cents(),2);
        int count=offer.stack().getCount();
        try{
            BigDecimal each=total.divide(BigDecimal.valueOf(count)).stripTrailingZeros();
            String amount=ShopPriceDisplay.dollars(each);
            return Component.translatable(PRICE,label,amount,status);
        }catch(ArithmeticException repeatingDecimal){
            // Preserve the actual server price instead of rounding a pack's fractional-cent value.
            return Component.translatable(BUNDLE,label,ShopPriceDisplay.dollars(total),count,status);
        }
    }
}
