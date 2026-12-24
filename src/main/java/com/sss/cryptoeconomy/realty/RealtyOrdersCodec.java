package com.sss.cryptoeconomy.realty;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Bounded bidirectional grammar: requests contain only an intent; amounts exist only in replies. */
final class RealtyOrdersCodec {
    static final int LIMIT = 48 * 1024 * 1024, CHUNK = 48 * 1024, ROWS = 300_000;
    enum Op { LIST, DELETE, PAUSE, RESUME, CANCEL, QUOTE, RETUNE, MATERIALS, MISSING, DEPOSIT, SKIP }
    record Request(UUID nonce, Op op, UUID order, RealtySpeed target, UUID ticket) implements CustomPacketPayload {
        static final Type<Request> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("crypto_economy","realty_orders_req"));
        @Override public Type<Request> type(){return TYPE;}
        void write(FriendlyByteBuf b) {
            b.writeUUID(nonce); b.writeEnum(op); b.writeNullable(order,(buf,id)->buf.writeUUID(id));
            speed(b,target); b.writeNullable(ticket,(buf,id)->buf.writeUUID(id));
        }
        static Request read(FriendlyByteBuf b) {
            var r=new Request(b.readUUID(),b.readEnum(Op.class),b.readNullable(buf->buf.readUUID()),
                    speed(b),b.readNullable(buf->buf.readUUID()));
            if(b.isReadable() || r.order==null && r.op!=Op.LIST || r.target!=null && r.op!=Op.QUOTE)throw invalid();
            return r;
        }
    }
    record More(UUID nonce, int offset) implements CustomPacketPayload {
        static final Type<More> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("crypto_economy","realty_orders_more"));
        @Override public Type<More> type(){return TYPE;}
        void write(FriendlyByteBuf b){b.writeUUID(nonce);b.writeVarInt(offset);}
        static More read(FriendlyByteBuf b){
            var v=new More(b.readUUID(),count(b,LIMIT));if(b.isReadable())throw invalid();return v;
        }
    }
    record Slice(UUID nonce, int total, int offset, byte[] bytes) implements CustomPacketPayload {
        static final Type<Slice> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("crypto_economy","realty_orders_slice"));
        @Override public Type<Slice> type(){return TYPE;}
        void write(FriendlyByteBuf b){b.writeUUID(nonce);b.writeVarInt(total);b.writeVarInt(offset);b.writeByteArray(bytes);}
        static Slice read(FriendlyByteBuf b){
            var v=new Slice(b.readUUID(),count(b,LIMIT),count(b,LIMIT),b.readByteArray(CHUNK));
            if(b.isReadable() || !v.valid())throw invalid();return v;
        }
        boolean valid(){return total>0&&offset>=0&&offset<total&&total<=LIMIT&&bytes.length==Math.min(CHUNK,total-offset);}
    }
    record Mark(String state,int placed,int blocks){}
    static final class Reply {
        boolean ok, hasMaterials, changed; String code="unavailable"; UUID ticket;
        List<RealtyBuild.Order> orders; RealtySpeed speed; RealtyBuild.SpeedChangeQuote quote;
        RealtySpeedSnapshot speedSnapshot;
        Mark mark; RealtyOrderMaterials.Snapshot materials; RealtyBuild.WaitingOrderItem waiting;
        Map<ResourceLocation,Integer> shortages=Map.of(); Set<ResourceLocation> unstudied=Set.of();
        List<RealtyBuild.MissingMaterial> missing=List.of();
    }
    private static void speed(FriendlyByteBuf b,RealtySpeed speed){b.writeByte(speed==null?0:speed.ordinal()+1);}
    private static RealtySpeed speed(FriendlyByteBuf b){int n=b.readUnsignedByte();if(n>RealtySpeed.values().length)throw invalid();return n==0?null:RealtySpeed.values()[n-1];}
    private static IllegalArgumentException invalid(){return new IllegalArgumentException("Invalid realty order snapshot");}
    private static int count(FriendlyByteBuf b,int max){int n=b.readVarInt();if(n<0||n>max)throw invalid();return n;}
    private static void size(FriendlyByteBuf b,int n,int max){if(n<0||n>max)throw invalid();b.writeVarInt(n);}
    private static void key(FriendlyByteBuf b,ResourceLocation id){b.writeUtf(id.toString(),4096);}
    private static ResourceLocation key(FriendlyByteBuf b){return ResourceLocation.parse(b.readUtf(4096));}
    static byte[] encode(Reply r){
        var b=new FriendlyByteBuf(Unpooled.buffer(256,LIMIT));
        try{
            b.writeBoolean(r.ok);b.writeUtf(r.code,64);b.writeNullable(r.ticket,(buf,id)->buf.writeUUID(id));
            b.writeBoolean(r.hasMaterials);b.writeBoolean(r.changed);
            b.writeBoolean(r.orders!=null);
            if(r.orders!=null){size(b,r.orders.size(),201);for(var o:r.orders)writeOrder(b,o);}
            speed(b,r.speed);b.writeBoolean(r.quote!=null);
            if(r.quote!=null){var q=r.quote;speed(b,q.target());b.writeLong(q.before());b.writeLong(q.after());b.writeLong(q.delta());
                b.writeVarInt(q.cursor());b.writeVarInt(q.revision());b.writeBoolean(q.affordable());b.writeLong(q.estimateMillis());}
            RealtySpeedSnapshot.write(b,r.speedSnapshot);
            b.writeBoolean(r.mark!=null);if(r.mark!=null){b.writeUtf(r.mark.state,64);b.writeVarInt(r.mark.placed);b.writeVarInt(r.mark.blocks);}
            b.writeBoolean(r.materials!=null);
            if(r.materials!=null){size(b,r.materials.rows().size(),ROWS);for(var row:r.materials.rows()){
                key(b,row.id());b.writeVarInt(row.planned());b.writeVarInt(row.placed());b.writeVarLong(row.plannedCents());b.writeVarLong(row.spentCents());}
                b.writeVarInt(r.materials.flowPlanned());b.writeVarInt(r.materials.flowPlaced());}
            b.writeBoolean(r.waiting!=null);if(r.waiting!=null){b.writeVarInt(BuiltInRegistries.ITEM.getId(r.waiting.item()));b.writeVarInt(r.waiting.count());}
            size(b,r.shortages.size(),ROWS);r.shortages.forEach((id,n)->{key(b,id);b.writeVarInt(n);});
            size(b,r.unstudied.size(),ROWS);for(var id:r.unstudied)key(b,id);
            size(b,r.missing.size(),ROWS*2);for(var m:r.missing){b.writeVarInt(BuiltInRegistries.BLOCK.getId(m.block()));b.writeVarInt(BuiltInRegistries.ITEM.getId(m.item()));
                b.writeVarInt(m.count());b.writeVarInt(m.reserved());b.writeVarInt(m.required());b.writeVarInt(m.available());b.writeVarInt(m.capacity());b.writeBoolean(m.needsStudy());}
            byte[] data=new byte[b.readableBytes()];b.readBytes(data);return data;
        }finally{b.release();}
    }
    static Reply decode(byte[] data){
        if(data.length>LIMIT)throw invalid();
        var b=new FriendlyByteBuf(Unpooled.wrappedBuffer(data));
        try{
            var r=new Reply();r.ok=b.readBoolean();r.code=b.readUtf(64);r.ticket=b.readNullable(buf->buf.readUUID());
            r.hasMaterials=b.readBoolean();r.changed=b.readBoolean();
            if(b.readBoolean()){var list=new ArrayList<RealtyBuild.Order>();int n=count(b,201);for(int i=0;i<n;i++)list.add(readOrder(b));r.orders=List.copyOf(list);}
            r.speed=speed(b);if(b.readBoolean()){var target=speed(b);if(target==null)throw invalid();
                r.quote=new RealtyBuild.SpeedChangeQuote(target,b.readLong(),b.readLong(),b.readLong(),b.readVarInt(),b.readVarInt(),b.readBoolean(),b.readLong());}
            r.speedSnapshot=RealtySpeedSnapshot.read(b);
            if(b.readBoolean())r.mark=new Mark(b.readUtf(64),b.readVarInt(),b.readVarInt());
            if(b.readBoolean()){var list=new ArrayList<RealtyOrderMaterials.Row>();int n=count(b,ROWS);for(int i=0;i<n;i++)
                list.add(new RealtyOrderMaterials.Row(key(b),b.readVarInt(),b.readVarInt(),b.readVarLong(),b.readVarLong()));r.materials=new RealtyOrderMaterials.Snapshot(list,b.readVarInt(),b.readVarInt());}
            if(b.readBoolean())r.waiting=new RealtyBuild.WaitingOrderItem(BuiltInRegistries.ITEM.byId(b.readVarInt()),b.readVarInt());
            var shorts=new HashMap<ResourceLocation,Integer>();int n=count(b,ROWS);for(int i=0;i<n;i++)shorts.put(key(b),b.readVarInt());r.shortages=Map.copyOf(shorts);
            var unstudied=new HashSet<ResourceLocation>();n=count(b,ROWS);for(int i=0;i<n;i++)unstudied.add(key(b));r.unstudied=Set.copyOf(unstudied);
            var missing=new ArrayList<RealtyBuild.MissingMaterial>();n=count(b,ROWS*2);for(int i=0;i<n;i++)missing.add(new RealtyBuild.MissingMaterial(
                BuiltInRegistries.BLOCK.byId(b.readVarInt()),BuiltInRegistries.ITEM.byId(b.readVarInt()),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readBoolean()));
            r.missing=List.copyOf(missing);if(b.isReadable())throw invalid();return r;
        }finally{b.release();}
    }
    private static void writeOrder(FriendlyByteBuf b,RealtyBuild.Order o){
        b.writeUUID(o.id());b.writeUtf(o.name(),256);b.writeUtf(o.status(),64);b.writeVarInt(o.placed());b.writeVarInt(o.blocks());
        b.writeLong(o.charged());b.writeLong(o.spent());b.writeLong(o.refund());b.writeLong(o.timeMs());b.writeLong(o.laborRate());b.writeVarInt(o.clears());b.writeVarInt(o.clearsDone());
        b.writeLong(o.plannedReplacement());b.writeLong(o.spentReplacement());b.writeLong(o.orderFee());b.writeLong(o.orderFeeSpent());
        b.writeLong(o.speedExtra());b.writeLong(o.speedSpent());b.writeBoolean(o.fast());b.writeBoolean(o.canAccelerate());
    }
    private static RealtyBuild.Order readOrder(FriendlyByteBuf b){
        return new RealtyBuild.Order(b.readUUID(),b.readUtf(256),b.readUtf(64),b.readVarInt(),b.readVarInt(),b.readLong(),b.readLong(),b.readLong(),
            b.readLong(),b.readLong(),b.readVarInt(),b.readVarInt(),b.readLong(),b.readLong(),b.readLong(),b.readLong(),b.readLong(),b.readLong(),b.readBoolean(),b.readBoolean());
    }
    private RealtyOrdersCodec(){}
}
