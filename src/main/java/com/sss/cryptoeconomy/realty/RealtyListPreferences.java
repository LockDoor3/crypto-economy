package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.UnifiedConfig;
import net.minecraftforge.common.ForgeConfigSpec;

/** Local display settings only: never persist an order, schematic, hidden blocks or an action. */
public final class RealtyListPreferences {
    enum Sort { NAME, TOTAL, MISSING, AVAILABLE, PRICE }
    enum Study { ALL, LEARNED, UNLEARNED }
    record View(Sort sort, boolean ascending, Study study) {}
    private static RealtyListPreferences local;
    private final ForgeConfigSpec.EnumValue<Sort> planSort, orderSort;
    private final ForgeConfigSpec.BooleanValue planAscending, orderAscending;
    private final ForgeConfigSpec.EnumValue<Study> study;
    private final Runnable save;

    RealtyListPreferences(ForgeConfigSpec.Builder builder, Runnable save) {
        this.save = save;
        builder.push("realtyMaterialView");
        planSort = builder.defineEnum("planSort", Sort.NAME);
        planAscending = builder.define("planAscending", true);
        study = builder.defineEnum("studyFilter", Study.ALL);
        orderSort = builder.defineEnum("orderSort", Sort.PRICE);
        orderAscending = builder.define("orderAscending", false);
        builder.pop();
    }

    public static void register(ForgeConfigSpec.Builder builder) {
        local = new RealtyListPreferences(builder, () -> UnifiedConfig.clientSpec().save());
    }

    static RealtyListPreferences local() { return local; }

    View read(boolean order) {
        return order ? new View(orderSort.get(), orderAscending.get(), Study.ALL)
                : new View(planSort.get(), planAscending.get(), study.get());
    }

    void setSort(boolean order, Sort key, boolean ascending) {
        var sort = order ? orderSort : planSort;
        var direction = order ? orderAscending : planAscending;
        if (sort.get() == key && direction.get() == ascending) return;
        sort.set(key);
        direction.set(ascending);
        save.run();
    }

    void setStudy(Study filter) {
        if (study.get() == filter) return;
        study.set(filter);
        save.run();
    }
}
