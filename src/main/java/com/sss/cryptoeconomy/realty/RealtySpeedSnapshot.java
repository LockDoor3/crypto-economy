package com.sss.cryptoeconomy.realty;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import com.sss.cryptoexchange.economy.GameWallet;

/** Read-only price snapshot. No ticket, no client-provided amounts, fixed five entries. */
record RealtySpeedSnapshot(int operations,int solids,List<Option> options) {
    static final int UNKNOWN=0,ENOUGH=1,INSUFFICIENT=2;
    static final long MAX_AGE_NANOS=30_000_000_000L;
    record Option(long total,long delta,int affordability) {
        Option { if(total < -1 || affordability<UNKNOWN || affordability>INSUFFICIENT || total<0&&(delta!=0||affordability!=UNKNOWN)) throw new IllegalArgumentException("Invalid speed option"); }
    }
    static final Option UNAVAILABLE=new Option(-1,0,UNKNOWN);
    RealtySpeedSnapshot {
        if(operations<0||solids<0||solids>operations||options.size()!=RealtySpeed.values().length)throw new IllegalArgumentException("Invalid speed snapshot");
        options=List.copyOf(options);
    }
    static BigInteger balance(ServerPlayer player){
        try { var funds=GameWallet.availableAsync(player.serverLevel().getServer(),player.getUUID()).join();
            return funds==null?null:funds.max(BigDecimal.ZERO).movePointRight(2).toBigInteger(); }
        catch(RuntimeException unavailable){return null;}
    }
    static int affordability(BigInteger funds,long debit){
        return debit<=0?ENOUGH:funds==null?UNKNOWN:funds.compareTo(BigInteger.valueOf(debit))>=0?ENOUGH:INSUFFICIENT;
    }
    static RealtySpeedSnapshot placement(RealtyQuote.Quote quote,BigInteger funds){return placement(quote,funds,false);}
    static RealtySpeedSnapshot placement(RealtyQuote.Quote quote,BigInteger funds,boolean perk){
        if(quote==null||quote.blocks()<=0)return null;
        int solids=quote.placementCount(); var options=new ArrayList<Option>(5);
        for(var mode:RealtySpeed.values()){
            Option option=UNAVAILABLE;
            if(quote.unavailable().isEmpty())try{
                long total=Math.addExact(Math.subtractExact(quote.total(),quote.labor()),Math.multiplyExact((long)solids,mode.cents(perk)));
                option=new Option(total,0,affordability(funds,total));
            }catch(ArithmeticException ignored){}
            options.add(option);
        }
        return new RealtySpeedSnapshot(quote.blocks(),solids,options);
    }
    static RealtySpeedSnapshot order(int operations,int solids,RealtySpeed current,long currentRate,long remainingRefund,long heldFee,long charged,BigInteger funds){return order(operations,solids,current,currentRate,remainingRefund,heldFee,charged,funds,false);}
    static RealtySpeedSnapshot order(int operations,int solids,RealtySpeed current,long currentRate,long remainingRefund,long heldFee,long charged,BigInteger funds,boolean perk){
        if(operations<0||solids<0||solids>operations||current==null||currentRate<0||remainingRefund<0||heldFee<0||charged<0)return null;
        var options=new ArrayList<Option>(5);
        for(var mode:RealtySpeed.values()){
            Option option=UNAVAILABLE;
            try {
                long delta=mode==current?0:Math.multiplyExact((long)solids,Math.subtractExact(mode.cents(perk),currentRate));
                if(delta>=-remainingRefund){
                    Math.addExact(Math.addExact(charged,delta),heldFee);
                    long total=Math.addExact(Math.addExact(remainingRefund,delta),heldFee);
                    option=new Option(total,delta,affordability(funds,delta));
                }
            }catch(ArithmeticException ignored){}
            options.add(option);
        }
        return new RealtySpeedSnapshot(operations,solids,options);
    }
    Option option(RealtySpeed mode){return options.get(mode.ordinal());}
    static void write(FriendlyByteBuf b,RealtySpeedSnapshot value){
        b.writeBoolean(value!=null);if(value==null)return;
        b.writeVarInt(value.operations);b.writeVarInt(value.solids);
        for(var option:value.options){b.writeLong(option.total);b.writeLong(option.delta);b.writeByte(option.affordability);}
    }
    static RealtySpeedSnapshot read(FriendlyByteBuf b){
        if(!b.readBoolean())return null;
        int operations=b.readVarInt(),solids=b.readVarInt();var options=new ArrayList<Option>(5);
        for(int i=0;i<5;i++)options.add(new Option(b.readLong(),b.readLong(),b.readUnsignedByte()));
        return new RealtySpeedSnapshot(operations,solids,options);
    }
}
