package com.sss.cryptoeconomy;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.sss.cryptoexchange.economy.MeMarketWallet;
import java.math.BigDecimal;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.Permissions;

/** Administrative reconciliation is intentionally separate from live transaction handling. */
final class MeMarketCommands {
    private static final int PAGE_SIZE = 12;
    private MeMarketCommands() {}

    static LiteralArgumentBuilder<CommandSourceStack> tree() {
        return Commands.literal("me_market").requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                .then(Commands.literal("recovery")
                        .then(Commands.literal("status").executes(context -> status(context.getSource())))
                        .then(Commands.literal("list").executes(context -> list(context.getSource(), 1))
                                .then(Commands.argument("page", IntegerArgumentType.integer(1, 200))
                                        .executes(context -> list(context.getSource(), IntegerArgumentType.getInteger(context, "page")))))
                        .then(decision("capture", true)).then(decision("release", false)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> decision(String name, boolean capture) {
        return Commands.literal(name).then(Commands.argument("hold", StringArgumentType.word())
                .then(Commands.literal("confirm").executes(context -> {
                    UUID hold;
                    try { hold = UUID.fromString(StringArgumentType.getString(context, "hold")); }
                    catch (IllegalArgumentException invalid) { context.getSource().sendFailure(Component.literal("Invalid hold UUID")); return 0; }
                    return resolve(context.getSource(), hold, capture);
                })));
    }

    private static int status(CommandSourceStack source) {
        MeMarketWallet.maintenance(source.getServer()).whenComplete((state, error) -> source.getServer().execute(() -> {
            if (error != null) { source.sendFailure(Component.translatable("command.crypto_economy.me_market.unavailable")); return; }
            source.sendSuccess(() -> Component.translatable("command.crypto_economy.me_market.maintenance",
                    state.nonTailReleases(), state.releaseLimit(), state.restoredHolds()), false);
            if (state.genericPaused())
                source.sendFailure(Component.translatable("command.crypto_economy.me_market.generic_paused"));
        }));
        return 1;
    }

    private static int list(CommandSourceStack source, int page) {
        MeMarketWallet.pending(source.getServer()).whenComplete((holds, error) -> source.getServer().execute(() -> {
            if (error != null) { source.sendFailure(Component.translatable("command.crypto_economy.me_market.unavailable")); return; }
            source.sendSuccess(() -> Component.translatable("command.crypto_economy.me_market.recovery_count", holds.size(), page), false);
            int start = (page - 1) * PAGE_SIZE;
            for (int i = start; i < Math.min(holds.size(), start + PAGE_SIZE); i++) {
                var hold = holds.get(i);
                source.sendSuccess(() -> Component.literal(hold.hold() + " | " + hold.owner() + " | "
                        + new BigDecimal(hold.cents(), 2).toPlainString() + " USDT | " + hold.details()), false);
            }
        }));
        return 1;
    }

    private static int resolve(CommandSourceStack source, UUID hold, boolean capture) {
        MeMarketWallet.recover(source.getServer(), hold, capture).whenComplete((resolved, error) -> source.getServer().execute(() -> {
            if (error != null || !Boolean.TRUE.equals(resolved)) {
                source.sendFailure(Component.translatable("command.crypto_economy.me_market.no_recovery", hold.toString()));
                return;
            }
            source.sendSuccess(() -> Component.translatable(capture ? "command.crypto_economy.me_market.captured"
                    : "command.crypto_economy.me_market.released", hold.toString()), true);
        }));
        return 1;
    }
}
