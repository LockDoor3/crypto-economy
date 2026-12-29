package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.teams.TeamData;
import io.netty.buffer.Unpooled;
import java.util.Map;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Real in-memory NeoForge peers and scoped laptop payload, without a desktop client. */
public final class TeamMembershipGameTest {
    private static final UUID NONE=new UUID(0,0);
    private static void must(boolean condition,String reason){if(!condition)throw new AssertionError(reason);}
    private static String action(MinecraftServer server,ServerPlayer actor,TeamData.Command command,UUID subject,UUID invitation,boolean value){
        return TeamData.apply(server,actor,command,subject,invitation,TeamData.revision(server),value);
    }
    private static void open(GameTestHelper h,ServerPlayer p,net.minecraft.core.BlockPos pos){
        var block=CryptoEconomy.LAPTOP_BLOCK.get();
        var property=(BooleanProperty)block.getStateDefinition().getProperty("open");
        h.getLevel().setBlockAndUpdate(pos,block.defaultBlockState().setValue(property,true));
        p.setPos(pos.getX()+.5,pos.getY(),pos.getZ()+.5);
        LaptopMenu.openLauncher(p,pos);
        must(p.containerMenu instanceof LaptopMenu m&&!m.shop&&m.stillValid(p),"Physical laptop launcher must be valid");
    }
    private static void send(ServerPlayer p,TeamWire.Command command){
        var bytes=new FriendlyByteBuf(Unpooled.buffer());
        try {
            TeamWire.Command.CODEC.encode(bytes,command);
            var decoded=TeamWire.Command.CODEC.decode(bytes);
            must(bytes.readableBytes()==0,"Exact command packet shape");
            NetworkRegistry.handleModdedPayload(p.connection,new ServerboundCustomPayloadPacket(decoded));
        } finally {bytes.release();}
    }

    @SuppressWarnings("unchecked")
    private static void invalidateCache(MinecraftServer server)throws ReflectiveOperationException{
        for(String name:new String[]{"DATA","PUBLISHED"}){
            var field=TeamData.class.getDeclaredField(name);field.setAccessible(true);
            ((Map<MinecraftServer,?>)field.get(null)).remove(server);
        }
    }

