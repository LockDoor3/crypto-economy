package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.math.BigInteger;

public final class ExchangeRatesTest {
    public static void main(String[] args) {
        ExchangeRates rates = new ExchangeRates(decimal("100"), decimal("0.5"), decimal("5"));
        check("10000", rates.purchaseCost(decimal("100")));
        check("9950", rates.withdrawalProceeds(decimal("100")));
        check("501", rates.purchaseCost(decimal("5.00000001")));
        check("497", rates.withdrawalProceeds(decimal("5")));
        check("10000000000000000000000000000", rates.purchaseCost(ExchangeRates.MAX_USDT));
        if (ExchangeRates.MAX_USDT.compareTo(decimal("100000000000000000000000000")) != 0) {
            throw new AssertionError("Wallet cap must be 100 septillion virtual USDT");
        }
        expectInvalid(() -> rates.purchaseCost(decimal("4.99")));
        expectInvalid(() -> rates.purchaseCost(decimal("-5")));
        expectInvalid(() -> rates.purchaseCost(decimal("5.000000001")));
        expectInvalid(() -> rates.withdrawalProceeds(ExchangeRates.MAX_USDT.add(decimal("0.00000001"))));
        expectInvalid(() -> new ExchangeRates(decimal("1000000000000000000000001"), decimal("0"), decimal("5")));
        expectInvalid(() -> new ExchangeRates(decimal("100"), decimal("101"), decimal("5")));

        ExchangeRates changed = new ExchangeRates(decimal("200"), decimal("0.5"), decimal("5"));
        check("19900", changed.withdrawalProceeds(decimal("100")));
    }

    private static BigDecimal decimal(String value) {
        return new BigDecimal(value);
    }

    private static void check(String expected, BigInteger actual) {
        if (!new BigInteger(expected).equals(actual)) {
            throw new AssertionError("Expected " + expected + ", got " + actual);
        }
    }

    private static void expectInvalid(Runnable operation) {
        try {
            operation.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Expected invalid input to be rejected");
    }
}
