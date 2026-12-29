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
        }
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
