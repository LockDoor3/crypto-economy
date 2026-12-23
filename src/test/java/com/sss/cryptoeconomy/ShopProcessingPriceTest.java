package com.sss.cryptoeconomy;

import java.math.BigInteger;
import java.util.List;

public final class ShopProcessingPriceTest {
    public static void main(String[] args) {
        check("smelting", true, false, 8, 1, 10);
        check("blasting", false, true, 8, 2, 6);
        check("stonecutting", false, false, 8, 2, 4);
        check("crafting", false, false, 8, 1, 8);
        check("round down", false, false, 15, 2, 7);
        check("sub-cent output has no unit price", false, false, 1, 4, 0);
        check("charcoal plus eight cobblestone yields forty unpriced outputs", false, false, 18+8, 40, 0);
        check("one cent per unit is still eligible", false, false, 40, 40, 1);
        check("above one cent rounds down", false, false, 41, 40, 1);
        checkSubCentCatalogue();
        check("no free price from zero", false, false, 0, 4, 0);
        check("campfire", false, false, 8, 1, 8);
        check("smoking", false, false, 8, 1, 8);
        checkSmithingSlots();
        System.out.println("Smelting, stonecutting, smithing ingredient and rounding checks passed.");
    }
    private static void checkSubCentCatalogue(){
        var inputs=RecipePrices.Fraction.whole(BigInteger.valueOf(18+8));
        var each=RecipePrices.outputPrice(inputs,40,0);
        if(!each.equals(inputs.per(40)) || !each.scale(40,1).equals(inputs))
            throw new AssertionError("The exact recipe input value must remain available to dependent recipes");
        if(ShopPriceLimits.valid(each.cents()))
            throw new AssertionError("A sub-cent output must not become an offer or study target");
        if(!ShopPriceLimits.valid(RecipePrices.outputPrice(inputs,26,0).cents()))
            throw new AssertionError("An exact one-cent output must stay eligible");
    }

    private static void checkSmithingSlots(){
        var slots=RecipePrices.smithingSlots(List.of("other","template","base","addition","anotherBase"),
                "template"::equals,key->key.equals("base")||key.equals("anotherBase"),"addition"::equals);
        if(!slots.equals(List.of(List.of("template"),List.of("base","anotherBase"),List.of("addition"))))
            throw new AssertionError("Smithing must price the template, base and addition separately");
        if(!RecipePrices.smithingSlots(List.of("template","base"),
                "template"::equals,"base"::equals,"addition"::equals).isEmpty())
            throw new AssertionError("A missing smithing slot cannot yield a price");
        check("smithing total with no smelting surcharge",false,false,10+20+30,1,60);
    }

    private static void check(String type, boolean smelting, boolean blasting, long inputs, int count, long expected) {
        var actual=RecipePrices.outputPrice(RecipePrices.Fraction.whole(BigInteger.valueOf(inputs)),count,RecipePrices.processingCents(smelting,blasting)).cents();
        if(!actual.equals(BigInteger.valueOf(expected)))throw new AssertionError(type+": "+actual+" != "+expected);
    }
}
