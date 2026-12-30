package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.teams.TeamData;
import com.sss.cryptoexchange.economy.GameWallet;
import com.sss.cryptoexchange.economy.TeamWallet;
import java.math.BigInteger;
import java.util.UUID;
import java.util.Map;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTest;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** First invitation's settings are an explicit, atomic choice, never implicit consent. */
@GameTestHolder("crypto_economy")
@PrefixGameTestTemplate(false)
public final class TeamCreationGameTest {
    private static final UUID NONE=new UUID(0,0);
    private static void must(boolean condition,String reason){if(!condition)throw new AssertionError(reason);}
    private static BigInteger cents(long n){return BigInteger.valueOf(n);}
    private static String create(MinecraftServer s,ServerPlayer p,UUID target,boolean research,boolean balance){
        return TeamData.apply(s,p,TeamData.Command.CREATE_INVITE,target,NONE,TeamData.revision(s),research,balance);
    }
    private static String set(MinecraftServer s,ServerPlayer p,TeamData.Command c,boolean value){
        return TeamData.apply(s,p,c,NONE,NONE,TeamData.revision(s),value);
    }
    private static void seed(MinecraftServer s,ServerPlayer p,long value){
        must(GameWallet.change(s,p.getUUID(),UUID.randomUUID(),BigInteger.ZERO,cents(value),null),"Personal funds seeded");
    }
    private static void noCooldown(MinecraftServer s,UUID founder){
        var c=TeamData.settingCooldowns(s,founder);
        must(c.researchMs()==0&&c.balanceMs()==0,"Initial options consume neither setting cooldown");
    }
    @SuppressWarnings("unchecked")
    private static void reload(MinecraftServer server)throws ReflectiveOperationException{
        for(String name:new String[]{"DATA","PUBLISHED"}){
            var field=TeamData.class.getDeclaredField(name);field.setAccessible(true);
            ((Map<MinecraftServer,?>)field.get(null)).remove(server);
        }
    }
    private static void send(ServerPlayer p,TeamWire.Command cmd){
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try{
            TeamWire.Command.CODEC.encode(buf,cmd);
            var decoded=TeamWire.Command.CODEC.decode(buf);
            must(buf.readableBytes()==0&&cmd.equals(decoded),"Exact creation options codec");
            var packet=TeamWire.net().toVanillaPacket(decoded,net.minecraftforge.network.NetworkDirection.PLAY_TO_SERVER);
            must(net.minecraftforge.network.NetworkHooks.onCustomPayload((net.minecraftforge.network.ICustomPacket<?>)packet,p.connection.connection),"Forge native team packet dispatch");
        }finally{buf.release();}
    }

