package com.sss.cryptoeconomy;

import io.netty.buffer.Unpooled;
import java.math.BigInteger;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;

public final class TeamBalanceWireTest {
    private static void must(boolean condition,String name){if(!condition)throw new AssertionError(name);}
    private static UUID id(){return UUID.randomUUID();}
    public static void main(String[] args){
        long rate=TeamBalanceWire.RATE;
        var scope=new TeamBalanceWire.Scope(id(),4,id(),id());
        var token=id();
        var request=new TeamBalanceWire.Request(scope.menu(),scope.session(),scope.target(),token);
        var buffer=new FriendlyByteBuf(Unpooled.buffer());
        try{
            TeamBalanceWire.Request.CODEC.encode(buffer,request);
            must(request.equals(TeamBalanceWire.Request.CODEC.decode(buffer))&&!buffer.isReadable(),"Request exact codec");
            for(BigInteger cents:new BigInteger[]{null,BigInteger.ZERO,new BigInteger("123456789012345678901234567890")}){
                var reply=new TeamBalanceWire.Reply(scope,token,cents);
                TeamBalanceWire.Reply.CODEC.encode(buffer,reply);
                must(reply.equals(TeamBalanceWire.Reply.CODEC.decode(buffer))&&!buffer.isReadable(),"Reply exact nullable cents codec");
            }
        }finally{buffer.release();}
        var gate=new TeamBalanceWire.Gate();
        must(gate.begin(token,0),"Initial request admitted");
        must(!gate.begin(id(),rate*10),"One flight regardless elapsed time");
        must(!gate.finish(id()),"Wrong token cannot finish flight");
        must(gate.finish(token),"Exact token finishes");
        must(!gate.begin(id(),rate-1),"Rate limit remains after fast denial/reply");
        must(gate.begin(id(),rate),"Next interval admitted");

        var cache=new TeamBalanceWire.HoverCache();cache.select(scope);
        var first=cache.request(0);must(first!=null&&cache.value(0)==null,"No guessed zero while waiting");
        must(cache.request(rate)==null,"Single client flight before timeout");
        must(!cache.accept(new TeamBalanceWire.Reply(scope,id(),BigInteger.TEN),1),"Wrong nonce ignored");
        must(cache.accept(new TeamBalanceWire.Reply(scope,first,BigInteger.TEN),1),"Exact visible target");
        must(BigInteger.TEN.equals(cache.value(2)),"Authoritative cache");
        must(cache.value(1+TeamBalanceWire.MAX_CACHE)==null,"Amount expires");
        var second=cache.request(1+TeamBalanceWire.MAX_CACHE);must(second!=null,"Refresh");
        var next=new TeamBalanceWire.Scope(scope.owner(),scope.menu(),scope.session(),id());cache.select(next);
        must(cache.value(1+TeamBalanceWire.MAX_CACHE)==null,"Target change clears old value immediately");
        must(!cache.accept(new TeamBalanceWire.Reply(scope,second,BigInteger.ONE),1+TeamBalanceWire.MAX_CACHE),"Old target reply ignored");
        must(cache.request(1+TeamBalanceWire.MAX_CACHE+rate-1)==null,"Changing rows cannot bypass rate");
        long latest=1+TeamBalanceWire.MAX_CACHE+rate;
        var third=cache.request(latest);must(third!=null,"New target requested");
        must(cache.accept(new TeamBalanceWire.Reply(next,third,null),latest+1)&&cache.value(latest+1)==null,"Hidden is absent, never zero");
        cache.select(null);must(cache.request(latest+rate)==null&&cache.value(latest+rate)==null,"No hover/anonymous clears state");
        must(!cache.accept(new TeamBalanceWire.Reply(next,third,BigInteger.TEN),latest+rate),"Late reply cannot restore hidden hover");
        cache.select(next);long start=latest+rate;var fourth=cache.request(start);
        must(fourth!=null&&!cache.accept(new TeamBalanceWire.Reply(next,fourth,BigInteger.TEN),start+TeamBalanceWire.FLIGHT_TIMEOUT),"Timed out reply ignored");
        must(cache.request(start+TeamBalanceWire.FLIGHT_TIMEOUT)!=null,"Retry times out bounded pending request");
        System.out.println("Team hover scope/rate/stale/anonymous/cache and codecs passed");
    }
}
