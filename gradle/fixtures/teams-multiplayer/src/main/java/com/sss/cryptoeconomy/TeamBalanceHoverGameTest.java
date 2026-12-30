package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.teams.TeamData;
import com.sss.cryptoexchange.economy.EconomyLifecycle;
import com.sss.cryptoexchange.economy.GameWallet;
import com.sss.cryptoexchange.economy.WorldEconomy;
import io.netty.buffer.Unpooled;
import java.math.BigInteger;
import java.util.UUID;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

public final class TeamBalanceHoverGameTest {
    private static final UUID NONE=new UUID(0,0);
    private static void must(boolean condition,String name){if(!condition)throw new AssertionError(name);}
    private static BigInteger cents(long n){return BigInteger.valueOf(n);}
    private static String action(MinecraftServer server,ServerPlayer actor,TeamData.Command command,UUID subject,UUID invitation,boolean value){
        if(command==TeamData.Command.INVITE&&TeamData.team(server,actor.getUUID())==null)
            return TeamData.apply(server,actor,TeamData.Command.CREATE_INVITE,subject,invitation,TeamData.revision(server),true,false);
        return TeamData.apply(server,actor,command,subject,invitation,TeamData.revision(server),value);
    }
    private static LaptopMenu open(GameTestHelper h,ServerPlayer player){
        var pos=h.absolutePos(new net.minecraft.core.BlockPos(1,1,1));
        var block=CryptoEconomy.LAPTOP_BLOCK.get();var property=(BooleanProperty)block.getStateDefinition().getProperty("open");
        h.getLevel().setBlockAndUpdate(pos,block.defaultBlockState().setValue(property,true));
        player.setPos(pos.getX()+.5,pos.getY(),pos.getZ()+.5);
        LaptopMenu.openLauncher(player,pos);
        must(player.containerMenu instanceof LaptopMenu m&&!m.shop&&m.stillValid(player),"Native laptop menu");
        return (LaptopMenu)player.containerMenu;
    }
    private static UUID request(ServerPlayer viewer,LaptopMenu menu,ServerPlayer target){
        var token=UUID.randomUUID();
        send(viewer,new TeamBalanceWire.Request(menu.containerId,menu.achievementSession(),target.getUUID(),token));
        return token;
    }
    private static void send(ServerPlayer viewer,TeamBalanceWire.Request wire){
        var bytes=new FriendlyByteBuf(Unpooled.buffer());
        try{
            TeamBalanceWire.Request.CODEC.encode(bytes,wire);
            var decoded=TeamBalanceWire.Request.CODEC.decode(bytes);
            must(bytes.readableBytes()==0&&wire.equals(decoded),"Native hover exact request shape");
            NetworkRegistry.handleModdedPayload(viewer.connection,new ServerboundCustomPayloadPacket(decoded));
        }finally{bytes.release();}
    }
    private static TeamBalanceWire.Reply reply(GameTestHelper h,ServerPlayer viewer,UUID token,LaptopMenu menu,ServerPlayer target){
        var value=TeamFixturePeer.balance(viewer.getUUID());
        h.assertTrue(value!=null&&token.equals(value.requestId()),"Wait for exact hover reply");
        h.assertTrue(value.scope().owner().equals(viewer.getUUID())&&value.scope().target().equals(target.getUUID())
                &&value.scope().menu()==menu.containerId&&value.scope().session().equals(menu.achievementSession()),"Reply must bind owner, target, menu and session");
        return value;
    }
    public static void nativeHoverPrivacy(GameTestHelper h)throws Exception{
        var leader=TeamFixturePeer.peer(h,"HoverFounder");var target=TeamFixturePeer.peer(h,"HoverPrivate");
        var member=TeamFixturePeer.peer(h,"HoverMember");var outsider=TeamFixturePeer.peer(h,"HoverOutsider");
        var publicViewer=TeamFixturePeer.peer(h,"HoverPublic");
        var server=leader.level().getServer();
        must(GameWallet.change(server,leader.getUUID(),UUID.randomUUID(),BigInteger.ZERO,cents(1000)),"Founder seed");
        must(GameWallet.change(server,target.getUUID(),UUID.randomUUID(),BigInteger.ZERO,cents(1234)),"Target seed");
        must("ok".equals(action(server,leader,TeamData.Command.INVITE,target.getUUID(),NONE,false)),"Invite target");
        must("ok".equals(action(server,target,TeamData.Command.ACCEPT,NONE,TeamData.invites(server,target.getUUID(),true).getFirst().id(),false)),"Target accepts");
        must("ok".equals(action(server,leader,TeamData.Command.INVITE,member.getUUID(),NONE,false)),"Invite teammate");
        must("ok".equals(action(server,member,TeamData.Command.ACCEPT,NONE,TeamData.invites(server,member.getUUID(),true).getFirst().id(),false)),"Member accepts");
        must("ok".equals(action(server,outsider,TeamData.Command.INVITE,publicViewer.getUUID(),NONE,false)),"Outsider is founder of another group");
        must("ok".equals(action(server,publicViewer,TeamData.Command.ACCEPT,NONE,TeamData.invites(server,publicViewer.getUUID(),true).getFirst().id(),false)),"Unrelated group accepts");
        must(TeamData.balanceAnonymous(server,target.getUUID()),"Private by default");
        must("ok".equals(action(server,leader,TeamData.Command.SHARE_BALANCE,NONE,NONE,true)),"Enable shared primary amount");
        must(GameWallet.balance(server,target.getUUID()).equals(cents(2234)),"Actual active shared balance");
        var lm=open(h,leader);var mm=open(h,member);var om=open(h,outsider);var pm=open(h,publicViewer);
        // A forged session must neither reveal a balance nor consume the valid request's rate slot.
        send(leader,new TeamBalanceWire.Request(lm.containerId,UUID.randomUUID(),target.getUUID(),UUID.randomUUID()));
        var lt=request(leader,lm,target);var mt=request(member,mm,target);var ot=request(outsider,om,target);
        UUID[] publicToken={null};
        h.succeedWhen(()->{
            h.assertTrue(cents(2234).equals(reply(h,leader,lt,lm,target).cents()),"Current founder sees active shared balance of private member");
            h.assertTrue(reply(h,member,mt,mm,target).cents()==null,"Ordinary teammate cannot see private member");
            h.assertTrue(reply(h,outsider,ot,om,target).cents()==null,"Founder of another team cannot see private target");
            if(publicToken[0]==null){
                h.assertTrue("ok".equals(action(server,target,TeamData.Command.ANONYMOUS_BALANCE,NONE,NONE,false)),"Only target opts in");
                publicToken[0]=request(publicViewer,pm,target);
            }
            h.assertTrue(cents(2234).equals(reply(h,publicViewer,publicToken[0],pm,target).cents()),"Public opted-in target visible to an outsider");
        });
    }

