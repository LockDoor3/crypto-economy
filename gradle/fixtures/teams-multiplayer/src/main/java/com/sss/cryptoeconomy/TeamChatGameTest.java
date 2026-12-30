package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.teams.TeamData;
import com.sss.cryptoexchange.economy.GameWallet;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class TeamChatGameTest {
    private static final UUID NONE=new UUID(0,0);
    private static void must(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static String action(ServerPlayer p,TeamData.Command command,UUID subject,boolean value){
        var server=p.level().getServer();
        if(command==TeamData.Command.INVITE&&TeamData.team(server,p.getUUID())==null)
            return TeamData.apply(server,p,TeamData.Command.CREATE_INVITE,subject,NONE,TeamData.revision(server),true,false);
        return TeamData.apply(server,p,command,subject,NONE,TeamData.revision(server),value);
    }
    private static void collect(Component c,List<Component> clickable){
        if(c.getStyle().getClickEvent() instanceof ClickEvent.RunCommand)clickable.add(c);
        for(var child:c.getSiblings())collect(child,clickable);
    }
    private static void execute(ServerPlayer p,String cmd){
        p.level().getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack(),cmd.startsWith("/")?cmd.substring(1):cmd);
    }
    public static void nativeChatInvite(GameTestHelper h)throws Exception{
        var a=TeamFixturePeer.peer(h,"TeamChatFounder");
        var b=TeamFixturePeer.peer(h,"TeamChatPeer");
        var outsider=TeamFixturePeer.peer(h,"TeamChatOutsider");
        var d=TeamFixturePeer.peer(h,"TeamChatDecliner");
        var server=a.level().getServer();
        must(TeamData.multiplayer(server),"Native server allows multiplayer");
        must(GameWallet.change(server,a.getUUID(),UUID.randomUUID(),BigInteger.ZERO,BigInteger.valueOf(1000)),"Founder existing funds");
        must(GameWallet.change(server,b.getUUID(),UUID.randomUUID(),BigInteger.ZERO,BigInteger.valueOf(300)),"Invitee existing funds");
        must(!(b.containerMenu instanceof LaptopMenu),"Recipient has no laptop open");
        must("ok".equals(action(a,TeamData.Command.INVITE,b.getUUID(),false)),"Invite");
        var i=TeamData.invites(server,b.getUUID(),true).getFirst();
        var message=TeamChatCommands.invitationMessage(i);
        must(message.getSiblings().stream().anyMatch(x->x.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tr&&tr.getKey().equals("gui.crypto_economy.teams.balance_note")&&x.getStyle().getColor().getValue()==net.minecraft.network.chat.TextColor.fromLegacyFormat(ChatFormatting.YELLOW).getValue()),"Visible localized merge/no-refund consent warning");
        var buttons=new ArrayList<Component>();collect(message,buttons);
        must(buttons.size()==2,"Exactly two clickable chat buttons");
        var accept=buttons.getFirst();var decline=buttons.getLast();
        var acceptCmd=((ClickEvent.RunCommand)accept.getStyle().getClickEvent()).command();
        var declineCmd=((ClickEvent.RunCommand)decline.getStyle().getClickEvent()).command();
        must(acceptCmd.equals("/crypto_economy_team accept "+i.id()+" true false"),"Accept exact consent");
        must(declineCmd.equals("/crypto_economy_team decline "+i.id()),"Decline exact invitation");
        must(accept.getStyle().getColor().getValue()==net.minecraft.network.chat.TextColor.fromLegacyFormat(ChatFormatting.GREEN).getValue(),"Accept green");
        must(decline.getStyle().getColor().getValue()==net.minecraft.network.chat.TextColor.fromLegacyFormat(ChatFormatting.RED).getValue(),"Decline red");
        execute(outsider,acceptCmd);
        must(TeamData.team(server,outsider.getUUID())==null&&TeamData.invites(server,b.getUUID(),true).size()==1,"Outsider cannot accept");
        must("ok".equals(action(a,TeamData.Command.SHARE_BALANCE,NONE,true)),"Founder changed settings");
        execute(b,acceptCmd);
        must(TeamData.team(server,b.getUUID())==null&&TeamData.invites(server,b.getUUID(),true).size()==1,"Outdated chat consent cannot accept");
        must(GameWallet.balance(server,a.getUUID()).equals(BigInteger.valueOf(1000))&&GameWallet.balance(server,b.getUUID()).equals(BigInteger.valueOf(300)),"Stale consent did not pool invitee money");
        execute(b,"/crypto_economy_team accept "+i.id()+" true true");
        must(TeamData.team(server,b.getUUID())!=null&&TeamData.team(server,b.getUUID()).sharedBalance(),"Updated chat consent accepts with no laptop");
        must(GameWallet.balance(server,a.getUUID()).equals(BigInteger.valueOf(1300))&&GameWallet.balance(server,b.getUUID()).equals(BigInteger.valueOf(1300)),"Authenticated invitee funds pooled only after confirmed chat consent");
        long rev=TeamData.revision(server);execute(b,"/crypto_economy_team accept "+i.id()+" true true");
        must(TeamData.revision(server)==rev,"Replay cannot mutate");
        must(GameWallet.balance(server,a.getUUID()).equals(BigInteger.valueOf(1300)),"Chat replay cannot merge twice");
        must("ok".equals(action(outsider,TeamData.Command.INVITE,d.getUUID(),false)),"Second team invite");
        var second=TeamData.invites(server,d.getUUID(),true).getFirst();
        execute(b,"/crypto_economy_team decline "+second.id());
        must(TeamData.invites(server,d.getUUID(),true).size()==1,"Outsider cannot decline");
        execute(d,"/crypto_economy_team decline "+second.id());
        must(TeamData.invites(server,d.getUUID(),true).isEmpty()&&TeamData.team(server,d.getUUID())==null,"Authenticated recipient declines without laptop");
        h.succeed();
    }
}
