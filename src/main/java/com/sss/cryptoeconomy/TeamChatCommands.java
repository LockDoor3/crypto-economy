package com.sss.cryptoeconomy;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.sss.cryptoeconomy.teams.TeamData;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.event.RegisterCommandsEvent;

/** Authenticated chat responses require the actual invitation target and exact displayed consent.
 * The command never accepts an arbitrary player argument or needs an open laptop. */
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid=CryptoEconomy.ID)
public final class TeamChatCommands {
    static final String COMMAND="crypto_economy_team";
    private static final String LANG="gui.crypto_economy.teams.";
    private static final UUID NONE=new UUID(0,0);
    private TeamChatCommands(){}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event){
        event.getDispatcher().register(Commands.literal(COMMAND)
            .requires(source->source.getEntity() instanceof ServerPlayer p&&TeamData.eligiblePlayer(p)&&TeamData.multiplayer(p.level().getServer()))
            .then(Commands.literal("accept")
                .then(Commands.argument("invitation",UuidArgument.uuid())
                    .then(Commands.argument("research",BoolArgumentType.bool())
                        .then(Commands.argument("balance",BoolArgumentType.bool())
                            .executes(c->respond(c.getSource().getPlayerOrException(),UuidArgument.getUuid(c,"invitation"),true,
                                BoolArgumentType.getBool(c,"research"),BoolArgumentType.getBool(c,"balance")))))))
            .then(Commands.literal("decline")
                .then(Commands.argument("invitation",UuidArgument.uuid())
                    .executes(c->respond(c.getSource().getPlayerOrException(),UuidArgument.getUuid(c,"invitation"),false,false,false)))));
    }
    private static Component t(String key,String fallback,Object... args){return Component.translatableWithFallback(LANG+key,fallback,args);}
    private static MutableComponent button(String key,String fallback,ChatFormatting color,String command,Component hover){
        return Component.literal("[").append(t(key,fallback)).append("]").withStyle(s->s.withColor(color)
            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,"/"+command))
            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,hover)));
    }
    private static Component mode(boolean state){return state?t("on","On"):t("off","Off");}
    static MutableComponent invitationMessage(TeamData.InviteView i){
        var accept=COMMAND+" accept "+i.id()+" "+i.sharedResearch()+" "+i.sharedBalance();
        var decline=COMMAND+" decline "+i.id();
        var consent=Component.empty().append(t("accept","Accept"));
        if(i.sharedResearch())consent.append("\n").append(t("research_help","Share team discoveries while preserving personal research."));
        var warning=t("balance_note","Warning: with shared balance off, your personal balance remains yours. Enabling it now or later moves your available USDT into the team treasury, which the founder can withdraw from. Turning sharing off or leaving does not refund contributions; pending operations stay on their original accounts.");
        consent.append("\n").append(t("balance_help","The founder controls sharing and can withdraw team funds even when sharing is off. With sharing off, accepting the invitation does not move your personal USDT. Enabling sharing or joining an enabled team moves available personal USDT to the team treasury. Disabling or leaving does not refund contributions. Pending operations settle on their original accounts."));
        return Component.empty()
            .append(t("invited_notice","%s invited you to Crypto Economy Teams.",i.inviterName()))
            .append(" ").append(t("invited_options","Research: %s · Balance: %s",mode(i.sharedResearch()),mode(i.sharedBalance())))
            .append("\n").append(warning.copy().withStyle(ChatFormatting.YELLOW))
            .append("\n").append(button("accept","Accept",ChatFormatting.GREEN,accept,consent))
            .append(" ").append(button("decline","Decline",ChatFormatting.RED,decline,t("decline","Decline")));
    }
    static void sendInvitation(ServerPlayer player,TeamData.InviteView invite){
        if(player!=null&&TeamData.multiplayer(player.level().getServer())&&invite.target().equals(player.getUUID()))player.sendSystemMessage(invitationMessage(invite),false);
    }
    static int respond(ServerPlayer actor,UUID invitation,boolean accept,boolean research,boolean balance){
        if(!TeamData.eligiblePlayer(actor)||invitation==null||invitation.equals(NONE))return 0;
        var server=actor.level().getServer();
        if(!TeamData.multiplayer(server)||server.getPlayerList().getPlayer(actor.getUUID())!=actor)return 0;
        if(!TeamData.available(server)){result(actor,"busy");return 0;}
        var current=TeamData.invites(server,actor.getUUID(),true).stream().filter(i->i.id().equals(invitation)).findFirst().orElse(null);
        if(current==null){result(actor,"not_found");return 0;}
        if(accept&&(research!=current.sharedResearch()||balance!=current.sharedBalance())){
            actor.sendSystemMessage(Component.empty().append(t("invite_changed","Invitation settings changed. Review the updated invitation:"))
                .append(" ").append(invitationMessage(current)),false);
            return 0;
        }
        // The entire lookup, comparison and mutation execute on the server thread.
        String result=TeamData.apply(server,actor,accept?TeamData.Command.ACCEPT:TeamData.Command.DECLINE,NONE,invitation,TeamData.revision(server),false);
        if("stale".equals(result)&&accept){
            var latest=TeamData.invites(server,actor.getUUID(),true).stream().filter(i->i.id().equals(invitation)).findFirst().orElse(null);
            if(latest!=null){
                actor.sendSystemMessage(Component.empty().append(t("invite_changed","Invitation settings changed. Review the updated invitation:"))
                    .append(" ").append(invitationMessage(latest)),false);
                return 0;
            }
        }
        result(actor,result);
        return "ok".equals(result)?1:0;
    }
    private static void result(ServerPlayer actor,String code){
        Component message=switch(code){
            case "ok"->t("result.ok","Done");
            case "not_found","expired"->t("result.not_found","Not found");
            case "already_member"->t("result.already_member","Already in a team");
            case "full"->t("result.full","Team or invitation limit reached");
            case "busy"->t("result.busy","Busy; try again");
            case "stale"->t("result.stale","Changed; review again");
            default->t("result.denied","Not permitted");
        };
        actor.sendSystemMessage(message,false);
    }
}
