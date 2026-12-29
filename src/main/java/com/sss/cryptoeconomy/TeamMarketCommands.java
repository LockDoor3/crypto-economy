package com.sss.cryptoeconomy;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.sss.cryptoeconomy.teams.TeamData;
import com.sss.cryptoexchange.economy.TeamWallet;
import java.math.BigDecimal;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.Permissions;

/** Read-only diagnostic for team sale pins. Never guesses an independently saved inventory debit. */
final class TeamMarketCommands {
    private static final int PAGE_SIZE=12;
    private TeamMarketCommands(){}
    static LiteralArgumentBuilder<CommandSourceStack> tree(){
        return Commands.literal("team_market").then(Commands.literal("recovery")
                .executes(ctx->own(ctx.getSource(),1))
                .then(Commands.argument("page",IntegerArgumentType.integer(1,100000))
                        .executes(ctx->own(ctx.getSource(),IntegerArgumentType.getInteger(ctx,"page"))))
                .then(Commands.literal("team")
                        .requires(source->source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                        .then(Commands.argument("teamId",StringArgumentType.word())
                                .executes(ctx->specified(ctx.getSource(),StringArgumentType.getString(ctx,"teamId"),1))
                                .then(Commands.argument("page",IntegerArgumentType.integer(1,100000))
                                        .executes(ctx->specified(ctx.getSource(),StringArgumentType.getString(ctx,"teamId"),
                                                IntegerArgumentType.getInteger(ctx,"page")))))));
    }
    private static int own(CommandSourceStack source,int page){
        if(!(source.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)){
            source.sendFailure(Component.literal("Use /crypto_economy team_market recovery team <UUID> as operator."));
            return 0;
        }
        var team=TeamData.team(source.getServer(),player.getUUID());
        if(team==null||!player.getUUID().equals(team.owner())){
            source.sendFailure(Component.literal("Only the team owner can inspect its pending sale pins."));
            return 0;
        }
        return list(source,team.id(),player.getUUID(),page);
    }
    private static int specified(CommandSourceStack source,String id,int page){
        try{return list(source,UUID.fromString(id),null,page);}
        catch(IllegalArgumentException malformed){source.sendFailure(Component.literal("Invalid team UUID"));return 0;}
    }
    private static int list(CommandSourceStack source,UUID team,UUID requester,int page){
        var server=source.getServer();
        TeamWallet.pendingSalePins(server,team).whenComplete((rows,error)->server.execute(()->{
            if(requester!=null){
                var current=TeamData.team(server,requester);
                if(current==null||!team.equals(current.id())||!requester.equals(current.owner()))return;
            }
            if(error!=null){source.sendFailure(Component.literal("Team ledger unavailable"));return;}
            source.sendSuccess(()->Component.literal("Team "+team+" | pending sale pins: "+rows.size()+" | page "+page),false);
            source.sendSuccess(()->Component.literal("Read-only: a pending pin does not prove goods were removed. Preserve the chunk, source inventory and ledger; do not guess a release or credit."),false);
            int start=(page-1)*PAGE_SIZE;
            for(int i=start;i<Math.min(rows.size(),start+PAGE_SIZE);i++){
                var row=rows.get(i);
                source.sendSuccess(()->Component.literal(row.receipt()+" | actor "+row.actor()+" | "+
                        new BigDecimal(row.cents(),2).toPlainString()+" USDT | "+row.created()),false);
            }
        }));
        return 1;
    }
}
