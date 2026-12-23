package com.sss.cryptoeconomy;

import com.electronwill.nightconfig.core.Config;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import java.math.BigDecimal;
import net.minecraftforge.common.ForgeConfigSpec;

/** Per-world production multiplier; applies to newly generated work, never to existing credits. */
public final class MiningPayoutSettings {
    public static final BigDecimal DEFAULT=BigDecimal.ONE, MIN=new BigDecimal("0.1"), MAX=new BigDecimal("100");
    private static final ForgeConfigSpec.ConfigValue<Number> RATE=UnifiedConfig.serverBuilder()
            .comment("Multiplier for newly generated mining payouts (0.1 through 100, up to 6 decimal places).")
            .define(java.util.List.of("mining","payoutMultiplier"),(Number)1.0,raw->number(raw)!=null);
    private static final ForgeConfigSpec.BooleanValue ENABLED=UnifiedConfig.serverBuilder()
            .comment("Enable mining without deleting stored equipment, research or balances.")
            .define(java.util.List.of("mining","enabled"),true);
    private record Reading(double raw,BigDecimal value){}
    private static volatile Reading cached=new Reading(1.0,DEFAULT);
    private record Snapshot(boolean enabled, BigDecimal multiplier){}
    private static volatile Snapshot duringSave;
    private MiningPayoutSettings(){}
    static void contributeConfig(){}

    private static BigDecimal checked(BigDecimal value){
        if(value==null||value.compareTo(MIN)<0||value.compareTo(MAX)>0)return null;
        value=value.stripTrailingZeros();
        return value.scale()<=6?value:null;
    }
    private static BigDecimal number(Object raw){
        if(!(raw instanceof Number n)||!Double.isFinite(n.doubleValue()))return null;
        try{return checked(new BigDecimal(n.toString()));}catch(NumberFormatException bad){return null;}
    }
    public static BigDecimal parse(String input){
        return NumericInput.hasSuffix(input)?null:checked(NumericInput.parse(input,false));
    }
    public static boolean enabled(){
        var previous=duringSave;
        if(previous!=null)return previous.enabled();
        var spec=UnifiedConfig.serverSpec();
        return spec==null||!spec.isLoaded()||ENABLED.get();
    }
    public static BigDecimal multiplier(){
        var previous=duringSave;
        if(previous!=null)return previous.multiplier();
        var spec=UnifiedConfig.serverSpec();
        if(spec==null||!spec.isLoaded())return DEFAULT;
        Number n=RATE.get();
        var last=cached;
        if(last.raw==n.doubleValue())return last.value;
        BigDecimal result=number(n);
        if(result==null)return DEFAULT;
        cached=new Reading(n.doubleValue(),result);
        return result;
    }
    public static boolean templateEnabled(UnmodifiableConfig config){return !Boolean.FALSE.equals(config.get(ENABLED.getPath()));}
    public static void writeEnabled(Config config,boolean enabled){config.set(ENABLED.getPath(),enabled);}
    public static BigDecimal readTemplate(UnmodifiableConfig config){
        BigDecimal value=number(config.get(RATE.getPath()));
        return value==null?DEFAULT:value;
    }
    private static BigDecimal require(BigDecimal value){
        var v=checked(value);
        if(v==null)throw new IllegalArgumentException("Invalid mining payout multiplier");
        return v;
    }
    public static void writeTemplate(Config config,BigDecimal value){config.set(RATE.getPath(),require(value).doubleValue());}
    /** One write for all server options. The mining engine sees the previous rate until the save succeeds. */
    public static synchronized void save(BigDecimal selected,Boolean enabled,Runnable persist){
        BigDecimal value=selected==null?null:require(selected);
        var spec=UnifiedConfig.serverSpec();
        if(spec==null||!spec.isLoaded())throw new IllegalStateException("World configuration unavailable");
        Number previous=RATE.get();
        boolean wasEnabled=ENABLED.get();
        duringSave=new Snapshot(wasEnabled,multiplier());
        try{
            if(value!=null)RATE.set(value.doubleValue());
            if(enabled!=null)ENABLED.set(enabled);
            persist.run();
        }catch(RuntimeException error){RATE.set(previous);ENABLED.set(wasEnabled);throw error;}
        finally{duringSave=null;}
        if(enabled!=null&&enabled!=wasEnabled)ShopMaterialPrice.pricesChanged();
    }
    /** Only applied to a remote client's Forge-synchronized in-memory SERVER spec; no file save. */
    public static void acceptRemoteMicros(int micros,boolean enabled){
        var value=checked(BigDecimal.valueOf(micros,6));
        var spec=UnifiedConfig.serverSpec();
        if(value!=null&&spec!=null&&spec.isLoaded()){
            boolean changed=ENABLED.get()!=enabled;
            RATE.set(value.doubleValue());ENABLED.set(enabled);
            if(changed)ShopMaterialPrice.pricesChanged();
        }
    }
}
