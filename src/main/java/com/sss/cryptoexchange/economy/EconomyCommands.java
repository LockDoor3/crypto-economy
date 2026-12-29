package com.sss.cryptoexchange.economy;

import static com.sss.cryptoeconomy.DiagnosticProbe.reject;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.logging.LogUtils;
import com.sss.cryptoeconomy.CryptoEconomyCommands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.util.UUID;
import java.time.Instant;
import java.util.Locale;
import java.util.regex.Pattern;

final class EconomyCommands {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int WALLET_INTEGER_DIGITS = ExchangeRates.MAX_USDT.toBigIntegerExact().toString().length();
    private static final Pattern AMOUNT = Pattern.compile("[0-9]{1," + WALLET_INTEGER_DIGITS + "}(\\.[0-9]{1,8})?");
    private static final SimpleCommandExceptionType INVALID_AMOUNT = new SimpleCommandExceptionType(
            Component.translatable("command.crypto_exchange.invalid_amount"));

    private EconomyCommands() {}

    private static boolean mayAdminister(CommandSourceStack source) {
        if (!source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) return false;
        var server = source.getServer();
        if (source.source == server || source.source instanceof net.minecraft.server.rcon.RconConsoleSource) {
            return source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_OWNER);
        }
        // Native 26.3 players expose a distinct CommandSource; execute-as must not impersonate an operator.
        var player = source.getPlayer();
        return server != null && player != null && source.source == player.commandSource()
                && server.getPlayerList().isOp(player.nameAndId());
    }

    private static void requireAdministrator(CommandSourceStack source) throws CommandSyntaxException {
        if (!mayAdminister(source)) {
            throw new SimpleCommandExceptionType(Component.translatable("commands.generic.permission")).create();
        }
    }

    static LiteralArgumentBuilder<CommandSourceStack> tree() {
        return Commands.literal(CryptoEconomyCommands.CRYPTO_BRANCH)
                .then(FuturesCommands.tree())
                .then(Commands.literal("market")
                        .then(assetArgument().executes(EconomyCommands::showMarket))
                        .then(candles("candles", false))
                        .then(Commands.literal("futures")
                                .then(assetArgument().executes(EconomyCommands::showFutures))
                                .then(candles("candles", true))))
                .then(Commands.literal("spot")
                        .then(spotTrade("buy", true))
                        .then(spotTrade("sell", false))
                        .then(Commands.literal("balance").then(assetArgument().executes(SpotCommands::balance))))
                .then(SpotCommands.orders())
                .then(Commands.literal("limit").requires(EconomyCommands::mayAdminister)
                        .then(assetArgument().then(Commands.argument("amount", StringArgumentType.word())
                                .executes(EconomyCommands::setSpotLimit))))
                .then(Commands.literal("transfer")
                        .then(Commands.argument("recipient", StringArgumentType.word())
                                .then(Commands.argument("amount", StringArgumentType.word())
                                        .executes(EconomyCommands::requestTransfer))))
                .then(Commands.literal("transfer_asset")
                        .then(Commands.argument("recipient", StringArgumentType.word())
                                .then(assetArgument().then(Commands.argument("amount", StringArgumentType.word())
                                        .executes(context -> requestTransfer(context, asset(context)))))))
                .then(Commands.literal("transfer_confirm")
                        .then(Commands.argument("request", StringArgumentType.word())
                                .executes(EconomyCommands::confirmTransfer)))
                .then(mutation("set", UsdtLedger.Operation.SET))
                .then(mutation("give", UsdtLedger.Operation.GIVE))
                .then(mutation("take", UsdtLedger.Operation.TAKE))
                .then(Commands.literal("inspect")
                        .requires(EconomyCommands::mayAdminister)
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(EconomyCommands::inspect)));
    }

    static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> assetArgument() {
        return Commands.argument("asset", StringArgumentType.word()).suggests((context, suggestions) -> {
            for (MarketAsset asset : MarketAsset.values()) {
                if (asset.name().toLowerCase(Locale.ROOT).startsWith(suggestions.getRemainingLowerCase())) {
                    suggestions.suggest(asset.name());
                }
            }
            return suggestions.buildFuture();
        });
    }

    static MarketAsset asset(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        try {
            return MarketAsset.valueOf(StringArgumentType.getString(context, "asset").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException error) {
            throw INVALID_AMOUNT.create();
        }
    }

    private static int showMarket(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var source = context.getSource();
        WorldEconomy economy = EconomyLifecycle.get(source.getServer());
        MarketAsset asset = asset(context);
        Instant now = Instant.now();
        var quote = economy.markets.quote(asset, now);
        if (quote == null) {
            source.sendFailure(Component.translatable("command.crypto_exchange.market_unavailable", asset.name(),
                    economy.markets.status(asset, now).name()));
            return 0;
        }
        var message = Component.translatable("command.crypto_exchange.market_quote", asset.name(),
                plain(quote.price()), plain(quote.changePercent()), plain(quote.high()), plain(quote.low()),
                plain(quote.volume()));
        var supply = economy.markets.supply(asset);
        if (supply != null) {
            message.append(" ").append(Component.translatable("command.crypto_exchange.market_supply",
                    plain(supply.circulating()), plain(supply.marketCap())));
        }
        source.sendSuccess(() -> message, false);
        return 1;
    }

    private static int showFutures(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var source = context.getSource();
        var market = EconomyLifecycle.get(source.getServer()).markets;
        MarketAsset asset = asset(context);
        Instant now = Instant.now();
        var quote = market.futuresQuote(asset, now);
        if (quote == null) {
            source.sendFailure(Component.translatable("command.crypto_exchange.market_unavailable", asset.name(),
                    market.status(asset, now, true).name()));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("command.crypto_exchange.futures_quote",
                asset.name(), plain(quote.price()), plain(quote.markPrice())), false);
        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> candles(String name, boolean futures) {
        var interval = Commands.argument("interval", StringArgumentType.word())
                .executes(context -> showCandles(context, futures, 0))
                .then(Commands.argument("before", LongArgumentType.longArg(1))
                        .executes(context -> showCandles(context, futures, LongArgumentType.getLong(context, "before"))));
        return Commands.literal(name).then(assetArgument().then(interval));
    }

    private static int showCandles(CommandContext<CommandSourceStack> context, boolean futures, long before)
            throws CommandSyntaxException {
        var source = context.getSource();
        var asset = asset(context);
        String interval = StringArgumentType.getString(context, "interval");
        EconomyLifecycle.get(source.getServer()).markets.candles(asset, interval, before, futures)
                .whenComplete((candles, error) -> source.getServer().execute(() -> {
                    if (error != null || candles.isEmpty()) {
                        source.sendFailure(Component.translatable("command.crypto_exchange.candle_failed"));
                    } else {
                        var first = candles.get(0);
                        var last = candles.get(candles.size() - 1);
                        source.sendSuccess(() -> Component.translatable("command.crypto_exchange.candle_page",
                                asset.name(), interval, candles.size(), Long.toString(first.opened()),
                                plain(last.close())), false);
                    }
                }));
        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> spotTrade(String name, boolean buy) {
        return Commands.literal(name).then(assetArgument()
                .then(Commands.argument("amount", StringArgumentType.word()).executes(context -> spotTrade(context, buy))));
    }

    private static int spotTrade(CommandContext<CommandSourceStack> context, boolean buy) throws CommandSyntaxException {
        var source = context.getSource();
        UUID player = source.getPlayerOrException().getUUID();
        WorldEconomy economy = EconomyLifecycle.get(source.getServer());
        MarketAsset asset = asset(context);
        BigDecimal quantity = readAmount(context);
        UUID id = UUID.randomUUID();
        UUID fundingTeam = TeamWallet.activeShopTeam(source.getServer(), player);
        economy.submit(ledger -> {
            var quote = economy.markets.tradeQuote(asset, Instant.now());
            if (quote == null) {
                return null;
            }
            var supply = economy.markets.supply(asset);
            return ledger.spotTrade(id, player, asset, buy, quantity, quote.price(),
                    supply == null ? null : supply.circulating(), fundingTeam);
        }).whenComplete((settled, error) -> source.getServer().execute(() -> {
            if (error != null) {
                reject("exchange",buy?"spot_buy":"spot_sell","operation_failed");
                source.sendFailure(Component.translatable("command.crypto_exchange.spot_failed"));
            } else if (settled == null) {
                reject("exchange",buy?"spot_buy":"spot_sell","market_quote_unavailable");
                if(economy.markets.liveCryptoEnabled()&&economy.markets.fixedPriceMode()){
                    source.sendFailure(Component.translatableWithFallback("command.crypto_exchange.market_frozen","Spot trading is paused until live prices recover."));
                    return;
                }
                source.sendFailure(Component.translatable("command.crypto_exchange.market_unavailable", asset.name(),
                        economy.markets.status(asset, Instant.now()).name()));
            } else {
                LOG.info("Crypto Exchange spot {} {} player={} asset={} quantity={} settlement={}",
                        buy ? "buy" : "sell", id, player, asset, plain(quantity), plain(settled));
                source.sendSuccess(() -> Component.translatable(buy ? "command.crypto_exchange.spot_bought"
                        : "command.crypto_exchange.spot_sold", plain(quantity), asset.name(), plain(settled)), false);
            }
        }));
        return 1;
    }

    private static int setSpotLimit(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var source = context.getSource();
        requireAdministrator(source);
        WorldEconomy economy = EconomyLifecycle.get(source.getServer());
        MarketAsset asset = asset(context);
        BigDecimal limit = readAmount(context);
        UUID administrator = source.getEntity() == null ? new UUID(0, 0) : source.getEntity().getUUID();
        economy.submit(ledger -> {
            ledger.setSpotLimit(UUID.randomUUID(), administrator, asset, limit);
            return null;
        }).whenComplete((unused, error) -> source.getServer().execute(() -> {
            if (error != null) {
                reportError(source, error);
            } else {
                LOG.info("Crypto Exchange supply limit: source={}, asset={}, limit={}",
                        source.getTextName(), asset, plain(limit));
                source.sendSuccess(() -> Component.translatable("command.crypto_exchange.spot_limit", asset.name(),
                        plain(limit)), true);
            }
        }));
        return 1;
    }

    static String plain(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private static int requestTransfer(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        return requestTransfer(context, null);
    }

    private static int requestTransfer(CommandContext<CommandSourceStack> context, MarketAsset asset)
            throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer sender = source.getPlayerOrException();
        var server = source.getServer();
        WorldEconomy economy = EconomyLifecycle.get(server);
        String name = StringArgumentType.getString(context, "recipient");
        BigDecimal amount = readAmount(context);
        var maximum = asset == null ? ExchangeRates.MAX_USDT : ExchangeRates.MAX_TOKEN_QUANTITY;
        if (economy == null || !name.matches("[A-Za-z0-9_]{1,16}")
                || amount.signum() <= 0 || amount.compareTo(maximum) > 0) {
            reject("exchange","transfer_request","invalid_terms_or_storage");throw INVALID_AMOUNT.create();
        }
        ServerPlayer online = server.getPlayerList().getPlayerByName(name);
        if (online != null) {
            offerTransfer(source, sender, economy, online.getUUID(), online.getGameProfile().name(), asset, amount);
        } else {
            var playerDirectory = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
            java.util.concurrent.CompletableFuture.supplyAsync(() -> server.services().nameToIdCache().get(name), net.minecraft.util.Util.ioPool()).thenCompose(profile -> {
                if (profile.isEmpty()) return java.util.concurrent.CompletableFuture.completedFuture(profile);
                var file = playerDirectory.resolve(profile.orElseThrow().id() + ".dat");
                return economy.submit(ledger -> Files.isRegularFile(file))
                        .thenApply(known -> profile.filter(ignored -> known));
            }).whenCompleteAsync((recipient, error) -> {
                if (error == null && recipient.isPresent()) {
                    var value = recipient.orElseThrow();
                    offerTransfer(source, sender, economy, value.id(), value.name(), asset, amount);
                } else {
                    reject("exchange","transfer_request",error!=null?"recipient_lookup_failed":"recipient_unknown");
                    source.sendFailure(Component.translatable("chat.crypto_exchange.transfer_unknown"));
                }
            }, server);
        }
        return 1;
    }

    private static void offerTransfer(CommandSourceStack source, ServerPlayer sender, WorldEconomy economy,
                                      UUID recipient, String name, MarketAsset asset, BigDecimal amount) {
        if (source.getServer().getPlayerList().getPlayer(sender.getUUID()) != sender || sender.getUUID().equals(recipient)) {
            reject("exchange","transfer_request","invalid_sender_or_recipient");
            source.sendFailure(Component.translatable("chat.crypto_exchange.transfer_unknown"));
            return;
        }
        UUID request = UUID.randomUUID();
        UUID sourceTeam = asset == null ? TeamWallet.activeShopTeam(source.getServer(), sender.getUUID()) : null;
        UUID targetTeam = asset == null ? TeamWallet.activeShopTeam(source.getServer(), recipient) : null;
        if(sourceTeam != null && sourceTeam.equals(targetTeam)) {
            source.sendFailure(Component.translatable("command.crypto_exchange.invalid_amount"));
            return;
        }
        var terms = TransferTerms.of(amount, asset,com.sss.cryptoeconomy.AchievementProgress.hasNetherite(sender,com.sss.cryptoeconomy.achievement.AchievementRules.Category.EXCHANGE));
        economy.transferDrafts.put(sender.getUUID(), new WorldEconomy.TransferDraft(request, recipient, name, asset, terms,
                System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(30), sourceTeam,targetTeam));
        Component confirm = Component.translatable("chat.crypto_exchange.transfer_confirm_action").withStyle(style ->
                style.withColor(net.minecraft.ChatFormatting.GREEN).withClickEvent(new ClickEvent.RunCommand(
                        CryptoEconomyCommands.CRYPTO_CLICK_PREFIX + "transfer_confirm " + request)));
        String unit = asset == null ? "USDT" : asset.name();
        source.sendSuccess(() -> Component.translatable("gui.crypto_exchange.transfer_fee_confirm", name, confirm)
                .append("\n").append(Component.translatable("gui.crypto_exchange.transfer_gross", plain(terms.gross()) + " " + unit))
                .append("\n").append(Component.translatable("gui.crypto_exchange.transfer_fee", plain(terms.fee()) + " " + unit))
                .append("\n").append(Component.translatable("gui.crypto_exchange.transfer_net", plain(terms.net()) + " " + unit)), false);
    }

    private enum TransferResult { APPLIED, REPEATED, QUOTE_UNAVAILABLE }

    private static int confirmTransfer(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer sender = source.getPlayerOrException();
        WorldEconomy economy = EconomyLifecycle.get(source.getServer());
        var draft = economy == null ? null : economy.transferDrafts.get(sender.getUUID());
        if (draft == null) {reject("exchange","transfer_confirm","draft_missing");throw INVALID_AMOUNT.create();}
        if (!draft.id().toString().equals(StringArgumentType.getString(context, "request"))) {
            reject("exchange","transfer_confirm","draft_mismatch");throw INVALID_AMOUNT.create();
        }
        if (System.nanoTime() - draft.expiresAt() >= 0) {
            reject("exchange","transfer_confirm","draft_expired");throw INVALID_AMOUNT.create();
        }
        economy.transferDrafts.remove(sender.getUUID());
        UUID senderId = sender.getUUID();
        UUID sourceTeam = draft.asset() == null ? TeamWallet.activeShopTeam(source.getServer(),senderId) : null;
        UUID targetTeam = draft.asset() == null ? TeamWallet.activeShopTeam(source.getServer(),draft.recipient()) : null;
        if(!java.util.Objects.equals(sourceTeam,draft.sourceTeam()) || !java.util.Objects.equals(targetTeam,draft.targetTeam()) || (sourceTeam != null && sourceTeam.equals(targetTeam))) throw INVALID_AMOUNT.create();
        String senderName = sender.getGameProfile().name();
        economy.submit(ledger -> {
                    BigDecimal price = null;
                    if (draft.asset() != null) {
                        var quote = economy.markets.quote(draft.asset(), Instant.now());
                        if (quote == null) return TransferResult.QUOTE_UNAVAILABLE;
                        price = quote.price();
                    }
                    boolean free=com.sss.cryptoeconomy.AchievementProgress.hasNetherite(source.getServer(),senderId,com.sss.cryptoeconomy.achievement.AchievementRules.Category.EXCHANGE);
                    if(TransferTerms.of(draft.terms().gross(),draft.asset(),free).fee().compareTo(draft.terms().fee())!=0)
                        throw new IllegalArgumentException("Transfer quote changed; request a new quote");
                    boolean applied = ledger.transfer(draft.id(), senderId, senderName, draft.recipient(),
                            draft.recipientName(), draft.asset(), draft.terms().gross(), price,free,sourceTeam,targetTeam);
                    return applied ? TransferResult.APPLIED : TransferResult.REPEATED;
                })
                .whenComplete((result, error) -> source.getServer().execute(() -> {
                    if (error != null) {
                        reject("exchange","transfer_confirm","ledger_rejected");
                        reportError(source, error);
                    } else if (result == TransferResult.REPEATED) {
                        reject("exchange","transfer_confirm","already_applied");
                    } else if (result == TransferResult.QUOTE_UNAVAILABLE) {
                        reject("exchange","transfer_confirm","quote_unavailable");
                        source.sendFailure(Component.translatable("gui.crypto_exchange.market_stale"));
                    } else if (result == TransferResult.APPLIED) {
                        if (draft.asset() == null) economy.transferChat.deliver(source.getServer(), economy, draft.recipient());
                        else economy.notify(draft.recipient(), draft.asset(), "transfer", Component.literal(
                                plain(draft.terms().net()) + " " + draft.asset().name()));
                    }
                }));
        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> mutation(String name, UsdtLedger.Operation operation) {
        LiteralArgumentBuilder<CommandSourceStack> command = Commands.literal(name)
                .requires(EconomyCommands::mayAdminister);
        var player = Commands.argument("player", EntityArgument.player());
        var amount = Commands.argument("amount", StringArgumentType.word())
                .executes(context -> mutate(context, operation));
        if (operation == UsdtLedger.Operation.SET) {
            player.then(amount);
        } else {
            player.then(Commands.literal("USDT").then(amount));
        }
        return command.then(player);
    }

    private static BigDecimal readAmount(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        return readDecimal(context, "amount");
    }

    static BigDecimal readDecimal(CommandContext<CommandSourceStack> context, String name) throws CommandSyntaxException {
        String raw = StringArgumentType.getString(context, name);
        if (raw.length() > WALLET_INTEGER_DIGITS + 9 || !AMOUNT.matcher(raw).matches()) {
            throw INVALID_AMOUNT.create();
        }
        return new BigDecimal(raw);
    }

    private static int mutate(CommandContext<CommandSourceStack> context, UsdtLedger.Operation operation)
            throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        requireAdministrator(source);
        ServerPlayer target = EntityArgument.getPlayer(context, "player");
        BigDecimal amount = readAmount(context);
        UUID request = UUID.randomUUID();
        WorldEconomy economy = EconomyLifecycle.get(source.getServer());
        if (economy == null) {
            source.sendFailure(Component.translatable("command.crypto_exchange.storage_unavailable"));
            return 0;
        }
        UUID player = target.getUUID();
        Component name = target.getDisplayName();
        economy.submit(ledger -> {
            ledger.apply(request, operation, player, null, amount);
            return ledger.balance(player);
        }).whenComplete((balance, error) -> source.getServer().execute(() -> {
            if (error != null) {
                reportError(source, error);
                return;
            }
            LOG.info("Crypto Exchange {} operation {}: source={}, target={}, amount={}",
                    operation, request, source.getTextName(), player, amount.toPlainString());
            showBalance(source, name, balance, true);
        }));
        return 1;
    }

    private static int inspect(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        requireAdministrator(source);
        ServerPlayer target = EntityArgument.getPlayer(context, "player");
        WorldEconomy economy = EconomyLifecycle.get(source.getServer());
        if (economy == null) {
            source.sendFailure(Component.translatable("command.crypto_exchange.storage_unavailable"));
            return 0;
        }
        UUID player = target.getUUID();
        Component name = target.getDisplayName();
        economy.submit(ledger -> ledger.balance(player)).whenComplete((balance, error) ->
                source.getServer().execute(() -> {
                    if (error != null) {
                        reportError(source, error);
                    } else {
                        showBalance(source, name, balance, false);
                    }
                }));
        return 1;
    }

    private static void showBalance(CommandSourceStack source, Component player, UsdtLedger.Balance balance,
                                    boolean broadcast) {
        source.sendSuccess(() -> Component.translatable("command.crypto_exchange.balance", player,
                balance.available().stripTrailingZeros().toPlainString(),
                balance.pending().stripTrailingZeros().toPlainString()), broadcast);
    }

    private static void reportError(CommandSourceStack source, Throwable error) {
        String key = error instanceof IllegalArgumentException ? "invalid_amount" : "storage_unavailable";
        source.sendFailure(Component.translatable("command.crypto_exchange." + key));
    }
}
