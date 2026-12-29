package com.sss.cryptoexchange.client;

import com.sss.cryptoeconomy.NumericInput;

import java.math.BigDecimal;

/** Editing, parsing and wire text for the wallet amount, quote and protection fields. */
final class ExchangeTradeFields {
    private ExchangeTradeFields() {}

    static boolean amountInput(String value) { return numericInput(value, 25, 8); }
    static BigDecimal amountValue(String value) { return numericValue(value, 25, 8); }

    static boolean decimalInput(String value) { return numericInput(value, 25, 24); }
    static BigDecimal decimalValue(String value) { return numericValue(value, 25, 24); }

    static boolean numericInput(String value, int wholeDigits, int fractionDigits) {
        if (!NumericInput.accepts(value, false)) return false;
        if (NumericInput.hasSuffix(value)) return numericValue(value, wholeDigits, fractionDigits) != null;
        int split = Math.max(value.indexOf('.'), value.indexOf(','));
        return split < 0 ? value.length() <= wholeDigits
                : split <= wholeDigits && value.length() - split - 1 <= fractionDigits;
    }

    static BigDecimal numericValue(String text, int wholeDigits, int fractionDigits) {
        var parsed = NumericInput.parse(text, false);
        if (parsed == null) return null;
        var exact = parsed.stripTrailingZeros();
        return exact.scale() <= fractionDigits && (long) exact.precision() - exact.scale() <= wholeDigits
                ? exact : null;
    }

    static boolean validProtectionInput(String text, BigDecimal relative) {
        return relative != null || text.isBlank() || decimalValue(text) != null;
    }

    static String protectionArgument(String text, BigDecimal relative) {
        if (relative != null) return "r" + relative.toPlainString();
        var value = decimalValue(text);
        return value != null && value.signum() > 0 ? value.toPlainString() : "0";
    }
}
