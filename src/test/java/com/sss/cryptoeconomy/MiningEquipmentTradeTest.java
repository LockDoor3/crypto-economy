package com.sss.cryptoeconomy;

import com.electronwill.nightconfig.core.CommentedConfig;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.*;
import net.minecraft.core.Registry;

/** Actual Forge config, registry items, quotes, normal/advanced handlers and pre-existing batch: no world or wallet. */
public final class MiningEquipmentTradeTest {
    private static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);}
    private static Item item(String key,MappedRegistry<Item> reg){
        Item item=reg.getValue(Identifier.parse(key));
        check(item!=null&&item!=Items.AIR,"actual registry item "+key);return item;
    }
    public static void main(String[] args)throws Exception{
        PortVanillaFixtures.ensureBootstrapped();
        var reg=(MappedRegistry<Item>)BuiltInRegistries.ITEM;
        reg.unfreeze(false);
        var owned=new ArrayList<Item>();
        for(String path:List.of("basic_mining_rig","server_mining_rig","asic_rock","rtx_2060_super","rtx_3060_ti","rtx_3090_ti",
                "rtx_4090","rtx_5090","cmp_170hx","gpu_module_170hx","configuration_card","upgrade_energy","upgrade_speed","upgrade_muffling"))
            owned.add(item("crypto_economy:"+path,reg));
        // Cover every actual mining-module registration, not just a hard-coded sample.
        var registeredMining=new HashSet<Item>();
        com.sss.mining.Mining.appendCreativeItems((stack,visibility)->registeredMining.add(stack.getItem()));
        check(registeredMining.equals(new HashSet<>(owned)),"every registered mining-only item is classified");
        var unrelated=new ArrayList<Item>();
        for(String key:List.of("crypto_economy:laptop_processor","crypto_economy:processed_silicon","minecraft:iron_ingot",
                "minecraft:dirt"))unrelated.add(item(key,reg));
        unrelated.add(Items.STONE);
        item("crypto_economy:laptop",reg);
        item("crypto_economy:market_interface",reg);
        check(!MiningEquipmentTrade.equipment(Identifier.parse("other:cmp_170hx"))&&!MiningEquipmentTrade.equipment(Identifier.parse("crypto_economy:future_unrelated")),"namespace and unknown ID classification");
        check(UnifiedConfig.serverSpec()!=null&&UnifiedConfig.serverSpec().isLoaded(),"actual mod config loaded");
        var rowsField=LaptopCatalog.class.getDeclaredField("ROWS");rowsField.setAccessible(true);
        @SuppressWarnings("unchecked") var rows=(net.neoforged.neoforge.common.ModConfigSpec.ConfigValue<List<? extends String>>)rowsField.get(null);
        var original=List.copyOf(rows.get());
        var previousRate=MiningPayoutSettings.multiplier();boolean previousEnabled=MiningPayoutSettings.enabled();
        var prices=new ArrayList<String>();var all=new ArrayList<>(owned);all.addAll(unrelated);
        var offers=new HashMap<Item,LaptopCatalog.Offer>();
        var cents=BigInteger.valueOf(500);var ten=cents.multiply(BigInteger.TEN);
        for(Item i:all){prices.add(reg.getKey(i)+"|1|500");offers.put(i,new LaptopCatalog.Offer(new ItemStack(i),cents));}
        rows.set(List.copyOf(prices));
        var tableClass=Class.forName("com.sss.cryptoeconomy.ShopMaterialPrice$PriceTable");
        var ctor=tableClass.getDeclaredConstructor(long.class,Map.class);ctor.setAccessible(true);
        var cache=ShopMaterialPrice.class.getDeclaredField("TABLES");cache.setAccessible(true);
        @SuppressWarnings("unchecked") var tables=(Map<MinecraftServer,Object>)cache.get(null);
        var previousTable=tables.put(null,ctor.newInstance(ShopMaterialPrice.revision(),Map.copyOf(offers)));
        try{
        var quotedBeforeToggle=ShopMaterialPrice.realtyBatch(null);
        for(boolean enabled:new boolean[]{true,false,true}){
            MiningPayoutSettings.save(BigDecimal.ONE,enabled,()->{});
            for(Item i:all){
                var stack=new ItemStack(i,1);boolean allowed=enabled||unrelated.contains(i);
                check(MiningEquipmentTrade.blocked(stack)!=allowed,"unexpected equipment classification "+reg.getKey(i));
                check(MiningEquipmentTrade.blocked(stack,enabled)!=allowed,"server-synchronized shop visibility");
                check(MiningEquipmentTrade.blocked(stack,true)==false,"enabled client visibility does not inherit stale local spec");
                check(MiningEquipmentTrade.blocked(stack,false)==owned.contains(i),"disabled client visibility does not inherit stale local spec");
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
        check(prices.equals(rows.get()),"authored prices changed");
        }finally{
            rows.set(original);MiningPayoutSettings.save(previousRate,previousEnabled,()->{});
            if(previousTable==null)tables.remove(null);else tables.put(null,previousTable);
            ShopMaterialPrice.pricesChanged();
        }
        System.out.println("14 mining-only items + 5 controls: enabled/disabled/re-enabled, stale quotes, direct and cached Realty and 10 market lanes passed.");
    }
}
