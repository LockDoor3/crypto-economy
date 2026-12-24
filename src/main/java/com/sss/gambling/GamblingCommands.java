package com.sss.gambling;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

public final class GamblingCommands {
    public static LiteralArgumentBuilder<CommandSourceStack> commandTree() {
        return Commands.literal("gambling")
                .then(Commands.literal("gui")
                        .requires(GamblingCommands::canOpen)
                        .executes(ctx -> GamblingServer.openCommand(ctx.getSource().getPlayerOrException()) ? 1 : 0))
                .then(Commands.literal("set").requires(source -> source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))
                        .then(Commands.literal("maxlimit")
                                .then(Commands.argument("amount", StringArgumentType.greedyString())
                                        .executes(ctx -> setLimit(ctx.getSource(), UsdtAmounts.parse(StringArgumentType.getString(ctx, "amount")), true))))
                        .then(Commands.literal("minlimit")
                                .then(Commands.argument("amount", StringArgumentType.greedyString())
                                        .executes(ctx -> setLimit(ctx.getSource(), UsdtAmounts.parse(StringArgumentType.getString(ctx, "amount")), false)))));
    }

    public static boolean canOpen(CommandSourceStack source){
        return source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER);
    }

    public static boolean publicGuiEnabled(){return GamblingConfig.PUBLIC_GUI.get();}

    private static int setLimit(CommandSourceStack source, long amount, boolean maximum) {
        if(!source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)){source.sendFailure(Component.translatable("commands.generic.permission"));return 0;}
        long min = maximum ? GamblingConfig.MIN.get() : amount;
        long max = maximum ? amount : GamblingConfig.MAX.get();
        if (!GamblingConfig.validWagerLimits(min, max)) {
            source.sendFailure(Component.translatable(maximum ? "gambling.command.max_error" : "gambling.command.min_error"));
            return 0;
        }
        GamblingConfig.setWagerLimits(min, max);
        GamblingConfig.saveServer();
        source.sendSuccess(() -> Component.translatable(
                maximum ? "gambling.command.max_set" : "gambling.command.min_set", UsdtAmounts.input(amount)), true);
        return 1;
    }
}

