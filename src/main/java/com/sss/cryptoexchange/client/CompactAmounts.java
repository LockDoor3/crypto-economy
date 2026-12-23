package com.sss.cryptoexchange.client;

import net.minecraft.network.chat.Component;


import java.math.BigDecimal;
import java.math.RoundingMode;
import java.math.MathContext;
import java.text.DecimalFormatSymbols;
import java.text.DecimalFormat;
import java.util.Locale;

public final class CompactAmounts {
    private static final BigDecimal MILLION = BigDecimal.valueOf(1_000_000);
    private static final BigDecimal PORTFOLIO_COMPACT_AT = new BigDecimal("1000000000000000");
    private static final ThreadLocal<DecimalFormat> MONEY = ThreadLocal.withInitial(() -> {
        var format = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));
        format.setRoundingMode(RoundingMode.HALF_UP);
        return format;
    });

    private CompactAmounts() {}

    static String format(BigDecimal amount) {
        return format(amount, 6);
    }

    static String format(BigDecimal amount, int precision) {
        if (amount == null) return "—";
        BigDecimal value = amount.stripTrailingZeros();
        int digits = value.signum() == 0 ? 0 : value.precision() - value.scale() - 1;
        if (digits < 3) return value.round(new MathContext(precision, RoundingMode.DOWN)).stripTrailingZeros().toPlainString();
        return abbreviated(value, digits, Math.min(2, precision - 1), RoundingMode.DOWN);
    }

    static String money(BigDecimal amount) {
        if (amount == null) return "—";
        if (amount.abs().compareTo(MILLION) < 0) return MONEY.get().format(amount);
        BigDecimal value = amount.stripTrailingZeros();
        return abbreviated(value, value.precision() - value.scale() - 1, 2, RoundingMode.HALF_UP);
    }

    static boolean portfolioCompact(BigDecimal amount) {
        return amount != null && amount.abs().compareTo(PORTFOLIO_COMPACT_AT) >= 0;
    }

    static String portfolioMoney(BigDecimal amount) {
        return portfolioCompact(amount) ? money(amount) : moneyFull(amount);
    }

    public static String moneyFull(BigDecimal amount) {
        if (amount == null) return "—";
        return MONEY.get().format(amount);
    }

    /** History tooltips show the full journal precision while ordinary amounts keep cents padding.
     * Compact rows also keep subcent values visible rather than displaying a signed zero.
     */
    static String historyMoney(BigDecimal amount, boolean exact) {
        if (amount == null) return "-";
        boolean subcent = amount.signum() != 0 && amount.abs().compareTo(new BigDecimal("0.01")) < 0;
        if (subcent || exact && amount.stripTrailingZeros().scale() > 2) return groupedExact(amount);
        return exact ? moneyFull(amount) : money(amount);
    }

    record InlineMoney(String prefix,String ticker) {}
    static InlineMoney inlineMoney(String value,boolean amountField,java.util.function.Predicate<String> hasIcon) {
        int split=amountField?value.lastIndexOf(' '):-1;
        if(split<0)return new InlineMoney(value,null);
        String unit=value.substring(split+1);
        return !hasIcon.test(unit)?new InlineMoney(value,null):new InlineMoney(value.substring(0,split+1),unit);
    }

    static String signedHistoryMoney(BigDecimal value) {
        return (value.signum()>0?"+":value.signum()<0?"−":"")+historyMoney(value.abs(),true);
    }

    static final String USDT_SUFFIX = " USDT";

    static String withUnit(String value, String suffix) {
        return value.equals("—") || value.equals("-") ? value : value + suffix;
    }

    static String usdt(String value) { return withUnit(value, USDT_SUFFIX); }

    static String quote(BigDecimal amount) { return usdt(quoteNumber(amount)); }

    static String quoteNumber(BigDecimal amount) {
        if(amount!=null&&amount.signum()>0&&amount.setScale(2,RoundingMode.HALF_UP).signum()==0)return "< 0.01";
        return moneyFull(amount);
    }

    static String previewQuote(BigDecimal amount) {
        return quote(amount);
    }

    static String maximumQuantity(BigDecimal amount) {
        if (amount == null) return "—";
        BigDecimal value = amount.stripTrailingZeros();
        int exponent = value.signum() == 0 ? 0 : value.precision() - value.scale() - 1;
        int scale = Math.min(63, Math.max(0, exponent / 3 * 3));
        int decimals = exponent < 0 ? Math.max(2, 1 - exponent) : 2;
        BigDecimal displayed = value.movePointLeft(scale).setScale(decimals, RoundingMode.DOWN).stripTrailingZeros();
        String number = scale == 0 ? groupedExact(displayed)
                : Component.translatable("gui.crypto_exchange.scale." + scale, displayed.toPlainString()).getString();
        return (displayed.movePointRight(scale).compareTo(value) == 0 ? "" : "~") + number;
    }

    static String compactQuantity(BigDecimal amount) {
        return amount == null || amount.abs().compareTo(BigDecimal.valueOf(1000)) < 0
                ? groupedExact(amount) : compactMoney(amount);
    }

    static String compactMoney(BigDecimal amount) {
        if (amount == null) return "—";
        int exponent = amount.precision() - amount.scale() - 1;
        return exponent < 3 ? moneyFull(amount) : abbreviated(amount, exponent, 2, RoundingMode.HALF_UP);
    }

    private static String abbreviated(BigDecimal value, int digits, int fraction, RoundingMode rounding) {
        int scale = Math.min(63, digits / 3 * 3);
        return Component.translatable("gui.crypto_exchange.scale." + scale,
                value.movePointLeft(scale).setScale(fraction, rounding).stripTrailingZeros().toPlainString()).getString();
    }

    static String groupedExact(BigDecimal amount) {
        if (amount == null) return "—";
        return groupedText(exact(amount));
    }

    /** Format canonical wire/ledger values for display without changing their input syntax. */
    public static String groupedText(String value) {
        if (value == null || value.isEmpty()) return value;
        int first = value.charAt(0) == '-' || value.charAt(0) == '+' ? 1 : 0;
        int dot = value.indexOf('.');
        if (first == value.length() || dot == value.length() - 1) return value;
        for (int i = first; i < value.length(); i++) {
            if (i == dot) continue;
            if (value.charAt(i) < '0' || value.charAt(i) > '9') return value;
        }
        int end = dot < 0 ? value.length() : dot;
        var result = new StringBuilder();
        for (int i = 0; i < end; i++) {
            if (i > first && (end - i) % 3 == 0) result.append(',');
            result.append(value.charAt(i));
        }
        if (dot >= 0) result.append('.').append(value.substring(end + 1));
        return result.toString();
    }

    /** Display-only presentation of the payout tooltip's already-calculated values. */
    public static java.util.List<Component> miningTooltip(String coin, BigDecimal amount, BigDecimal price) {
        return com.sss.cryptoeconomy.client.MiningValueTooltip.lines(coin, amount, price);
    }

    static String exact(BigDecimal amount) { return amount == null ? "—" : amount.stripTrailingZeros().toPlainString(); }
}
