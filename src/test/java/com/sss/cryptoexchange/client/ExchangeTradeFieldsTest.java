package com.sss.cryptoexchange.client;

import java.math.BigDecimal;

/** Regression cases for the same field codecs used by spot and futures widgets. */
public final class ExchangeTradeFieldsTest {
    private static void require(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }

    public static void main(String[] args) {
        require(ExchangeTradeFields.amountInput("") && ExchangeTradeFields.amountValue("") == null, "empty edit");
        require(ExchangeTradeFields.decimalInput(",") && ExchangeTradeFields.decimalValue(",") == null, "partial quote");
        require(new BigDecimal("1250").compareTo(ExchangeTradeFields.amountValue("1,25K")) == 0, "localized suffix");
        require(ExchangeTradeFields.amountInput("9".repeat(25)), "maximum whole digits");
        require(!ExchangeTradeFields.amountInput("9".repeat(26)), "too many whole digits");
        require(!ExchangeTradeFields.amountInput("9".repeat(23) + "K"), "suffix crosses whole-digit limit");
        require(ExchangeTradeFields.amountInput("0.00000001"), "amount precision");
        require(!ExchangeTradeFields.amountInput("0.000000001"), "excess amount precision");
        require(ExchangeTradeFields.decimalValue("0." + "0".repeat(23) + "1") != null, "24-digit quote");
        require(ExchangeTradeFields.decimalValue("0." + "0".repeat(24) + "1") == null, "25-digit quote");
        require(!ExchangeTradeFields.amountInput("-1") && ExchangeTradeFields.amountValue("-1") == null, "negative amount");
        require(!ExchangeTradeFields.decimalInput("1e8"), "no scientific notation");
        require(ExchangeTradeFields.validProtectionInput("", null), "blank stop field");
        require(!ExchangeTradeFields.validProtectionInput("bad", null), "invalid stop field");
        require(ExchangeTradeFields.protectionArgument("", null).equals("0"), "disabled protection");
        require(ExchangeTradeFields.protectionArgument("0,2500", null).equals("0.25"), "absolute protection");
        require(ExchangeTradeFields.protectionArgument("ignored", new BigDecimal("1.250")).equals("r1.250"), "relative protection");
    }
}