    @GameTest(template="empty",batch="teams_nativeinitialprivatesettings",timeoutTicks=400)
    public static void nativeInitialPrivateSettings(GameTestHelper h)throws Exception{
        var a=TeamFixturePeer.peer(h,"CreatePrivateA");
        var b=TeamFixturePeer.peer(h,"CreatePrivateB");
        var c=TeamFixturePeer.peer(h,"CreatePrivateC");
        var d=TeamFixturePeer.peer(h,"CreatePrivateD");
        var s=a.server;
        seed(s,a,1000);seed(s,b,250);seed(s,c,500);seed(s,d,125);
        long rev=TeamData.revision(s);
        must(!"ok".equals(TeamData.apply(s,a,TeamData.Command.INVITE,b.getUUID(),NONE,rev,false)),"No implicit creation");
        must(!"ok".equals(create(s,a,a.getUUID(),true,true)),"Self-target rejected");
        must(!"ok".equals(create(s,a,UUID.randomUUID(),true,true)),"Offline forged target rejected");
        must(!"ok".equals(TeamData.apply(s,a,TeamData.Command.CREATE_INVITE,b.getUUID(),NONE,rev-1,true,true)),"Stale initial options rejected");
        must(TeamData.team(s,a.getUUID())==null&&TeamData.invites(s,b.getUUID(),true).isEmpty(),"Rejected requests create no group or invitation");
        must(GameWallet.balance(s,a.getUUID()).equals(cents(1000))&&GameWallet.balance(s,b.getUUID()).equals(cents(250)),"Rejected requests cannot pool funds");
        must("ok".equals(create(s,a,b.getUUID(),false,false)),"Initial research OFF, balance OFF");
        var first=TeamData.team(s,a.getUUID());var invite=TeamData.invites(s,b.getUUID(),true).get(0);
        must(!first.sharedResearch()&&!first.sharedBalance()&&!invite.sharedResearch()&&!invite.sharedBalance(),"Selected options preserved in team and invite");
        noCooldown(s,a.getUUID());
        must(GameWallet.balance(s,a.getUUID()).equals(cents(1000))&&GameWallet.balance(s,b.getUUID()).equals(cents(250)),"No merge before private acceptance");
        must("ok".equals(TeamData.apply(s,b,TeamData.Command.ACCEPT,NONE,invite.id(),TeamData.revision(s),false)),"Private invitation accepted");
        must(GameWallet.balance(s,a.getUUID()).equals(cents(1000))&&GameWallet.balance(s,b.getUUID()).equals(cents(250)),"No merge after private acceptance");
        must(!"ok".equals(create(s,a,d.getUUID(),true,true)),"Founder cannot recreate team or change existing options");
        must("ok".equals(create(s,c,d.getUUID(),true,false)),"Initial research ON, balance OFF");
        var second=TeamData.team(s,c.getUUID());var secondInvite=TeamData.invites(s,d.getUUID(),true).get(0);
        must(second.sharedResearch()&&!second.sharedBalance()&&secondInvite.sharedResearch()&&!secondInvite.sharedBalance(),"Second option combination exact");
        noCooldown(s,c.getUUID());
        must(GameWallet.balance(s,c.getUUID()).equals(cents(500))&&GameWallet.balance(s,d.getUUID()).equals(cents(125)),"Second private invitation does not transfer");
        must("ok".equals(TeamData.apply(s,d,TeamData.Command.ACCEPT,NONE,secondInvite.id(),TeamData.revision(s),false)),"Second private acceptance");
        must(GameWallet.balance(s,c.getUUID()).equals(cents(500))&&GameWallet.balance(s,d.getUUID()).equals(cents(125)),"Second private acceptance does not transfer");
        reload(s);
        must(TeamData.team(s,b.getUUID()).id().equals(first.id())&&!TeamData.team(s,b.getUUID()).sharedResearch(),"Initial choices persisted");
        must(TeamData.team(s,d.getUUID()).sharedResearch()&&!TeamData.team(s,d.getUUID()).sharedBalance(),"Second choices persisted");
        noCooldown(s,a.getUUID());
        must("ok".equals(set(s,a,TeamData.Command.SHARE_RESEARCH,true)),"Actual first change allowed immediately");
        must(TeamData.settingCooldowns(s,a.getUUID()).researchMs()>0&&TeamData.settingCooldowns(s,a.getUUID()).balanceMs()==0,"Actual first change starts only its cooldown");
        h.succeed();
    }

