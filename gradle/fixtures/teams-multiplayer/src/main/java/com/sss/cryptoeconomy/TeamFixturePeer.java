package com.sss.cryptoeconomy;

import com.mojang.authlib.GameProfile;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import java.util.Map;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Real in-memory authenticated play connection; no actual network or graphical window. */
public final class TeamFixturePeer {
    private TeamFixturePeer(){}
    private static final Map<UUID,TeamWire.Snapshot> SNAPSHOTS=new HashMap<>();
    private static final Map<UUID,TeamBalanceWire.Reply> BALANCES=new HashMap<>();
    static TeamBalanceWire.Reply balance(UUID viewer){return BALANCES.get(viewer);}
    private static final Map<UUID,List<Component>> CHAT=new HashMap<>();
    static TeamWire.Snapshot snapshot(UUID viewer){return SNAPSHOTS.get(viewer);}
    public static List<Component> chat(UUID viewer){return List.copyOf(CHAT.getOrDefault(viewer,List.of()));}
    private static void capture(UUID viewer,Packet<?> pkt){
        if(pkt instanceof ClientboundSystemChatPacket chat){
            CHAT.computeIfAbsent(viewer,ignored->new ArrayList<>()).add(chat.content());
        }else if(pkt instanceof ClientboundCustomPayloadPacket custom&&custom.payload() instanceof TeamWire.Snapshot snapshot){
            var bytes=new FriendlyByteBuf(Unpooled.buffer());
            try{
                TeamWire.Snapshot.CODEC.encode(bytes,snapshot);
                var decoded=TeamWire.Snapshot.CODEC.decode(bytes);
                if(bytes.readableBytes()!=0)throw new AssertionError("Snapshot codec left trailing bytes");
                SNAPSHOTS.put(viewer,decoded);
            }finally{bytes.release();}
        }else if(pkt instanceof ClientboundCustomPayloadPacket custom&&custom.payload() instanceof TeamBalanceWire.Reply reply){
            var bytes=new FriendlyByteBuf(Unpooled.buffer());
            try{
                TeamBalanceWire.Reply.CODEC.encode(bytes,reply);
                var decoded=TeamBalanceWire.Reply.CODEC.decode(bytes);
                if(bytes.readableBytes()!=0)throw new AssertionError("Hover balance codec left trailing bytes");
                BALANCES.put(viewer,decoded);
            }finally{bytes.release();}
        }
    }
    /** Advance one setting's durable clock in this isolated fixture without waiting a real minute. */
    @SuppressWarnings("unchecked")
    public static void expireSettingCooldown(net.minecraft.server.MinecraftServer server,UUID owner,boolean research)throws Exception{
        var data=com.sss.cryptoeconomy.teams.TeamData.get(server);
        var registryField=data.getClass().getDeclaredField("registry");registryField.setAccessible(true);
        var registry=registryField.get(data);
        var groupsField=registry.getClass().getDeclaredField("groups");groupsField.setAccessible(true);
        var groups=(Map<UUID,Object>)groupsField.get(registry);
        var team=com.sss.cryptoeconomy.teams.TeamData.team(server,owner);
        if(team==null||!team.owner().equals(owner))throw new AssertionError("Fixture owner required");
        var old=groups.get(team.id());var type=old.getClass();
        var ctor=type.getDeclaredConstructor(UUID.class,UUID.class,boolean.class,boolean.class,Map.class,long.class,long.class);ctor.setAccessible(true);
        var members=type.getDeclaredMethod("members");members.setAccessible(true);
        var researchTime=type.getDeclaredMethod("researchChangedAt");researchTime.setAccessible(true);
        var balanceTime=type.getDeclaredMethod("balanceChangedAt");balanceTime.setAccessible(true);
        long oldEnough=System.currentTimeMillis()-60_000L;
        groups.put(team.id(),ctor.newInstance(team.id(),owner,team.sharedResearch(),team.sharedBalance(),members.invoke(old),
                research?oldEnough:(long)researchTime.invoke(old),research?(long)balanceTime.invoke(old):oldEnough));
    }
    public static ServerPlayer peer(GameTestHelper h,String name)throws Exception {
        var server=h.getLevel().getServer();
        var profile=new GameProfile(UUID.randomUUID(),name);
        var info=ClientInformation.createDefault();
        var p=new ServerPlayer(server,h.getLevel(),profile,info);
        var connection=new Connection(PacketFlow.SERVERBOUND){
            @Override public boolean isMemoryConnection(){return true;}
            @Override public void send(Packet<?> pkt){capture(p.getUUID(),pkt);}
            @Override public void send(Packet<?> pkt,ChannelFutureListener listener){capture(p.getUUID(),pkt);}
            @Override public void send(Packet<?> pkt,ChannelFutureListener listener,boolean flush){capture(p.getUUID(),pkt);}
        };
        var embedded=new EmbeddedChannel(false,false);
        Connection.configureInMemoryPipeline(embedded.pipeline(),PacketFlow.SERVERBOUND);
        connection.configurePacketHandler(embedded.pipeline());
        embedded.register();
        NetworkRegistry.configureMockConnection(connection);
        var type=ConnectionType.NEOFORGE;
        connection.setupOutboundProtocol(GameProtocols.CLIENTBOUND_TEMPLATE.bind(RegistryFriendlyByteBuf.decorator(server.registryAccess(),type)));
        server.getPlayerList().placeNewPlayer(connection,p,new CommonListenerCookie(profile,0,info,false,type));
        if(server.getPlayerList().getPlayer(p.getUUID())!=p)throw new AssertionError("Native play peer not registered");
        return p;
    }
}
