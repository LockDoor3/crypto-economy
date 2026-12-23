package com.sss.cryptoeconomy.realty;

import static com.sss.cryptoeconomy.realty.RealtyOrdersCodec.*;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

/** Data-only regression checks; no game client, save, wallet or network server is started. */
public final class RealtyOrdersWireTest {
    static void require(boolean value,String what){if(!value)throw new AssertionError(what);}
    static void invalid(Runnable r){boolean thrown=false;try{r.run();}catch(RuntimeException expected){thrown=true;}require(thrown,"invalid accepted");}
    public static void main(String[] args) {
        UUID id=UUID.randomUUID(),nonce=UUID.randomUUID(),other=UUID.randomUUID();
        for(Op op:Op.values()){
            var req=new Request(nonce,op,op==Op.LIST?null:id,op==Op.QUOTE?RealtySpeed.FAST:null,op==Op.RETUNE?other:null);
            var b=new FriendlyByteBuf(Unpooled.buffer());try{req.write(b);require(req.equals(Request.read(b)),"intent "+op);}finally{b.release();}
        }
        var invalid=new FriendlyByteBuf(Unpooled.buffer());try{
            new Request(nonce,Op.DEPOSIT,null,null,null).write(invalid);invalid(()->Request.read(invalid));
            invalid.clear();new Request(nonce,Op.LIST,null,null,null).write(invalid);invalid.writeLong(1);invalid(()->Request.read(invalid));
        }finally{invalid.release();}
        var held=new RealtyOrdersWire.Ticket<>(id,"server-owned",100);
        require(held.accepts(id,held.id,101)&&!held.accepts(other,held.id,101)&&!held.accepts(id,other,101)
                &&!held.accepts(id,held.id,60_100),"ticket binding / expiry");
        require(!new RealtyOrdersWire.Ticket<>(id,"other player",100).accepts(id,held.id,101),"session ticket isolation");

        var r=new Reply();r.ok=true;r.ticket=other;r.code="speed_upgraded";r.changed=true;r.hasMaterials=true;
        r.speed=RealtySpeed.SLOW;r.quote=new RealtyBuild.SpeedChangeQuote(RealtySpeed.FAST,1L,1001L,1000L,2,4,true,7500L);
        r.mark=new Mark("waiting_materials",4,52);
        r.orders=List.of(new RealtyBuild.Order(id,"Test","waiting_materials",4,52,10L,2L,8L,6L,1L,0,0,0,0,1L,1L,-3L,-2L,false,true));
        var key=ResourceLocation.fromNamespaceAndPath("minecraft","stone");r.shortages=Map.of(key,52);r.unstudied=Set.of(key);
        var rows=new ArrayList<RealtyOrderMaterials.Row>();
        for(int i=0;i<5000;i++)rows.add(new RealtyOrderMaterials.Row(ResourceLocation.fromNamespaceAndPath("example","block_"+i),5,1,100L,20L));
        r.materials=new RealtyOrderMaterials.Snapshot(rows);
        byte[] source=encode(r),copy=new byte[source.length];require(source.length>CHUNK,"multipart fixture");
        for(int off=0;off<source.length;off+=CHUNK){
            byte[] part=Arrays.copyOfRange(source,off,Math.min(off+CHUNK,source.length));
            var slice=new Slice(nonce,source.length,off,part);var buf=new FriendlyByteBuf(Unpooled.buffer());
            try{slice.write(buf);var read=Slice.read(buf);require(read.nonce().equals(nonce)&&read.offset()==off,"chunk identity");
                System.arraycopy(read.bytes(),0,copy,off,part.length);}finally{buf.release();}
        }
        var d=decode(copy);require(d.ok&&d.hasMaterials&&d.orders.equals(r.orders)&&d.quote.equals(r.quote)&&d.mark.equals(r.mark)
                &&d.materials.equals(r.materials)&&d.shortages.equals(r.shortages)&&d.unstudied.equals(r.unstudied)&&r.ticket.equals(d.ticket),"reply fidelity");
        invalid(()->decode(Arrays.copyOf(copy,copy.length+1)));
        require(!new Slice(nonce,LIMIT+1,0,new byte[0]).valid()&&!new Slice(nonce,64,0,new byte[2]).valid(),"bounds");
        require(!decode(encode(new Reply())).ok,"unavailable must fail closed");
        System.out.println("PASS: 11 order intents; fixed grammar; one-time ticket binding and expiry; 5,000-material multi-packet snapshot; full history/quote/mark/shortage metadata; integrity bounds.");
    }
}
