package com.sss.cryptoeconomy;

import java.math.BigInteger;
import net.minecraft.world.item.ItemStack;

/** Same study amount for the screen, server-side consumption and payment quote. */
final class ShopResearchCost {
    static final int NUGGET_REQUIRED=9*64;
    private static final int SINGLE_STACK_SURCHARGE_UNITS=4;
    private ShopResearchCost(){}
    static int required(ItemStack item){return required(item,false);}
    static int required(ItemStack item,boolean perk){
        var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item.getItem());
        int maximum=id!=null&&CryptoEconomy.ID.equals(id.getNamespace())&&switch(id.getPath()){
            case "laptop","configuration_card"->true;
            default->false;
        }?1:item.getMaxStackSize();
        boolean nugget=item.typeHolder().tags().anyMatch(tag->isNuggetTag(tag.location().getPath()));
        return perk&&!nugget&&maximum==64?16:required(maximum,nugget);
    }
    static int required(int maximum,boolean nugget){return nugget?NUGGET_REQUIRED:maximum;}
    /** Additional payment only; the items-only threshold is computed separately. */
    static int surchargeUnits(int actualStackSize,int ordinaryUnits){
        return surchargeUnits(actualStackSize,ordinaryUnits,false);
    }
    static int surchargeUnits(int actualStackSize,int ordinaryUnits,boolean perk){
        return actualStackSize==1?(perk?1:SINGLE_STACK_SURCHARGE_UNITS):ordinaryUnits;
    }
    static boolean isNuggetTag(String path){
        return path.equals("nugget")||path.equals("nuggets")||path.startsWith("nuggets/")||path.startsWith("nugget/");
    }
    static BigInteger price(BigInteger bundlePrice,int bundle,int quantity){
        if(bundlePrice.signum()<=0||bundle<1||quantity<1)return BigInteger.ZERO;
        var divided=bundlePrice.multiply(BigInteger.valueOf(quantity)).divideAndRemainder(BigInteger.valueOf(bundle));
        return divided[1].signum()==0?divided[0]:BigInteger.ZERO;
    }
}
