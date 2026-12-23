package com.sss.cryptoeconomy;

import java.math.BigInteger;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.config.ModConfigEvent;

/** Server-side access to exact, whole-cent material prices without opening a shop menu. */
@net.neoforged.fml.common.EventBusSubscriber(modid = CryptoEconomy.ID, bus = net.neoforged.fml.common.EventBusSubscriber.Bus.MOD)
public final class ShopMaterialPrice {
    private static final AtomicLong REVISION = new AtomicLong();
    private static final java.util.Map<MinecraftServer,PriceTable> TABLES=new java.util.WeakHashMap<>();
    private record PriceTable(long revision,java.util.Map<Item,LaptopCatalog.Offer> offers) {}
    private ShopMaterialPrice() {}

    /** Cheap invalidation for the local catalogue's hovered-card estimate. */
    public static long revision() { return REVISION.get(); }

    static void pricesChanged() { REVISION.incrementAndGet(); }

    @SubscribeEvent
    public static void onConfigReload(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == UnifiedConfig.serverSpec()) pricesChanged();
    }

    /** One immutable lookup per server/price revision for bounded catalog batches. */
    public static java.util.function.BiFunction<Item,Integer,BigInteger> batch(MinecraftServer server){
        return batch(server,false);
    }

    public static java.util.function.BiFunction<Item,Integer,BigInteger> realtyBatch(MinecraftServer server){
        return batch(server,true);
    }

    private static synchronized java.util.function.BiFunction<Item,Integer,BigInteger> batch(MinecraftServer server, boolean realty){
        long revision=revision();
        var table=TABLES.get(server);
        if(table==null||table.revision()!=revision){
            var offers=new java.util.HashMap<Item,LaptopCatalog.Offer>();
            for(var offer:LaptopCatalog.snapshot(server)){
                Item item=offer.stack().getItem();
                if(item!=CryptoEconomy.LAPTOP.get()&&item!=CryptoEconomy.MARKET_ITEM.get()
                        &&ItemStack.isSameItemSameComponents(new ItemStack(item),offer.stack()))offers.put(item,offer);
            }
            table=new PriceTable(revision,java.util.Map.copyOf(offers));
            TABLES.put(server,table);
        }
        var stable=table.offers();
        // Do not capture availability: an open estimate or a batch in flight may outlive a settings change.
        return (item,amount)->MiningEquipmentTrade.blocked(item)?null:
                realty?realtyCost(stable.get(item),amount):cost(stable.get(item),amount);
    }

    /** Returns null if the material has no offer or the requested amount cannot be priced exactly. */
    public static BigInteger cents(MinecraftServer server, Item item, int amount) {
        if (amount < 1) return null;
        var offer = LaptopCatalog.marketOffer(server, new ItemStack(item));
        return cost(offer,amount);
    }

    /** Construction buys exact block quantities, so price a fractional cent conservatively once per quoted material. */
    public static BigInteger realtyCents(MinecraftServer server, Item item, int amount) {
        return amount<1?null:realtyCost(LaptopCatalog.marketOffer(server, new ItemStack(item)),amount);
    }

    private static BigInteger realtyCost(LaptopCatalog.Offer offer,int amount) {
        return offer==null?null:prorateRealty(offer.cents(),offer.stack().getCount(),amount);
    }

    static BigInteger prorateRealty(BigInteger cents,int bundle,int amount) {
        if(cents.signum()<=0||bundle<1||amount<1)return null;
        var result=cents.multiply(BigInteger.valueOf(amount)).divideAndRemainder(BigInteger.valueOf(bundle));
        return result[1].signum()==0?result[0]:result[0].add(BigInteger.ONE);
    }

    private static BigInteger cost(LaptopCatalog.Offer offer,int amount){
        if (offer == null||amount<1) return null;
        var cost = ShopResearchCost.price(offer.cents(), offer.stack().getCount(), amount);
        return cost.signum() > 0 ? cost : null;
    }
}
