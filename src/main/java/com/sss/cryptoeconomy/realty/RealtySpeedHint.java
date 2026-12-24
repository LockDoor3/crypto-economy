package com.sss.cryptoeconomy.realty;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import com.sss.cryptoeconomy.client.EconomyStyle;

/** All hover lines use a single server snapshot; no hover requests or terrain reads. */
final class RealtySpeedHint {
    private static net.minecraft.network.chat.MutableComponent t(String key,Object... values){return Component.translatable("crypto_economy.realty.speed_hint_"+key,values);}
    static List<Component> lines(RealtySpeed mode,RealtySpeedSnapshot snapshot,long received,boolean order){
        var palette=EconomyStyle.theme();var result=new ArrayList<Component>(6);
        if(snapshot!=null&&(received<=0||System.nanoTime()-received>RealtySpeedSnapshot.MAX_AGE_NANOS))snapshot=null;
        Component eta=snapshot==null?Component.literal("\u2014"):RealtyOrdersScreen.timeValue(RealtyBuildPace.previewSeconds(snapshot.operations(),mode)*1000L,true);
        result.add(t("eta",eta).withStyle(s->s.withColor(palette.light()?0x6935ae:0xc9a2ff)));
        result.add(t("blocks",snapshot==null?"\u2014":Integer.toString(snapshot.operations())));
        if(snapshot!=null&&snapshot.solids()!=snapshot.operations())result.add(t("placements",snapshot.solids()));
        result.add(t("rate",mode==RealtySpeed.INSTANT?Component.translatable("crypto_economy.realty.speed_card_immediate"):Component.translatable("crypto_economy.realty.speed_card_rate",mode.blocksPerSecond())));
        var option=snapshot==null?RealtySpeedSnapshot.UNAVAILABLE:snapshot.option(mode);
        int color=option.affordability()==RealtySpeedSnapshot.ENOUGH?palette.positive():option.affordability()==RealtySpeedSnapshot.INSUFFICIENT?palette.negative():palette.muted();
        result.add(t(order?"remaining":"total",option.total()<0?"\u2014":money(option.total())).withStyle(s->s.withColor(color&0xffffff)));
        if(order&&option.total()>=0)result.add(t(option.delta()<0?"refund":option.delta()>0?"extra":"no_delta",money(Math.abs(option.delta()))).withStyle(s->s.withColor(color&0xffffff)));
        if(snapshot==null||option.total()<0||option.affordability()==RealtySpeedSnapshot.UNKNOWN)result.add(t("unknown"));
        if(mode==RealtySpeed.INSTANT)result.add(Component.translatable("crypto_economy.realty.speed_instant_safety"));
        return List.copyOf(result);
    }
    private static String money(long cents){return BigDecimal.valueOf(cents,2).stripTrailingZeros().toPlainString()+" USDT";}
}
