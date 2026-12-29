package com.sss.cryptoexchange.client;

import com.sss.cryptoexchange.economy.MarketAsset;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.math.BigDecimal;

/** Converts server notices to localized, non-interactive wallet descriptions. */
final class ExchangeNoticePresentation {
    private ExchangeNoticePresentation() {}

    static final String KEY = "gui.crypto_exchange.";
    static net.minecraft.network.chat.MutableComponent label(String suffix, Object... args) { return Component.translatable(KEY + suffix, args); }

    static boolean isCancellation(Component message, String id) {
        if (message.getContents() instanceof TranslatableContents content
                && (content.getKey().endsWith(".order_cancelled") || content.getKey().endsWith(".limit_cancelled"))
                && content.getArgs().length == 1 && id.equals(content.getArgs()[0])) return true;
        return message.getSiblings().stream().anyMatch(child -> isCancellation(child, id));
    }

    static MarketAsset confirmationCoin(Component text) {
        if (text.getContents() instanceof TranslatableContents data) {
            if (data.getKey().endsWith(".futures.summary") && data.getArgs().length > 1) {
                try { return MarketAsset.valueOf(data.getArgs()[1].toString()); }
                catch (IllegalArgumentException ignored) { return null; }
            }
            for (Object argument : data.getArgs()) {
                if (argument instanceof Component child) {
                    MarketAsset asset = confirmationCoin(child);
                    if (asset != null) return asset;
                }
            }
        }
        return null;
    }

    static Component withoutButtons(Component text) {
        if (text.getStyle().getClickEvent() != null) return Component.empty();
        var result = text.plainCopy().withStyle(text.getStyle());
        if (text.getContents() instanceof TranslatableContents data) {
            Object[] args = data.getArgs().clone();
            for (int i = 0; i < args.length; i++) {
                if (args[i] instanceof Component component) args[i] = withoutButtons(component);
            }
            String key = data.getKey();
            if (key.endsWith(".futures.summary")) {
                result = Component.literal(args[1] + " · ").append((Component) args[2]).append(" · " + args[3] + "×\n")
                        .append(label("margin")).append(" " + moneyArgument(args[4]) + " USDT  ·  ")
                        .append(label("notional", moneyArgument(args[5]))).append("\n")
                        .append(label("entry")).append(" " + quoteArgument(args[6]) + "  ·  ")
                        .append(label("liquidation")).append(" " + quoteArgument(args[7]));
            } else if (key.endsWith(".futures.closed")) {
                result = label("position_result", moneyArgument(args[1]), moneyArgument(args[2]));
            } else if (key.endsWith(".futures.close_preview")) {
                result = Component.translatable(key, args[0]).append("\n").append(label("no_fee"));
            } else if (key.endsWith(".futures.open_preview") || key.endsWith(".futures.limit_preview")) {
                result = label("price_warning").append("\n").append((Component) args[0]);
            } else if (key.endsWith(".futures.close_estimate")) {
                result = Component.literal("\n").append(label("position_result", moneyArgument(args[1]), moneyArgument(args[2])));
            } else if (key.equals(KEY + "transfer_gross") || key.equals(KEY + "transfer_fee") || key.equals(KEY + "transfer_net")) {
                String amount = args[0].toString();
                if (amount.endsWith(" USDT")) amount = moneyArgument(amount.substring(0, amount.length() - 5)) + " USDT";
                result = Component.translatable(key, amount).withStyle(text.getStyle());
            } else if (key.equals("chat.crypto_exchange.transfer_confirm") || key.endsWith(".spot_bought") || key.endsWith(".spot_sold")) {
                int amount = key.equals("chat.crypto_exchange.transfer_confirm") ? 1 : 2;
                args[amount] = moneyArgument(args[amount]);
                result = Component.translatable(key, args).withStyle(text.getStyle());
            } else if (key.endsWith(".futures.rules")) {
                result = Component.literal("\n").append(label("stop")).append(" " + args[0] + "  ·  ")
                        .append(label("take")).append(" " + args[1] + "  ·  " + args[2]);
            } else if (key.endsWith(".futures.long") || key.endsWith(".futures.short")) {
                result = label(key.substring(key.lastIndexOf('.') + 1));
            } else if (key.endsWith(".spot_failed") || key.endsWith(".futures.invalid")) {
                result = label("trade_rejected");
            } else if (key.endsWith(".order_saved") || key.endsWith(".order_cancelled")
                    || key.endsWith(".futures.limit_saved") || key.endsWith(".futures.limit_cancelled")
                    || key.endsWith(".futures.protected")) {
                result = label("change_saved");
            } else {
                result = Component.translatable(key, args).withStyle(text.getStyle());
            }
        }
        for (Component child : text.getSiblings()) result.append(withoutButtons(child));
        return result;
    }

    private static String moneyArgument(Object value) {
        String raw = value instanceof Component component ? component.getString() : value.toString();
        try {
            String amount = CompactAmounts.moneyFull(new BigDecimal(raw));
            return raw.startsWith("+") ? "+" + amount : amount;
        } catch (NumberFormatException ignored) {
            return raw;
        }
    }

    private static String quoteArgument(Object value) {
        try { return CompactAmounts.previewQuote(new BigDecimal(value.toString())); }
        catch (NumberFormatException ignored) { return value.toString(); }
    }
}
