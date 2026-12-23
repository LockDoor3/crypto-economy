package com.sss.cryptoeconomy.client;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import net.minecraft.network.chat.Component;
import com.sss.cryptoexchange.economy.MarketAsset;

public final class MiningValueTooltip {
    private MiningValueTooltip() {}
    public static BigDecimal number(String raw){
        if(raw==null||raw.length()>80)return null;
        try{return new BigDecimal(raw);}catch(NumberFormatException ignored){return null;}
    }
    public static MarketAsset asset(String symbol){
        if(symbol==null)return null;
        try{return MarketAsset.valueOf(symbol);}catch(IllegalArgumentException ignored){return null;}
    }
    public static List<Component> lines(String symbol,BigDecimal quantity,BigDecimal price){
        var asset=asset(symbol);
        String coin=asset==null?java.util.Objects.toString(symbol,"-"):
                asset.displayName().equals(symbol)?symbol:asset.displayName()+" ("+symbol+")";
        String count=quantity==null?"-":com.sss.cryptoexchange.client.CompactAmounts.groupedText(quantity.stripTrailingZeros().toPlainString());
        String value="-";
        if(quantity!=null&&quantity.signum()==0)value="0.00 USDT";
        else if(quantity!=null&&price!=null&&price.signum()>0){
            BigDecimal precise=quantity.multiply(price);
            BigDecimal rounded=precise.setScale(2,RoundingMode.HALF_UP);
            value=(rounded.signum()==0&&precise.signum()>0?"< 0.01":com.sss.cryptoexchange.client.CompactAmounts.moneyFull(rounded))+" USDT";
        }
        return List.of(line("tooltip_coin","Currency: %s",coin),line("tooltip_amount","Amount: %s",count),
                line("tooltip_usdt","Value at current rate: %s",value));
    }
    private static Component line(String key,String fallback,String value){
        return Component.translatableWithFallback("crypto_economy.mining_payout."+key,fallback,value);
    }
}
