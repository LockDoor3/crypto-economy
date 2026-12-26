package com.sss.mining;

import com.sss.cryptoeconomy.UnifiedConfig;
import net.minecraftforge.common.ForgeConfigSpec;
import java.math.*;

final class Rules {
    static final int ASIC_FE=200;
    static int asicHash(){return 96;}
    static final String[] GPUS=MiningIds.GPUS;
    static final String[] COINS={"BTC","ETH","BNB","SOL","XRP","DOGE","TRX","ADA","AVAX"};
    private static final ForgeConfigSpec.Builder B=UnifiedConfig.serverBuilder();
    static final ForgeConfigSpec.IntValue[] hash=new ForgeConfigSpec.IntValue[6],fe=hash.clone(),life=hash.clone();
    static final ForgeConfigSpec.ConfigValue<?>[] rates=new ForgeConfigSpec.ConfigValue<?>[9];
    static ForgeConfigSpec.IntValue val(String k,int d,int min,int max){return B.defineInRange(k,d,min,max);}
    static final ForgeConfigSpec.IntValue buffer=val("buffer",35000,1,1000000000),
        serverBufferBase=B.comment("Actual server miner battery in FE; independent of speed cards and achievements.").defineInRange("serverBufferBase",150000,1,Integer.MAX_VALUE),
        asicBuffer=val("asicBuffer",20000,1,1000000000),base=val("rigFE",20,0,100000),
        seconds=val("intervalSeconds",10,1,3600),spread=val("variationPercent",5,0,50),
        speed=val("speedPercent",2,0,10),saving=val("savingPercent",2,0,10),
        maxSpeed=val("speedLimit",64,0,64),serverMaxSpeed=val("serverSpeedLimit",96,0,96),
        maxEnergy=val("energyLimit",16,0,16);
    // Marks server TOMLs that already received the mining upgrade and buffer rebalance.
    static final ForgeConfigSpec.IntValue upgradeBalanceRevision=val("miningUpgradeBalanceRevision",1,1,1),
        batteryCapacityRevision=val("miningBatteryCapacityRevision",1,1,1);
    static {
        int[] h={32,48,72,108,162,243},w={100,150,225,330,550,750},hours={6,12,24,48,72,168};
        for(int i=0;i<6;i++){
            // Preserve the saved server config section even when a GPU registry name changes.
            B.push(MiningIds.GPU_CONFIG_KEYS[i]);
            hash[i]=val("mh",h[i],1,100000);
            fe[i]=val("fe",w[i],1,1000000);
            life[i]=val("seconds",hours[i]*3600,1,100000000);
            B.pop();
        }
        B.push("coinsPerHourAt32MH");
        String[] defaults={"0.01","0.333333333333333333","1.666666666666666667","6.666666666666666667","500","5000","4000","1666.666666666666666667","40"};
        for(int i=0;i<9;i++)rates[i]=B.define(COINS[i],defaults[i],x->x instanceof String s &&
            s.matches("[0-9]{1,8}([.][0-9]{1,18})?") && new BigDecimal(s).signum()>0);
        B.pop();
    }
    static void contribute(){} // Forces key definitions before the shared server spec is built.
    static boolean configLoaded(){return UnifiedConfig.serverSpec().isLoaded();}
    private static final ExactMiningTick.Rates parsedRates=new ExactMiningTick.Rates(COINS.length);
    static BigDecimal rate(int coin){if(!com.sss.cryptoeconomy.MiningPayoutSettings.enabled())return BigDecimal.ZERO;return parsedRates.get(coin,(String)rates[coin].get(),com.sss.cryptoeconomy.MiningPayoutSettings.multiplier());}
    static int speedLimit(boolean server){return (server?serverMaxSpeed:maxSpeed).get();}
    static int limit(int slot,boolean server){return slot<6?1:slot==6?speedLimit(server):slot==7?maxEnergy.get():1;}
}