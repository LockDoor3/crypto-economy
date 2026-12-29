package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.achievement.AchievementRules;
import com.sss.cryptoeconomy.achievement.AchievementSupplyView;
import java.math.BigInteger;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Owner- and session-scoped, read-only snapshot. No client can grant an earned bit. */
final class AchievementWire {
    private AchievementWire(){}
    static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> id(String key){
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"achievement/"+key));
    }
    record Request(int menu,UUID session,UUID nonce) implements CustomPacketPayload {
        static final Type<Request> TYPE=id("request");
        static final StreamCodec<FriendlyByteBuf,Request> CODEC=StreamCodec.ofMember(
            (v,b)->{b.writeVarInt(v.menu);b.writeUUID(v.session);b.writeUUID(v.nonce);},
            b->new Request(b.readVarInt(),b.readUUID(),b.readUUID()));
        public Type<Request> type(){return TYPE;}
    }
    record State(UUID owner,int mask,boolean enabled,int visible) implements CustomPacketPayload {
        static final Type<State> TYPE=id("state");
        static final StreamCodec<FriendlyByteBuf,State> CODEC=StreamCodec.ofMember(
            (v,b)->{b.writeUUID(v.owner);b.writeInt(v.mask);b.writeBoolean(v.enabled);b.writeByte(v.visible);},
            b->new State(b.readUUID(),b.readInt(),b.readBoolean(),b.readUnsignedByte()));
        public Type<State> type(){return TYPE;}
    }
    record Reply(UUID nonce,AchievementProgress.Snapshot value) implements CustomPacketPayload {
        static final Type<Reply> TYPE=id("reply");
        static final StreamCodec<FriendlyByteBuf,Reply> CODEC=StreamCodec.ofMember(Reply::write,Reply::read);
        public Type<Reply> type(){return TYPE;}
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
    static void init(IEventBus bus){bus.addListener(AchievementWire::register);}
    private static void register(RegisterPayloadHandlersEvent e){
        var registrar=e.registrar("1");
        registrar.playToServer(Request.TYPE,Request.CODEC,(r,c)->{
            if(!(c.player() instanceof ServerPlayer p)||!(p.containerMenu instanceof LaptopMenu m)||m.shop
                ||m.containerId!=r.menu||!m.achievementSession().equals(r.session)||!m.stillValid(p)||!AchievementSettings.enabled())return;
            int tick=p.level().getServer().getTickCount();var prior=LAST_REQUEST.get(p);
            if(prior!=null&&tick-prior<20)return;
            LAST_REQUEST.put(p,tick);
            AchievementProgress.refresh(p,s->{
                if(p.containerMenu==m&&m.stillValid(p)&&AchievementSettings.enabled())PacketDistributor.sendToPlayer(p,new Reply(r.nonce,s));
            });
        });
        registrar.playToClient(State.TYPE,State.CODEC,(payload,c)->Client.state(payload));
        registrar.playToClient(Reply.TYPE,Reply.CODEC,(payload,c)->Client.reply(payload));
    }
    static void sync(ServerPlayer p,AchievementProgress.State s){PacketDistributor.sendToPlayer(p,new State(p.getUUID(),s.earned(),s.enabled(),s.visible()));}
    static void request(LaptopMenu m,UUID nonce){Client.request(new Request(m.containerId,m.achievementSession(),nonce));}
    private static class Client{
        static void request(Request r){net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(r);}
        static void state(State r){AchievementClientState.accept(r);}
        static void reply(Reply r){AchievementClientState.accept(r);}
    }
}
