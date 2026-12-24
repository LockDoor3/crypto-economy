package com.sss.cryptoeconomy.realty;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;

/** Private owner-chat summary at the transition into waiting; no extra transactions. */
final class RealtyMissingNotice {
    private static final int ROWS_PER_MESSAGE=8;
    private RealtyMissingNotice() {}

    static List<Component> messages(List<RealtyBuild.MissingMaterial> rows) {
        var result=new ArrayList<Component>(stockMessages(rows.stream().filter(row->!row.needsStudy()&&row.count()>0).toList()));
        var study=rows.stream().filter(r->r.needsStudy()&&r.count()>0).toList();
        for(int i=0;i<study.size();i+=ROWS_PER_MESSAGE){
            var names=Component.empty();for(int j=i;j<Math.min(study.size(),i+ROWS_PER_MESSAGE);j++){
                if(j>i)names.append(", ");var row=study.get(j);names.append(new net.minecraft.world.item.ItemStack(row.item()).getHoverName()).append(" ×"+row.count());
            }
            result.add(Component.translatableWithFallback("crypto_economy.realty.owner_needs_study","Study in the shop: %s.",names));
        }
        return List.copyOf(result);
    }

    private static List<Component> stockMessages(List<RealtyBuild.MissingMaterial> missing){
        if(missing.isEmpty())return List.of();
        if(missing.size()==1){
            var row=missing.get(0);
            return List.of(Component.translatableWithFallback("crypto_economy.realty.owner_waiting_material",
                    "Missing material: %s ×%s. Refill the reserve.",new net.minecraft.world.item.ItemStack(row.item()).getHoverName(),row.count()));
        }
        var result=new ArrayList<Component>();
        for(int start=0;start<missing.size();start+=ROWS_PER_MESSAGE) {
            var list=Component.empty();
            for(int i=start;i<Math.min(missing.size(),start+ROWS_PER_MESSAGE);i++){
                if(i>start) list.append(", ");
                var row=missing.get(i);
                list.append(new net.minecraft.world.item.ItemStack(row.item()).getHoverName()).append(" ×"+row.count());
            }
            result.add(Component.translatableWithFallback("crypto_economy.realty.owner_waiting_materials",
                    "Missing materials: %s. Refill the reserve.",list));
        }
        return List.copyOf(result);
    }
}
