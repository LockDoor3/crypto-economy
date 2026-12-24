package com.sss.cryptoeconomy.realty;

import net.minecraft.resources.Identifier;

/** Unknown schematic identifiers are informational only; input cannot restore or purchase them. */
public final class RealtyUnknownMaterialWiringTest {
    public static void main(String[] args){
        var block=Identifier.parse("minecraft:retired_block");
        for(var part:RealtyPlacementData.MaterialPart.values()){
            var key=new RealtyPlacementData.MaterialRowKey(block,part);
            if(RealtyMaterialsScreen.selectableMaterial(key)!=(part!=RealtyPlacementData.MaterialPart.UNKNOWN))throw new AssertionError(part);
        }
        if(RealtyMaterialsScreen.selectableMaterial(null))throw new AssertionError("null key");
        System.out.println("PASS: unknown material rows remain informational and non-interactive.");
    }
}
