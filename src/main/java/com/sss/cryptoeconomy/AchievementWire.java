package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.achievement.AchievementRules;
import com.sss.cryptoeconomy.achievement.AchievementSupplyView;
import java.math.BigInteger;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** Owner- and session-scoped, read-only snapshot. No client can grant an earned bit. */
final class AchievementWire {
    private AchievementWire(){}
    private static final String VERSION="1";
    private static final SimpleChannel NET=NetworkRegistry.newSimpleChannel(
        new ResourceLocation(CryptoEconomy.ID,"achievements"),()->VERSION,VERSION::equals,VERSION::equals);
    record Request(int menu,UUID session,UUID nonce){}
    record State(UUID owner,int mask,boolean enabled,int visible){}
    record Reply(UUID nonce,AchievementProgress.Snapshot value){
        private static final BigInteger WIRE_MAX=BigInteger.TEN.pow(100).subtract(BigInteger.ONE);
        private static void amount(FriendlyByteBuf b,BigInteger value){b.writeUtf(value.max(WIRE_MAX.negate()).min(WIRE_MAX).toString(),101);}
        private static BigInteger amount(FriendlyByteBuf b){return new BigInteger(b.readUtf(101));}
        void write(FriendlyByteBuf b){
            b.writeUUID(nonce);b.writeInt(value.mask());b.writeBoolean(value.miningPartial());var s=value.stats();
            amount(b,s.wealth());b.writeLong(s.buildings());amount(b,s.buildingSpent());b.writeLong(s.studied());
            b.writeLong(s.catalogStudied());b.writeLong(s.catalogSize());b.writeLong(s.miningPayouts());amount(b,s.miningUsdt());
            b.writeLong(s.trades());amount(b,s.tradingProfit());amount(b,s.cryptoValue());b.writeBoolean(s.wholeCoin());
            amount(b,s.bestNetWin());b.writeLong(s.minimumGameRounds());amount(b,s.minimumGameBestNetWin());amount(b,s.bestWinMultiplierHundredths());amount(b,s.gamblingTurnover());
            // Legacy clients never send a marked nonce, so they receive the exact old prefix.
            if(AchievementSupplyView.supports(nonce)){
                var supply=value.supply();b.writeBoolean(supply.known());
                if(supply.known()){b.writeUtf(supply.symbol(),16);b.writeVarInt(supply.basisPoints());}
            }
        }
        static Reply read(FriendlyByteBuf b){
            var nonce=b.readUUID();int mask=b.readInt();boolean partial=b.readBoolean();
            var stats=new AchievementRules.Stats(amount(b),b.readLong(),amount(b),b.readLong(),
                b.readLong(),b.readLong(),b.readLong(),amount(b),b.readLong(),amount(b),amount(b),b.readBoolean(),amount(b),b.readLong(),
                amount(b),amount(b),amount(b));
            var supply=AchievementSupplyView.unknown();
            if(AchievementSupplyView.supports(nonce)&&b.isReadable()&&b.readBoolean())
                supply=new AchievementSupplyView(b.readUtf(16),b.readVarInt(),true);
            return new Reply(nonce,new AchievementProgress.Snapshot(mask,stats,partial,supply));
        }
    }
    private static final java.util.Map<ServerPlayer,Integer> LAST_REQUEST=new java.util.WeakHashMap<>();
    static void init(){
        NET.messageBuilder(Request.class,0,NetworkDirection.PLAY_TO_SERVER)
            .encoder((r,b)->{b.writeVarInt(r.menu);b.writeUUID(r.session);b.writeUUID(r.nonce);})
            .decoder(b->new Request(b.readVarInt(),b.readUUID(),b.readUUID()))
            .consumerMainThread((r,c)->{
                var p=c.get().getSender();if(p==null||!(p.containerMenu instanceof LaptopMenu m)||m.shop
                    ||m.containerId!=r.menu||!m.achievementSession().equals(r.session)||!m.stillValid(p)||!AchievementSettings.enabled())return;
            int tick=p.level().getServer().getTickCount();var prior=LAST_REQUEST.get(p);
            if(prior!=null&&tick-prior<20)return;
            LAST_REQUEST.put(p,tick);
            AchievementProgress.refresh(p,s->{
                if(p.containerMenu==m&&m.stillValid(p)&&AchievementSettings.enabled())NET.send(PacketDistributor.PLAYER.with(()->p),new Reply(r.nonce,s));
            });
            }).add();
        NET.messageBuilder(State.class,1,NetworkDirection.PLAY_TO_CLIENT)
            .encoder((r,b)->{b.writeUUID(r.owner);b.writeInt(r.mask);b.writeBoolean(r.enabled);b.writeByte(r.visible);})
            .decoder(b->new State(b.readUUID(),b.readInt(),b.readBoolean(),b.readUnsignedByte()))
            .consumerMainThread((r,c)->Client.state(r)).add();
        NET.messageBuilder(Reply.class,2,NetworkDirection.PLAY_TO_CLIENT)
            .encoder(Reply::write).decoder(Reply::read).consumerMainThread((r,c)->Client.reply(r)).add();
    }
    static void sync(ServerPlayer p,AchievementProgress.State s){NET.send(PacketDistributor.PLAYER.with(()->p),new State(p.getUUID(),s.earned(),s.enabled(),s.visible()));}
    static void request(LaptopMenu m,UUID nonce){Client.request(new Request(m.containerId,m.achievementSession(),nonce));}
    private static class Client{
        static void request(Request r){NET.sendToServer(r);}
        static void state(State r){AchievementClientState.accept(r);}
        static void reply(Reply r){AchievementClientState.accept(r);}
    }
}
