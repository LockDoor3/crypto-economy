package com.sss.cryptoeconomy;

import io.netty.buffer.Unpooled;
import java.math.BigInteger;
import net.minecraft.network.FriendlyByteBuf;

/** Standalone exact shop-offer price packet tests; does not initialize the Forge channel. */
public final class ShopOfferPriceCodecTest {
    public static void main(String[] args){
        var cap=BigInteger.TEN.pow(27);
        if(!ShopPriceLimits.MAX_CENTS.equals(cap))throw new AssertionError("Wrong offer-price cap");
        for(var value:new BigInteger[]{BigInteger.ONE,BigInteger.valueOf(Long.MAX_VALUE).add(BigInteger.ONE),
                cap.subtract(BigInteger.ONE),cap})roundTrip(value);

        for(String invalid:new String[]{"","0","00","01","+1","-1","1.0","1e3"," 1","1 ","\u0661",
                cap.add(BigInteger.ONE).toString(),"1"+"0".repeat(28)})rejectWireValue(invalid);

        for(var value:new BigInteger[]{null,BigInteger.ZERO,BigInteger.ONE.negate(),cap.add(BigInteger.ONE)}){
            var buffer=new FriendlyByteBuf(Unpooled.buffer());
            try{
                rejects(()->ShopWire.OfferPriceCodec.write(buffer,value),"write "+value);
                if(buffer.isReadable())throw new AssertionError("Invalid price wrote packet bytes");
            }finally{buffer.release();}
        }
    }

    private static void roundTrip(BigInteger value){
        var buffer=new FriendlyByteBuf(Unpooled.buffer());
        try{
            ShopWire.OfferPriceCodec.write(buffer,value);
            buffer.writeByte(7);
            var decoded=ShopWire.OfferPriceCodec.read(buffer);
            if(!value.equals(decoded)||buffer.readUnsignedByte()!=7||buffer.isReadable())
                throw new AssertionError("Changed price or packet framing: "+value+" -> "+decoded);
        }finally{buffer.release();}
    }

    private static void rejectWireValue(String value){
        var buffer=new FriendlyByteBuf(Unpooled.buffer());
        try{
            buffer.writeUtf(value,64);
            rejects(()->ShopWire.OfferPriceCodec.read(buffer),"read "+value);
        }finally{buffer.release();}
    }

    private static void rejects(Runnable attempt,String context){
        try{attempt.run();}
        catch(IllegalArgumentException|io.netty.handler.codec.DecoderException expected){return;}
        throw new AssertionError("Accepted invalid price: "+context);
    }
}

