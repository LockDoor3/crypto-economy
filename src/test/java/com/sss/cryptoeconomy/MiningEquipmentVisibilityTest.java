package com.sss.cryptoeconomy;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.resources.ResourceLocation;

/** Native identifier policy with explicit server state; no world or graphics context. */
public final class MiningEquipmentVisibilityTest {
    private static void check(boolean ok,String label) {
        if(!ok)throw new AssertionError(label);
    }
    public static void main(String[] args) {
        var owned=List.of("basic_mining_rig","server_mining_rig","asic_rock","rtx_2060_super",
                "rtx_3060_ti","rtx_3090_ti","rtx_4090","rtx_5090","cmp_170hx",
                "gpu_module_170hx","configuration_card","upgrade_energy","upgrade_speed","upgrade_muffling");
        // Interleave unrelated offers to prove hidden rows never renumber the stable shop indices.
        var controls=List.of("crypto_economy:laptop","crypto_economy:laptop_processor",
                "crypto_economy:processed_silicon","crypto_economy:market_interface",
                "minecraft:iron_ingot","minecraft:stone","mekanism:upgrade_speed","other:server_mining_rig");
        var rows=new ArrayList<ResourceLocation>();
        for(int i=0;i<owned.size();i++){
            if(i<controls.size())rows.add(ResourceLocation.parse(controls.get(i)));
            rows.add(ResourceLocation.fromNamespaceAndPath("crypto_economy",owned.get(i)));
        }
        var stable=List.copyOf(rows);
        var all=IntStream.range(0,rows.size()).boxed().toList();
        var expected=all.stream().filter(id->controls.contains(rows.get(id).toString())).toList();
        for(boolean enabled:new boolean[]{true,false,true,false,true}){
            var visible=all.stream().filter(id->!MiningEquipmentTrade.blocked(rows.get(id),enabled)).toList();
            check(visible.equals(enabled?all:expected),"visibility at server toggle "+enabled);
            check(rows.equals(stable),"full offer list must remain unchanged");
            var catalogue=ShopResearch.achievementCatalog(17,100,enabled,java.util.stream.Stream.concat(rows.stream(),rows.stream()));
            var studied=java.util.Set.of("minecraft:stone","crypto_economy:rtx_4090","other:no_longer_offered");
            var facts=catalogue.stats(studied);
            check(facts.studied()==3&&facts.catalogSize()==visible.size()&&facts.catalogStudied()==(enabled?2:1),"deduplicated available achievements, permanent study count unchanged");
            check(catalogue.valid(17,100,enabled)&&!catalogue.valid(17,100,!enabled)&&!catalogue.valid(18,100,enabled)&&!catalogue.valid(17,301,enabled),"same-tick flag change invalidates progress catalogue");
            for(int id:visible)check(rows.get(id).equals(stable.get(id)),"original offer index preserved");
        }
        for(String path:List.of("rtx_2060_ti","rtx_4090_ti","rtx_5090_ti"))
            check(MiningEquipmentTrade.blocked(ResourceLocation.fromNamespaceAndPath("crypto_economy",path),false),"historical GPU alias");
        check(!MiningEquipmentTrade.blocked((ResourceLocation)null,false),"missing ID is not a mining item");
        System.out.println("MiningEquipmentVisibilityTest: all 14 registered mining IDs, 8 controls, 3 aliases, 5 live transitions and stable offer indices passed.");
    }
}