    @GameTest(template="empty",batch="teams_nativeinitialsharedinvite",timeoutTicks=400)
    public static void nativeInitialSharedInvite(GameTestHelper h)throws Exception{
        var a=TeamFixturePeer.peer(h,"CreateSharedA");var b=TeamFixturePeer.peer(h,"CreateSharedB");
        var s=a.server;seed(s,a,1123);seed(s,b,240);
        var pos=h.absolutePos(new net.minecraft.core.BlockPos(1,1,1));
        var block=CryptoEconomy.LAPTOP_BLOCK.get();var open=(BooleanProperty)block.getStateDefinition().getProperty("open");
        h.getLevel().setBlockAndUpdate(pos,block.defaultBlockState().setValue(open,true));
        a.setPos(pos.getX()+.5,pos.getY(),pos.getZ()+.5);
        LaptopMenu.openLauncher(a,pos);
        must(a.containerMenu instanceof LaptopMenu,"Real launcher");var menu=(LaptopMenu)a.containerMenu;
        long rev=TeamData.revision(s);
        send(a,new TeamWire.Command(menu.containerId,UUID.randomUUID(),TeamWire.Action.CREATE_INVITE,b.getUUID(),NONE,rev,false,true));
        h.runAfterDelay(5,()->{
            must(TeamData.team(s,a.getUUID())==null&&TeamData.invites(s,b.getUUID(),true).isEmpty(),"Forged session cannot create");
            must(GameWallet.balance(s,a.getUUID()).equals(cents(1123)),"Forged session cannot move founder funds");
            send(a,new TeamWire.Command(menu.containerId,menu.achievementSession(),TeamWire.Action.CREATE_INVITE,b.getUUID(),NONE,TeamData.revision(s),false,true));
        });
        h.succeedWhen(()->{
            var invites=TeamData.invites(s,b.getUUID(),true);
            h.assertTrue(invites.size()==1,"Actual packet creates invite");
            var i=invites.get(0);
            h.assertTrue(!i.sharedResearch()&&i.sharedBalance(),"Actual packet preserves selected options");
            String expected="/crypto_economy_team accept "+i.id()+" false true";
            h.assertTrue(TeamFixturePeer.chat(b.getUUID()).stream().flatMap(c->c.getSiblings().stream())
                .anyMatch(c->{var click=c.getStyle().getClickEvent();return click!=null&&click.getAction()==ClickEvent.Action.RUN_COMMAND&&click.getValue().equals(expected);}),"Actual chat carries exact initial settings");
            var team=TeamData.team(s,a.getUUID());
            must(team!=null&&!team.sharedResearch()&&team.sharedBalance(),"Exact initial shared team");
            noCooldown(s,a.getUUID());
            must(GameWallet.balance(s,a.getUUID()).signum()==0&&GameWallet.balance(s,a.getUUID(),null).equals(cents(1123)),"Founder personal balance unchanged");
            must(GameWallet.balance(s,b.getUUID()).equals(cents(240))&&TeamData.team(s,b.getUUID())==null,"Invitee funds untouched before accepting");
            must(TeamWallet.snapshot(s,a.getUUID()).treasuryCents().signum()==0,"New treasury starts empty");
            must(TeamChatCommands.respond(b,i.id(),true,true,true)==0,"Incorrect selected research consent rejected");
            must(GameWallet.balance(s,b.getUUID(),null).equals(cents(240)),"Invalid consent does not pool");
            must(TeamChatCommands.respond(b,i.id(),true,false,true)==1,"Exact displayed options accepted");
            must(GameWallet.balance(s,a.getUUID()).equals(cents(240))&&GameWallet.balance(s,b.getUUID()).equals(cents(240)),"Invitee funds merged only on acceptance");
            must(GameWallet.balance(s,b.getUUID(),null).signum()==0,"Personal contribution removed exactly once");
            must(TeamChatCommands.respond(b,i.id(),true,false,true)==0,"Invitation replay refused");
            must(GameWallet.balance(s,a.getUUID()).equals(cents(240)),"Replay cannot duplicate");
            noCooldown(s,a.getUUID());
            must("ok".equals(set(s,a,TeamData.Command.SHARE_BALANCE,false)),"First actual balance change allowed immediately");
            must(TeamData.settingCooldowns(s,a.getUUID()).balanceMs()>0&&TeamData.settingCooldowns(s,a.getUUID()).researchMs()==0,"Change starts isolated balance cooldown");
            must(GameWallet.balance(s,a.getUUID()).equals(cents(1123))&&GameWallet.balance(s,b.getUUID()).signum()==0,"OFF restores untouched founder funds without refunding invitee");
            must(TeamWallet.snapshot(s,a.getUUID()).treasuryCents().equals(cents(240)),"Treasury remains conserved");
            must("ok".equals(set(s,b,TeamData.Command.LEAVE,false)),"Member leaves without payout");
            must("ok".equals(set(s,a,TeamData.Command.DISBAND,false)),"Disband automatically pays founder");
            must(GameWallet.balance(s,a.getUUID()).equals(cents(1363))&&GameWallet.balance(s,b.getUUID()).signum()==0,"Exactly conserved founder personal and treasury funds");
        });
    }
}
