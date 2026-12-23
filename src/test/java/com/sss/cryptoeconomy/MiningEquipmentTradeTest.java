package com.sss.cryptoeconomy;

import com.electronwill.nightconfig.core.CommentedConfig;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.*;
import net.minecraftforge.registries.*;

/** Actual Forge config, registry items, quotes, normal/advanced handlers and pre-existing batch: no world or wallet. */
public final class MiningEquipmentTradeTest {
    private static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);}
    private static Item item(String key,ForgeRegistry<Item> reg){
        Item item=new Item(new Item.Properties());reg.register(new ResourceLocation(key),item);return item;
    }
    public static void main(String[] args)throws Exception{
        SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var reg=(ForgeRegistry<Item>)ForgeRegistries.ITEMS;
        reg.unfreeze();((MappedRegistry<Item>)BuiltInRegistries.ITEM).unfreeze();
        var owned=new ArrayList<Item>();
        for(String path:List.of("basic_mining_rig","server_mining_rig","asic_rock","rtx_2060_super","rtx_3060_ti","rtx_3090_ti",
                "rtx_4090","rtx_5090","cmp_170hx","gpu_module_170hx","configuration_card","upgrade_energy","upgrade_speed","upgrade_muffling"))
            owned.add(item("crypto_economy:"+path,reg));
        var unrelated=new ArrayList<Item>();
        for(String key:List.of("crypto_economy:laptop_processor","crypto_economy:processed_silicon","other:cmp_170hx",
                "crypto_economy:future_unrelated"))unrelated.add(item(key,reg));
        unrelated.add(Items.STONE);
        var bind=RegistryObject.class.getDeclaredField("value");bind.setAccessible(true);
        bind.set(CryptoEconomy.LAPTOP,item("crypto_economy:laptop",reg));
        bind.set(CryptoEconomy.MARKET_ITEM,item("crypto_economy:market_interface",reg));
        LaptopCatalog.contributeConfig();MiningPayoutSettings.contributeConfig();
        var spec=UnifiedConfig.serverBuilder().build();var memory=CommentedConfig.inMemory();spec.correct(memory);
        var prices=new ArrayList<String>();var all=new ArrayList<>(owned);all.addAll(unrelated);
        var offers=new HashMap<Item,LaptopCatalog.Offer>();
        var cents=BigInteger.valueOf(500);var ten=cents.multiply(BigInteger.TEN);
        for(Item i:all){prices.add(reg.getKey(i)+"|1|500");offers.put(i,new LaptopCatalog.Offer(new ItemStack(i),cents));}
        memory.set("offers",List.copyOf(prices));spec.setConfig(memory);
        var active=UnifiedConfig.class.getDeclaredField("serverSpec");active.setAccessible(true);active.set(null,spec);
        var tableClass=Class.forName("com.sss.cryptoeconomy.ShopMaterialPrice$PriceTable");
        var ctor=tableClass.getDeclaredConstructor(long.class,Map.class);ctor.setAccessible(true);
        var cache=ShopMaterialPrice.class.getDeclaredField("TABLES");cache.setAccessible(true);
        @SuppressWarnings("unchecked") var tables=(Map<MinecraftServer,Object>)cache.get(null);
        tables.put(null,ctor.newInstance(ShopMaterialPrice.revision(),Map.copyOf(offers)));
        var quotedBeforeToggle=ShopMaterialPrice.realtyBatch(null);
        for(boolean enabled:new boolean[]{true,false,true}){
            MiningPayoutSettings.save(BigDecimal.ONE,enabled,()->{});
            for(Item i:all){
                var stack=new ItemStack(i,1);boolean allowed=enabled||unrelated.contains(i);
                check(MiningEquipmentTrade.blocked(stack)!=allowed,"unexpected equipment classification "+reg.getKey(i));
                var buy=LaptopCatalog.shopOffer(null,stack);var sale=LaptopCatalog.saleOffer(null,stack);
                check(allowed==(buy!=null)&&allowed==(sale!=null),"direct shop buy/sale at current switch");
                check(allowed==LaptopCatalog.samePurchasedOffer(offers.get(i),buy),"authorization for a stale open offer");
                if(buy!=null)check(cents.equals(sale.cents())&&cents.equals(buy.cents()),"base price changed");
                var construction=ShopMaterialPrice.realtyCents(null,i,10);
                check(Objects.equals(allowed?ten:null,construction),"current build estimate");
                check(Objects.equals(allowed?ten:null,quotedBeforeToggle.apply(i,10)),"retained estimate must respect live switch");
                for(boolean advanced:new boolean[]{false,true}){
                    var handler=MarketInterfaceMenu.clientSaleItems(advanced);
                    for(int lane=0;lane<MarketSlotLayout.lanes(advanced);lane++){
                        int slot=MarketSlotLayout.input(lane);
                        check(handler.isItemValid(slot,stack)==allowed,"lane permission");
                        check(handler.insertItem(slot,stack.copy(),true).isEmpty()==allowed&&handler.getStackInSlot(slot).isEmpty(),"dry run");
                        check(handler.insertItem(slot,stack.copy(),false).isEmpty()==allowed,"actual input");
                    }
                }
            }
        }
        check(prices.equals(memory.get("offers")),"authored prices changed");
        System.out.println("14 mining-only items + 5 controls: enabled/disabled/re-enabled, stale quotes, direct and cached Realty and 10 market lanes passed.");
    }
}
