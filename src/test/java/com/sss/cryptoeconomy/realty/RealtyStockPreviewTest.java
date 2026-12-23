package com.sss.cryptoeconomy.realty;

import java.util.List;

public final class RealtyStockPreviewTest {
    public static void main(String[] args) {
        check(row(60,52,64,true,null).inventoryReady(),"eligible supply covers the actual 52 missing units");
        check(row(60,52,52,true,null).inventoryReady(),"exact inventory quantity qualifies");
        check(!row(60,52,51,true,null).inventoryReady(),"one missing unit is orange");
        check(!row(60,-1,52,true,null).inventoryReady(),"unknown site shortage uses all 60 units");
        check(row(60,-1,60,true,null).inventoryReady(),"schematic total can be fully supplied");
        check(!row(60,52,64,false,null).inventoryReady(),"unsupported unpriced material never qualifies");
        check(!row(60,52,64,true,1L).inventoryReady(),"priced material retains price");
        var before=row(60,52,51,true,null);
        var after=before.withAvailable(64);
        check(!before.inventoryReady()&&after.inventoryReady()&&after.missing()==52&&after.total()==60,
                "inventory-only refresh updates the status without changing the quote");
        check(after.withAvailable(64)==after,"unchanged availability reuses the row");
        check(!after.withAvailable(0).inventoryReady(),"inventory removal also clears ready status");
        check(!after.withoutInventoryStock().inventoryReady(),"authoritative rejection cannot be green");
        System.out.println("Inventory status honors eligibility, required units and unknown-site fallback.");
    }

    private static RealtyPlacementData.MaterialRow row(int total,int missing,int available,boolean eligible,Long price) {
        return new RealtyPlacementData.MaterialRow(null,null,null,total,missing,available,price,false,false,
                List.of(),eligible,RealtyPlacementData.MaterialPart.STANDALONE,null,null,total/2,missing/2);
    }

    private static void check(boolean yes,String message) {
        if(!yes)throw new AssertionError(message);
    }
}
