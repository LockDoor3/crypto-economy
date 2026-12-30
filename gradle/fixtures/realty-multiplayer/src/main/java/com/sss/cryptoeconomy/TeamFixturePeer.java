package com.sss.cryptoeconomy;

import java.util.UUID;
import java.util.Map;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.gametest.framework.GameTestHelper;

/** Native in-memory play peer copied from the version's proven RealtyServerGameTest pipeline. */
public final class TeamFixturePeer {
    private TeamFixturePeer(){}
    private static final Map<UUID,List<Component>> CHAT=new HashMap<>();
    public static List<Component> chat(UUID viewer){return List.copyOf(CHAT.getOrDefault(viewer,List.of()));}
    private static void capture(UUID viewer,Packet<?> pkt){
        if(pkt instanceof ClientboundSystemChatPacket chat)CHAT.computeIfAbsent(viewer,ignored->new ArrayList<>()).add(chat.content());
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
    @SuppressWarnings("unchecked")
    public static net.minecraft.server.level.ServerPlayer peer(GameTestHelper h,String name)throws Exception{
        var server=h.getLevel().getServer();var profile=new com.mojang.authlib.GameProfile(UUID.randomUUID(),name);
        var info=net.minecraft.server.level.ClientInformation.createDefault();
        var p=new net.minecraft.server.level.ServerPlayer(server,h.getLevel(),profile,info);
        var connection=new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND){
            @Override public boolean isMemoryConnection(){return true;}
            @Override public void send(net.minecraft.network.protocol.Packet<?> pkt){capture(p.getUUID(),pkt);}
            @Override public void send(net.minecraft.network.protocol.Packet<?> pkt,net.minecraft.network.PacketSendListener listener){capture(p.getUUID(),pkt);}
            @Override public void send(net.minecraft.network.protocol.Packet<?> pkt,net.minecraft.network.PacketSendListener listener,boolean flush){capture(p.getUUID(),pkt);}
        };
        var embedded=new io.netty.channel.embedded.EmbeddedChannel(false,false);
        net.minecraft.network.Connection.configureInMemoryPipeline(embedded.pipeline(),net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        connection.configurePacketHandler(embedded.pipeline());embedded.register();
        // A GameTest peer has no graphical client negotiation. Supply precisely the registered play capabilities.
        var f=net.neoforged.neoforge.network.registration.NetworkRegistry.class.getDeclaredField("PAYLOAD_REGISTRATIONS");f.setAccessible(true);
        var regs=(Map<net.minecraft.network.ConnectionProtocol,Map<net.minecraft.resources.ResourceLocation,net.neoforged.neoforge.network.registration.PayloadRegistration<?>>>)f.get(null);
        var negotiated=new HashMap<net.minecraft.resources.ResourceLocation,net.neoforged.neoforge.network.registration.NetworkChannel>();
        for(var e:regs.get(net.minecraft.network.ConnectionProtocol.PLAY).entrySet()) negotiated.put(e.getKey(),new net.neoforged.neoforge.network.registration.NetworkChannel(e.getKey(),e.getValue().version()));
        var setup=new net.neoforged.neoforge.network.registration.NetworkPayloadSetup(Map.of(net.minecraft.network.ConnectionProtocol.PLAY,negotiated));
        var type=net.neoforged.neoforge.network.connection.ConnectionType.NEOFORGE;
        // NeoForge moved these channel attributes out of NetworkRegistry after 21.1.1.
        try {
            var attrs=Class.forName("net.neoforged.neoforge.network.registration.ChannelAttributes");
            attrs.getMethod("setPayloadSetup",net.minecraft.network.Connection.class,net.neoforged.neoforge.network.registration.NetworkPayloadSetup.class).invoke(null,connection,setup);
            attrs.getMethod("setConnectionType",net.minecraft.network.Connection.class,net.neoforged.neoforge.network.connection.ConnectionType.class).invoke(null,connection,type);
        } catch (ClassNotFoundException oldLoader) {
            var registry=net.neoforged.neoforge.network.registration.NetworkRegistry.class;
            var setupAttr=registry.getDeclaredField("ATTRIBUTE_PAYLOAD_SETUP"); setupAttr.setAccessible(true);
            var typeAttr=registry.getDeclaredField("ATTRIBUTE_CONNECTION_TYPE"); typeAttr.setAccessible(true);
            embedded.attr((io.netty.util.AttributeKey<net.neoforged.neoforge.network.registration.NetworkPayloadSetup>)setupAttr.get(null)).set(setup);
            embedded.attr((io.netty.util.AttributeKey<net.neoforged.neoforge.network.connection.ConnectionType>)typeAttr.get(null)).set(type);
        }
        connection.setupOutboundProtocol(net.minecraft.network.protocol.game.GameProtocols.CLIENTBOUND_TEMPLATE.bind(net.minecraft.network.RegistryFriendlyByteBuf.decorator(server.registryAccess(),type)));
        server.getPlayerList().placeNewPlayer(connection,p,new net.minecraft.server.network.CommonListenerCookie(profile,0,info,false,type));return p;
    }
}
