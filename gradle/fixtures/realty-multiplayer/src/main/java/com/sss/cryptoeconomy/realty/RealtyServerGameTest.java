package com.sss.cryptoeconomy.realty;
import net.minecraft.gametest.framework.*;
import net.minecraftforge.gametest.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import java.math.BigInteger;
import java.util.*;
import com.sss.cryptoexchange.economy.*;
@GameTestHolder("crypto_economy")
@PrefixGameTestTemplate(false)
public class RealtyServerGameTest {
    private static final Map<UUID,Map<UUID,RealtyMultiplayer.Reply>> replies=new HashMap<>();
    private static void accept(UUID player,net.minecraft.network.protocol.Packet<?> pkt){
        if(pkt instanceof net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket r && r.getIdentifier().toString().equals("crypto_economy:realty")){
            var b=r.getData();try{if(b.readVarInt()!=1)throw new AssertionError("Wrong reply");var id=b.readUUID();
                replies.computeIfAbsent(player,k->new HashMap<>()).put(id,new RealtyMultiplayer.Reply(id,b.readBoolean(),b.readByteArray(RealtyMultiplayer.SERVER_MAX)));
            }finally{b.release();}
        }
    }
    private static UUID rpc(net.minecraft.server.level.ServerPlayer p,RealtyMultiplayer.Op op,java.util.function.Consumer<net.minecraft.network.FriendlyByteBuf> body){
        var id=UUID.randomUUID();var req=new RealtyMultiplayer.Req(id,op,RealtyMultiplayer.bytes(body,RealtyMultiplayer.CLIENT_MAX));
        var packet=RealtyMultiplayer.NET.toVanillaPacket(req,net.minecraftforge.network.NetworkDirection.PLAY_TO_SERVER);
        if(!net.minecraftforge.network.NetworkHooks.onCustomPayload((net.minecraftforge.network.ICustomPacket<?>)packet,p.connection.connection))
            throw new AssertionError("Forge did not dispatch "+op);
        return id;
    }
    // Forge 47 injects channel filters; unlike vanilla's mock we register a real in-memory Netty pipeline.
    static net.minecraft.server.level.ServerPlayer peer(GameTestHelper h,String name)throws Exception{
        var server=h.getLevel().getServer();
        var p=new net.minecraft.server.level.ServerPlayer(server,h.getLevel(),new com.mojang.authlib.GameProfile(UUID.randomUUID(),name));
        var connection=new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND){
            @Override public boolean isMemoryConnection(){return true;}
            @Override public void send(net.minecraft.network.protocol.Packet<?> pkt){accept(p.getUUID(),pkt);}
            @Override public void send(net.minecraft.network.protocol.Packet<?> pkt,net.minecraft.network.PacketSendListener listener){accept(p.getUUID(),pkt);}
        };
        var embedded=new io.netty.channel.embedded.EmbeddedChannel(false,false);embedded.pipeline().addLast("packet_handler",connection);embedded.register();
        net.minecraftforge.network.NetworkHooks.registerServerLoginChannel(connection,new net.minecraft.network.protocol.handshake.ClientIntentionPacket("localhost",0,net.minecraft.network.ConnectionProtocol.LOGIN));
        connection.setProtocol(net.minecraft.network.ConnectionProtocol.PLAY);
        server.getPlayerList().placeNewPlayer(connection,p);return p;
    }
    @GameTest(template="empty",timeoutTicks=300)
    public static void ownerBuild(GameTestHelper h) throws Exception {
        var p=peer(h,"EcoOwner");var peer=peer(h,"EcoViewer");
        var home=h.absolutePos(new BlockPos(1,1,1));var target=h.absolutePos(new BlockPos(5,1,4));
        p.setPos(home.getX()+.5,home.getY(),home.getZ()+.5);peer.setPos(home.getX()+.5,home.getY(),home.getZ()+.5);
        var server=p.server;var owner=p.getUUID();
        if(!RealtyAccess.supported(p)||!RealtyAccess.supported(peer))throw new AssertionError("Server peers must be supported");
        if(!GameWallet.change(server,owner,UUID.randomUUID(),BigInteger.ZERO,BigInteger.valueOf(5000000L)))throw new AssertionError("Fixture funding");
        var gate=RealtyAccess.status(p);if(!gate.unlocked()&&!RealtyAccess.confirm(p,gate.priceCents()).status().unlocked())throw new AssertionError("Real access");
        var src=new LitematicReader.Blueprint("House",List.of(new LitematicReader.Cell(BlockPos.ZERO,Blocks.WATER.defaultBlockState())));
        var bp=RealtyGridTransfer.decode(RealtyGridTransfer.encode(src,RealtyLimits.snapshot()),"House",RealtyLimits.snapshot());
        var offer=RealtyBuild.bindOriginal(p,RealtyBuild.beginOffer(p,p.position()),bp);
        if(offer==null||RealtyBuild.currentOffer(peer,offer))throw new AssertionError("Offer ownership");
        p.serverLevel().setBlockAndUpdate(target.below(),Blocks.STONE.defaultBlockState());p.serverLevel().setBlockAndUpdate(target,Blocks.AIR.defaultBlockState());
        var cells=RealtyPose.transform(bp,target,0,false);var speed=RealtySpeed.NORMAL;
        var q=RealtyBuild.preflight(p,offer,target,cells,speed,false,false,List.of());if(q.blocked())throw new AssertionError("Survey: "+q.error());
        var id=UUID.randomUUID();var result=RealtyBuild.start(p,offer,target,id,cells,speed,false,false,List.of(),q.quote(),"House");
        if(!result.accepted())throw new AssertionError("Start: "+result.code());
        if(RealtyBuild.orders(peer).stream().anyMatch(o->o.id().equals(id)))throw new AssertionError("Peer history");
        h.succeedWhen(()->{h.assertTrue(p.serverLevel().getBlockState(target).is(Blocks.WATER),"Owner construction advances");
           h.assertTrue(RealtyBuild.orders(p).stream().anyMatch(o->o.id().equals(id)&&o.placed()==1),"Server-owned receipt");});
    }

    @GameTest(template="empty",batch="realty_packet_test",timeoutTicks=360)
    public static void laptopRoute(GameTestHelper h)throws Exception{laptopRoute(h,0);}
    @GameTest(template="empty",batch="realty_packet_chest",timeoutTicks=360)
    public static void laptopEmptyReplacement(GameTestHelper h)throws Exception{laptopRoute(h,1);}
    @GameTest(template="empty",batch="realty_packet_bed",timeoutTicks=400)
    public static void laptopWhiteBed(GameTestHelper h)throws Exception{laptopRoute(h,2);}
    private static void laptopRoute(GameTestHelper h,int kind)throws Exception{
        boolean container=kind!=0;
        var p=peer(h,"EcoBuilder");var peer=peer(h,"EcoReader");var server=p.server;var level=h.getLevel();var owner=p.getUUID();
        var home=h.absolutePos(new BlockPos(1,1,1));var target=h.absolutePos(new BlockPos(5,1,4));p.setPos(home.getX()+1.5,home.getY(),home.getZ()+.5);
        peer.setPos(home.getX()+2,home.getY(),home.getZ()+.5);
        var laptop=net.minecraftforge.registries.ForgeRegistries.BLOCKS.getValue(new net.minecraft.resources.ResourceLocation("crypto_economy:laptop"));
        var open=(net.minecraft.world.level.block.state.properties.BooleanProperty)laptop.getStateDefinition().getProperty("open");
        level.setBlockAndUpdate(home,laptop.defaultBlockState().setValue(open,true));
        com.sss.cryptoeconomy.RealtyFixtureLaptop.open(p,home);
        if(!RealtyMultiplayer.mayUseOrders(p)||RealtyMultiplayer.mayUseOrders(peer))throw new AssertionError("Laptop session scope");
        if(!GameWallet.change(server,owner,UUID.randomUUID(),BigInteger.ZERO,BigInteger.valueOf(5000000L)))throw new AssertionError("Fixture funding");
        var gate=RealtyAccess.status(p);if(!gate.unlocked()&&!RealtyAccess.confirm(p,gate.priceCents()).status().unlocked())throw new AssertionError("Real access");
        level.setBlockAndUpdate(target.below(),Blocks.STONE.defaultBlockState());level.setBlockAndUpdate(target,(container?Blocks.CHEST:Blocks.AIR).defaultBlockState());
        var geometry=new ArrayList<LitematicReader.Cell>();geometry.add(new LitematicReader.Cell(BlockPos.ZERO,Blocks.WATER.defaultBlockState()));
        if(kind==2){RealtyFurnitureGameTest.bed(level,target,Blocks.WHITE_BED);geometry.add(new LitematicReader.Cell(new BlockPos(1,0,0),Blocks.WATER.defaultBlockState()));}
        var src=new LitematicReader.Blueprint("Wire house",geometry);
        var data=RealtyGridTransfer.encode(src,RealtyLimits.snapshot());
        class Route{
            int step=0;UUID waiting,token,ticket;
            void next(){
                var rr=waiting==null?null:replies.getOrDefault(owner,new HashMap<>()).remove(waiting);
                if(waiting!=null&&rr==null)return;if(rr!=null&&!rr.ok())throw new AssertionError("Rejected stage "+step);
                waiting=null;var b=rr==null?null:RealtyMultiplayer.read(rr.body());
                try{switch(step++){
                    case 0->waiting=rpc(p,RealtyMultiplayer.Op.BEGIN,out->{out.writeUtf("Wire house",96);out.writeVarInt(data.length);});
                    case 1->{token=b.readUUID();waiting=rpc(p,RealtyMultiplayer.Op.CHUNK,out->{out.writeUUID(token);out.writeVarInt(0);out.writeBytes(data);});}
                    case 2->waiting=rpc(p,RealtyMultiplayer.Op.SEAL,out->out.writeUUID(token));
                    case 3->{p.closeContainer();waiting=rpc(p,RealtyMultiplayer.Op.QUOTE,out->{out.writeUUID(token);new RealtyMultiplayer.Placement(target,0,false,RealtySpeed.NORMAL,container,container,Set.of()).write(out);});}
                    case 4->{ticket=b.readUUID();boolean afford=b.readBoolean(),blocked=b.readBoolean();var q=RealtyWireView.quote(b);b.readInt();var obstruction=RealtyWireView.blocker(b);
                        if(!afford||blocked||q.blocks()!=geometry.size()||q.replacement()!=(container?10*geometry.size():0))throw new AssertionError("Quote "+afford+"/"+blocked+"/"+obstruction);
                        waiting=rpc(p,RealtyMultiplayer.Op.START,out->{out.writeUUID(token);out.writeUUID(ticket);});}
                    case 5->{if(!b.readBoolean())throw new AssertionError("Refused "+b.readUtf(64));}
                    default->{if(!level.getBlockState(target).is(Blocks.WATER) || kind==2 && !level.getBlockState(target.east()).is(Blocks.WATER))return;
                        if(RealtyBuild.orders(peer).stream().anyMatch(o->o.id().equals(ticket)))throw new AssertionError("Peer history");
                        h.succeed();}
                }}finally{if(b!=null)b.release();}
            }
        }
        var route=new Route();h.onEachTick(route::next);
    }
}