    public static void realPeersMembershipAndReload(GameTestHelper h)throws Exception{
        var a=TeamFixturePeer.peer(h,"EcoTeamOwner");
        var b=TeamFixturePeer.peer(h,"EcoTeamFriend");
        var c=TeamFixturePeer.peer(h,"EcoTeamOutsider");
        var server=a.level().getServer(); UUID owner=a.getUUID(),friend=b.getUUID(),outsider=c.getUUID();
        must(TeamData.available(server),"Team world file available");
        must(TeamData.team(server,owner)==null&&TeamData.team(server,friend)==null,"New peers start solo");
        must(!"ok".equals(action(server,a,TeamData.Command.INVITE,owner,NONE,false)),"No self invite");
        must(TeamData.players(server,owner).stream().anyMatch(x->x.id().equals(friend)&&x.eligible()),"Online friend visible and eligible");
        must("ok".equals(action(server,a,TeamData.Command.INVITE,friend,NONE,false)),"Founder invites online peer");
        var team=TeamData.team(server,owner);
        must(team!=null&&team.owner().equals(owner)&&team.sharedResearch()&&!team.sharedBalance(),"Founder and correct defaults");
        var invites=TeamData.invites(server,friend,true);must(invites.size()==1,"Exactly one incoming invite");
        UUID invitation=invites.getFirst().id();
        must(TeamData.invites(server,outsider,true).isEmpty(),"No invite leak to outsider");
        long oldRevision=TeamData.revision(server)-1;
        must(!"ok".equals(TeamData.apply(server,b,TeamData.Command.ACCEPT,NONE,invitation,oldRevision,false)),"Stale accept refused");
        must(!"ok".equals(action(server,c,TeamData.Command.ACCEPT,NONE,invitation,false)),"Outsider cannot accept");
        must("ok".equals(action(server,b,TeamData.Command.ACCEPT,NONE,invitation,false)),"Invitee accepts");
        must(!"ok".equals(action(server,b,TeamData.Command.ACCEPT,NONE,invitation,false)),"Invitation cannot be replayed");
        must(TeamData.team(server,friend).id().equals(team.id())&&TeamData.team(server,friend).members().size()==2,"Same team id/member set");
        must(!"ok".equals(action(server,b,TeamData.Command.SHARE_BALANCE,NONE,NONE,true)),"Only founder can enable balance");
        must(!"ok".equals(action(server,b,TeamData.Command.KICK,owner,NONE,false)),"Member cannot kick owner");
        must(!"ok".equals(action(server,c,TeamData.Command.INVITE,friend,NONE,false)),"Cannot invite current member");
        must("ok".equals(action(server,a,TeamData.Command.SHARE_BALANCE,NONE,NONE,true)),"Founder enables main team balance");
        must(TeamData.team(server,friend).sharedBalance(),"Member sees same wallet setting");
        must("ok".equals(action(server,a,TeamData.Command.SHARE_RESEARCH,NONE,NONE,false)),"Founder can disable research");
        must(TeamData.researchMembers(server,friend).equals(java.util.List.of(friend)),"Personal-only research when disabled");
        // Evict the in-memory registry and load from the actual durable team world file.
        invalidateCache(server);
        var reloaded=TeamData.team(server,friend);
        must(reloaded!=null&&reloaded.id().equals(team.id())&&reloaded.sharedBalance()&&!reloaded.sharedResearch(),"Durable membership/settings reload");
        must(!"ok".equals(action(server,a,TeamData.Command.LEAVE,NONE,NONE,false)),"Owner cannot orphan member group");
        must("ok".equals(action(server,b,TeamData.Command.LEAVE,NONE,NONE,false)),"Member can leave");
        must(TeamData.team(server,friend)==null&&TeamData.team(server,owner).members().equals(java.util.List.of(owner)),"Leave removes only member");
        h.succeed();
    }

    public static void realLaptopSessionScopesInvitation(GameTestHelper h)throws Exception{
        var owner=TeamFixturePeer.peer(h,"EcoWireLeader");
        var friend=TeamFixturePeer.peer(h,"EcoWireFriend");
        var server=owner.level().getServer();
        var pos=h.absolutePos(new net.minecraft.core.BlockPos(1,1,1));
        open(h,owner,pos);
        var menu=(LaptopMenu)owner.containerMenu;
        var stale=new TeamWire.Command(menu.containerId,UUID.randomUUID(),TeamWire.Action.INVITE,friend.getUUID(),NONE,TeamData.revision(server),false);
        send(owner,stale);
        h.runAfterDelay(5,()->{
            must(TeamData.team(server,owner.getUUID())==null&&TeamData.invites(server,friend.getUUID(),true).isEmpty(),"Wrong laptop session cannot invite");
            send(owner,new TeamWire.Command(menu.containerId,menu.achievementSession(),TeamWire.Action.INVITE,friend.getUUID(),NONE,TeamData.revision(server),false));
        });
        h.succeedWhen(()->{
            h.assertTrue(TeamData.invites(server,friend.getUUID(),true).size()==1,"Real scoped packet created invite");
            h.assertTrue(TeamData.team(server,owner.getUUID()).owner().equals(owner.getUUID()),"Authenticated sender is founder");
            var snapshot=TeamFixturePeer.snapshot(owner.getUUID());
            h.assertTrue(snapshot!=null&&snapshot.menu()==menu.containerId&&snapshot.session().equals(menu.achievementSession()),"Native scoped snapshot delivered");
            h.assertTrue(snapshot.members().size()==1&&snapshot.outgoing().size()==1,"Founder scope and outgoing invitation visible");
            var chat=TeamFixturePeer.chat(friend.getUUID());
            h.assertTrue(chat.stream().anyMatch(message->message.getSiblings().stream().filter(child->child.getStyle().getClickEvent() instanceof net.minecraft.network.chat.ClickEvent.RunCommand).count()>=2),"The invited peer actually receives both clickable chat actions");
        });
    }
}
