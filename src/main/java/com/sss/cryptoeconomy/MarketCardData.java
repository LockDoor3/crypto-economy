package com.sss.cryptoeconomy;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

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
        if(tag==null||!tag.contains("Version",Tag.TAG_INT)||tag.getInt("Version")!=1
                ||!flag(tag,"Advanced")||!flag(tag,"Sell")||!flag(tag,"Buy")
                ||!tag.contains("Stock",Tag.TAG_INT)||!tag.contains("Sample",Tag.TAG_STRING))return null;
        int stock=tag.getInt("Stock");
        String sample=tag.getString("Sample");
        boolean advanced=tag.getBoolean("Advanced"),buy=tag.getBoolean("Buy");
        if(stock<1||stock>MarketSlotLayout.limit(64,advanced)||sample.length()>256
                ||(sample.isEmpty()?buy:ResourceLocation.tryParse(sample)==null))return null;
        int flight=0;
        if(tag.contains("Flight")){
            if(!tag.contains("Flight",Tag.TAG_INT)||!sample.equals("minecraft:firework_rocket"))return null;
            flight=tag.getInt("Flight");
            if(flight<1||flight>3)return null;
        }
        return new MarketCardData(advanced,sample,stock,tag.getBoolean("Sell"),buy,flight);
    }

    int stockFor(int maxStack,boolean targetAdvanced){
        return Math.max(1,Math.min(stock,MarketSlotLayout.limit(maxStack,targetAdvanced)));
    }

    private static boolean flag(CompoundTag tag,String key){
        return tag.contains(key,Tag.TAG_BYTE)&&(tag.getByte(key)==0||tag.getByte(key)==1);
    }
}
