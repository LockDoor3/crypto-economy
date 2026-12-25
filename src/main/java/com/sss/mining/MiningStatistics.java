package com.sss.mining;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Read-only portfolio estimates; no financial operation uses these values. Server-thread only. */
public final class MiningStatistics {
    private static final Map<MinecraftServer, Map<Rig, Active>> ACTIVE = new WeakHashMap<>();
    private MiningStatistics() {}

    public record Summary(BigDecimal tenSeconds, BigDecimal hourly, BigDecimal totalMined) {}
    private static final class Active {
        long tick, hash;
        int coin;
        UUID recipient;
    }

    static void observe(MinecraftServer server, Rig rig, long hash){
        if(server==null||hash<=0||rig.recipient==null)return;
        var active=ACTIVE.computeIfAbsent(server,s->new WeakHashMap<>()).computeIfAbsent(rig,r->new Active());
        active.tick=server.overworld().getGameTime();
        active.recipient=rig.recipient;
        active.coin=rig.coin;
        active.hash=hash;
    }

    /** Legacy paid coin checkpoints prove a first payout without pretending to know its old USDT quote. */
    public static boolean hasConfirmedPayout(ServerPlayer player){
        return Claims.get(player.level().getServer()).hasConfirmedPayout(player.getUUID());
    }

    public static Summary forPlayer(ServerPlayer player){
        MinecraftServer server=player.level().getServer();
        UUID user=player.getUUID();
        long now=server.overworld().getGameTime();
        var live=ACTIVE.get(server);
        long[] hash=new long[Rules.COINS.length];
        if(live!=null&&com.sss.cryptoeconomy.MiningPayoutSettings.enabled()){
            for(var entry:live.entrySet()){
                var rig=entry.getKey();
                var active=entry.getValue();
                if(rig==null||rig.isRemoved()||rig.status!=5||active.tick<now-1||active.tick>now
                        ||!user.equals(active.recipient)||!user.equals(rig.recipient)||active.coin!=rig.coin)continue;
                int coin=active.coin;
                hash[coin]=hash[coin]>Long.MAX_VALUE-active.hash?Long.MAX_VALUE:hash[coin]+active.hash;
            }
        }
        var prices=Exchange.prices(server);
        var claims=Claims.get(server);
        BigDecimal hourly=BigDecimal.ZERO,total=BigDecimal.ZERO;
        boolean unknownRate=false,unknownTotal=false;
        for(int i=0;i<Rules.COINS.length;i++){
            String asset=Rules.COINS[i];
            BigDecimal mined=claims.totalMined(user,asset);
            if(hash[i]<=0&&mined.signum()==0)continue;
            BigDecimal price=Rig.decimal(prices.getStringOr(asset,""));
            if(price.signum()<=0){
                unknownRate|=hash[i]>0;
                unknownTotal|=mined.signum()>0;
                continue;
            }
            if(hash[i]>0)hourly=hourly.add(Yield.hourly(Rules.rate(i),hash[i]).multiply(price));
            if(mined.signum()>0)total=total.add(mined.multiply(price));
        }
        return new Summary(unknownRate?null:hourly.divide(BigDecimal.valueOf(360),MathContext.DECIMAL128),
            unknownRate?null:hourly,unknownTotal?null:total);
    }
}