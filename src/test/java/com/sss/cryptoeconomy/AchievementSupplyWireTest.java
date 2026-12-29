package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.achievement.AchievementRules;
import com.sss.cryptoeconomy.achievement.AchievementSupplyView;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import java.util.UUID;

public final class AchievementSupplyWireTest {
    private static void ok(boolean b,String why){if(!b)throw new AssertionError(why);}
    private static byte[] encode(UUID nonce,AchievementSupplyView view){
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            new AchievementWire.Reply(nonce,new AchievementProgress.Snapshot(7,AchievementRules.Stats.empty(),true,view)).write(buf);
            byte[] out=new byte[buf.readableBytes()];buf.readBytes(out);return out;
        } finally {buf.release();}
    }
    private static AchievementWire.Reply decode(byte[] bytes){
        var buf=new FriendlyByteBuf(Unpooled.wrappedBuffer(bytes));
        try {var reply=AchievementWire.Reply.read(buf);ok(!buf.isReadable(),"consumes exact packet");return reply;}
        finally {buf.release();}
    }
    public static void main(String[] args){
        var nonce=AchievementSupplyView.requestNonce();var old=UUID.randomUUID();
        ok(AchievementSupplyView.supports(nonce)&&nonce.version()!=4,"marker excludes legacy v4 UUIDs");
        ok(!nonce.equals(AchievementSupplyView.requestNonce()),"fresh marked requests have random nonce");
        ok(!AchievementSupplyView.supports(old),"legacy request");
        var actual=new AchievementSupplyView("BTC",9999,true);
        var unknown=AchievementSupplyView.unknown();
        byte[] prefix=encode(old,actual);
        ok(java.util.Arrays.equals(prefix,encode(old,unknown)),"legacy client receives identical original prefix");
        ok(decode(prefix).value().supply().equals(unknown),"legacy request has no extension");
        // Simulate old server echoing the new opaque nonce but writing only the old prefix.
        java.nio.ByteBuffer.wrap(prefix).putLong(nonce.getMostSignificantBits()).putLong(nonce.getLeastSignificantBits());
        ok(decode(prefix).nonce().equals(nonce)&&decode(prefix).value().supply().equals(unknown),"old server to marked client");
        byte[] extended=encode(nonce,actual);
        ok(java.util.Arrays.equals(prefix,java.util.Arrays.copyOf(extended,prefix.length)),"new packet preserves old prefix byte for byte");
        ok(decode(extended).value().supply().equals(actual),"new client/server roundtrip");
        ok(decode(encode(nonce,new AchievementSupplyView("",0,true))).value().supply().equals(new AchievementSupplyView("",0,true)),"known zero");
        ok(decode(encode(nonce,new AchievementSupplyView("BTC",0,true))).value().supply().equals(new AchievementSupplyView("BTC",0,true)),"positive dust");
        ok(decode(encode(nonce,unknown)).value().supply().equals(unknown),"unavailable extension");
        try{new AchievementSupplyView("BTC",10001,true);throw new AssertionError("must reject invalid percent");}catch(IllegalArgumentException expected){}
        try{new AchievementSupplyView("INVALID-SYMBOL",30,true);throw new AssertionError("must reject invalid symbol");}catch(IllegalArgumentException expected){}
        System.out.println("AchievementSupplyWireTest passed");
    }
}