    /** Isolate this test from other game tests: a bounded fixture-only storage latch lets privacy change after admission. */
    public static void nativeHoverRevocation(GameTestHelper h)throws Exception{
        var viewer=TeamFixturePeer.peer(h,"HoverRaceViewer");var target=TeamFixturePeer.peer(h,"HoverRaceTarget");
        var server=viewer.level().getServer();
        must(GameWallet.change(server,target.getUUID(),UUID.randomUUID(),BigInteger.ZERO,cents(4321)),"Target seed");
        must("ok".equals(action(server,target,TeamData.Command.ANONYMOUS_BALANCE,NONE,NONE,false)),"Target initially public");
        var menu=open(h,viewer);
        var get=EconomyLifecycle.class.getDeclaredMethod("get",MinecraftServer.class);get.setAccessible(true);
        var world=(WorldEconomy)get.invoke(null,server);must(world!=null,"Native world ledger");
        var release=new CountDownLatch(1);
        // Queue before the request; no world mutations happen in the blocked task.
        world.submit(ledger->{
            try{if(!release.await(5,TimeUnit.SECONDS))throw new java.io.IOException("Test release timed out");}
            catch(InterruptedException ex){Thread.currentThread().interrupt();throw new java.io.IOException(ex);}
            return null;
        });
        var token=request(viewer,menu,target);
        var states=TeamBalanceWire.class.getDeclaredField("REQUESTS");states.setAccessible(true);
        var active=TeamBalanceWire.Gate.class.getDeclaredField("active");active.setAccessible(true);
        boolean[] revoked={false};
        h.succeedWhen(()->{
            if(!revoked[0]){
                Object gate;
                try{gate=((Map<?,?>)states.get(null)).get(viewer);}
                catch(ReflectiveOperationException ex){release.countDown();throw new AssertionError(ex);}
                Object activeToken;
                try{activeToken=gate==null?null:active.get(gate);}
                catch(ReflectiveOperationException ex){release.countDown();throw new AssertionError(ex);}
                h.assertTrue(token.equals(activeToken),"Wait until authenticated public request is admitted and blocked on storage");
                try{
                    h.assertTrue("ok".equals(action(server,target,TeamData.Command.ANONYMOUS_BALANCE,NONE,NONE,true)),"Target hides balance after request admission");
                    revoked[0]=true;
                }finally{release.countDown();}
            }
            h.assertTrue(reply(h,viewer,token,menu,target).cents()==null,"Callback must recheck privacy; no amount after revocation");
        });
    }
}
