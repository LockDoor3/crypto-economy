package com.sss.cryptoeconomy;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

/** Settings only. No inventory, account, prices or pending operations. */
record MarketCardData(boolean advanced,String sample,int stock,boolean sell,boolean buy,int flight) {
    MarketCardData(boolean advanced,String sample,int stock,boolean sell,boolean buy){this(advanced,sample,stock,sell,buy,0);}
    CompoundTag encode(){
        var tag=new CompoundTag();
        tag.putInt("Version",1);
        tag.putBoolean("Advanced",advanced);
        tag.putString("Sample",sample);
        tag.putInt("Stock",stock);
        tag.putBoolean("Sell",sell);
        tag.putBoolean("Buy",buy);
        if(flight>0)tag.putInt("Flight",flight);
        return tag;
    }

    static MarketCardData read(CompoundTag tag){
        if(tag==null||!com.sss.cryptoeconomy.PortNbt.contains(tag,"Version",Tag.TAG_INT)||tag.getIntOr("Version", 0)!=1
                ||!flag(tag,"Advanced")||!flag(tag,"Sell")||!flag(tag,"Buy")
                ||!com.sss.cryptoeconomy.PortNbt.contains(tag,"Stock",Tag.TAG_INT)||!com.sss.cryptoeconomy.PortNbt.contains(tag,"Sample",Tag.TAG_STRING))return null;
        int stock=tag.getIntOr("Stock", 0);
        String sample=tag.getStringOr("Sample", "");
        boolean advanced=tag.getBooleanOr("Advanced", false),buy=tag.getBooleanOr("Buy", false);
        if(stock<1||stock>MarketSlotLayout.limit(64,advanced)||sample.length()>256
                ||(sample.isEmpty()?buy:Identifier.tryParse(sample)==null))return null;
        int flight=0;
        if(tag.contains("Flight")){
            if(!com.sss.cryptoeconomy.PortNbt.contains(tag,"Flight",Tag.TAG_INT)||!sample.equals("minecraft:firework_rocket"))return null;
            flight=tag.getIntOr("Flight", 0);
            if(flight<1||flight>3)return null;
        }
        return new MarketCardData(advanced,sample,stock,tag.getBooleanOr("Sell", false),buy,flight);
    }

    int stockFor(int maxStack,boolean targetAdvanced){
        return Math.max(1,Math.min(stock,MarketSlotLayout.limit(maxStack,targetAdvanced)));
    }

    private static boolean flag(CompoundTag tag,String key){
        return com.sss.cryptoeconomy.PortNbt.contains(tag,key,Tag.TAG_BYTE)&&(tag.getByteOr(key, (byte)0)==0||tag.getByteOr(key, (byte)0)==1);
    }
}
