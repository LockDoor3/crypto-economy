package com.sss.cryptoexchange.client;

import java.math.BigDecimal;

public final class HistoryMoneyTest {
    public static void main(String[] args) {
        for (boolean exact : new boolean[]{true, false}) {
            verify("0.00000001", exact, "0.00000001");
            verify("-0.00000001", exact, "-0.00000001");
            verify("0.00999999", exact, "0.00999999");
            verify("0", exact, "0.00");
            verify("1200.10", exact, "1,200.10");
        }
        verify("123456789012345678901234.00000001", true, "123,456,789,012,345,678,901,234.00000001");
        verify("1.23456789", true, "1.23456789");
        verify("1.23456789", false, "1.23");
        for(String ticker:new String[]{"USDT","BTC","ETH","3X"}){
            String sample="−1,000,000.12345678 "+ticker;
            var parts=CompactAmounts.inlineMoney(sample,true,ticker::equals);
            if(!parts.prefix().equals("−1,000,000.12345678 ")||!ticker.equals(parts.ticker()))throw new AssertionError("inline "+ticker);
            if(CompactAmounts.inlineMoney(sample,false,ticker::equals).ticker()!=null
                    ||CompactAmounts.inlineMoney(sample,true,v->false).ticker()!=null)
                throw new AssertionError("no image in free text or for unknown assets");
        }
        if(!"−0.00000001".equals(CompactAmounts.signedHistoryMoney(new BigDecimal("-0.00000001")))
                ||!"+1,000.00".equals(CompactAmounts.signedHistoryMoney(new BigDecimal("1000")))
                ||!"0.00".equals(CompactAmounts.signedHistoryMoney(BigDecimal.ZERO)))throw new AssertionError("signed futures P&L");
        System.out.println("USDT history: smallest debits/credits, regular cents, huge exact totals and compact rows passed.");
    }

    private static void verify(String input, boolean exact, String expected) {
        String actual = CompactAmounts.historyMoney(new BigDecimal(input), exact);
        if (!expected.equals(actual)) throw new AssertionError(input + ": " + actual + " != " + expected);
    }
}
