package com.sss.cryptoeconomy.realty;

import java.math.BigInteger;
import java.util.List;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

public final class RealtySpeedSnapshotTest {
    private static int checks;
    static void ok(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
    static void invalid(Runnable r){boolean thrown=false;try{r.run();}catch(RuntimeException expected){thrown=true;}ok(thrown,"invalid snapshot accepted");}
    static void roundTrip(RealtySpeedSnapshot snapshot){
        var b=new FriendlyByteBuf(Unpooled.buffer());try{RealtySpeedSnapshot.write(b,snapshot);ok(b.readableBytes()<=96,"bounded snapshot");ok(snapshot.equals(RealtySpeedSnapshot.read(b))&&!b.isReadable(),"placement snapshot exact wire round trip");}finally{b.release();}
        var reply=new RealtyOrdersCodec.Reply();reply.ok=true;reply.speedSnapshot=snapshot;
        ok(snapshot.equals(RealtyOrdersCodec.decode(RealtyOrdersCodec.encode(reply)).speedSnapshot),"order reply exact wire round trip");
    }
    private static boolean invokes(String owner,String name,String called) throws Exception {
        var c=new ClassNode();try(var in=RealtySpeedSnapshotTest.class.getResourceAsStream("/com/sss/cryptoeconomy/realty/"+owner+".class")){new ClassReader(in).accept(c,0);}
        for(var m:c.methods)if(m.name.equals(name)||m.name.startsWith(name+"$"))for(var i:m.instructions)if(i instanceof MethodInsnNode v&&v.name.equals(called))return true;
        return false;
    }
    public static void main(String[] args)throws Exception{
        int solids=5,clears=7;long materials=321,replace=70,fee=50;
        var q=new RealtyQuote.Quote(materials,solids*RealtySpeed.NORMAL.cents(),solids+clears,List.of(),replace,clears,List.of(),fee);
        for(var mode:RealtySpeed.values()){
            long target=materials+replace+fee+solids*mode.cents();
            var snap=RealtySpeedSnapshot.placement(q,BigInteger.valueOf(target));
            ok(snap.operations()==12&&snap.solids()==5,"clear timing, only solid labor");
            ok(snap.option(mode).total()==target&&snap.option(mode).affordability()==RealtySpeedSnapshot.ENOUGH,"exact total/affordable boundary");
            ok(RealtySpeedSnapshot.placement(q,BigInteger.valueOf(target-1)).option(mode).affordability()==RealtySpeedSnapshot.INSUFFICIENT,"one-cent boundary");
            ok(RealtySpeedSnapshot.placement(q,null).option(mode).affordability()==RealtySpeedSnapshot.UNKNOWN,"wallet unavailable not red or green");
            roundTrip(snap);
        }
        var incomplete=new RealtyQuote.Quote(1,0,1,List.of("unknown"));ok(RealtySpeedSnapshot.placement(incomplete,BigInteger.TEN).option(RealtySpeed.SLOW).total()==-1,"unknown materials do not fake total");
        for(var mode:RealtySpeed.values()){
            long delta=solids*(mode.cents()-RealtySpeed.NORMAL.cents());long refund=100000;
            var snap=RealtySpeedSnapshot.order(12,solids,RealtySpeed.NORMAL,RealtySpeed.NORMAL.cents(),refund,fee,300000,BigInteger.valueOf(Math.max(0,delta)));
            ok(snap.option(mode).delta()==delta&&snap.option(mode).total()==refund+fee+delta,"exact remaining with held order fee and net retune debit");
            ok(snap.option(mode).affordability()==RealtySpeedSnapshot.ENOUGH,"compare only delta, not full prepaid remainder");roundTrip(snap);
        }
        var denied=RealtySpeedSnapshot.order(12,solids,RealtySpeed.NORMAL,RealtySpeed.NORMAL.cents(),10,0,300000,BigInteger.ZERO);
        ok(denied.option(RealtySpeed.SLOW).total()==-1,"refund exceeds refundable remainder");ok(denied.option(RealtySpeed.FAST).affordability()==RealtySpeedSnapshot.INSUFFICIENT,"upcharge funds unavailable");
        var old=RealtySpeedSnapshot.order(12,solids,RealtySpeed.FAST,RealtySpeed.PREVIOUS_FAST_CENTS,100000,0,300000,null);
        ok(old.option(RealtySpeed.FAST).delta()==0&&old.option(RealtySpeed.FAST).total()==100000,"current mode does not silently reprice older tariff");
        var overflow=RealtySpeedSnapshot.order(12,solids,RealtySpeed.NORMAL,RealtySpeed.NORMAL.cents(),100000,100,Long.MAX_VALUE,BigInteger.ZERO);
        ok(overflow.option(RealtySpeed.FAST).total()==-1,"overflow guard");
        invalid(()->new RealtySpeedSnapshot(-1,0,List.of()));invalid(()->new RealtySpeedSnapshot.Option(-1,0,RealtySpeedSnapshot.ENOUGH));
        var b=new FriendlyByteBuf(Unpooled.buffer());try{b.writeBoolean(true);b.writeVarInt(1);b.writeVarInt(1);invalid(()->RealtySpeedSnapshot.read(b));}finally{b.release();}
        ok(invokes("RealtyPlacementScreen$PlacementButton","extractContents","lines"),"actual placement hover entry point");
        boolean live=false;for(int i=1;i<30;i++)try{live|=invokes("RealtyOrdersScreen$"+i,"extractContents","lines");}catch(Exception ignored){}
        ok(live,"actual live hover entry point");
        ok(invokes("RealtyOrdersWire","execute","speedPickerSnapshot"),"server picker quote snapshots");
        System.out.println("Realty speed snapshots PASS: "+checks+" arithmetic, funds, wire and native hover checks.");
    }
}
