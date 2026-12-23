package com.sss.mining;

import java.math.BigDecimal;
import java.time.Instant;
import net.minecraft.server.MinecraftServer;
import net.minecraft.nbt.CompoundTag;

// Quotes only. Settlement goes through Payout.
final class Exchange {
    private static long refreshed=Long.MIN_VALUE;
    private static MinecraftServer last;
    private static CompoundTag prices=new CompoundTag();
    static CompoundTag prices(MinecraftServer server){
        long now=server.overworld().getGameTime();
        if(server==last&&now>=refreshed&&now-refreshed<100)return prices.copy();
        refreshed=now;last=server;prices=new CompoundTag();
        try{
            String pkg="com.sss.cryptoexchange.economy.";
            var get=Class.forName(pkg+"EconomyLifecycle").getDeclaredMethod("get",MinecraftServer.class);
            get.setAccessible(true);
            Object world=get.invoke(null,server);
            if(world==null)return prices.copy();
            var field=world.getClass().getDeclaredField("markets");
            field.setAccessible(true);
            Object market=field.get(world);
            var asset=Class.forName(pkg+"MarketAsset");
            var quote=market.getClass().getMethod("quote",asset,Instant.class);
            for(String coin:Rules.COINS){
                Object q=quote.invoke(market,asset.getField(coin).get(null),Instant.now());
                if(q!=null)prices.putString(coin,((BigDecimal)q.getClass().getMethod("price").invoke(q)).toPlainString());
            }
        }catch(ReflectiveOperationException|RuntimeException ignored){/* no current quote */}
        return prices.copy();
    }
}