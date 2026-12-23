package com.sss.cryptoexchange.client;

import com.sss.cryptoexchange.network.ExchangeWire.ValuePoint;
import java.math.BigDecimal;
import java.util.List;

public final class ExchangeWalletHourTest {
    public static void main(String[] args) {
        long now=12_000_017L, cutoff=8_400_000L;
        var prior=new ValuePoint(cutoff,money("100"));
        var changed=ExchangeWalletHour.change(money("133.50"),List.of(
                new ValuePoint(cutoff-60_000,money("46")),prior,
                new ValuePoint(cutoff+60_000,money("140"))),now);
        check(changed.amount().compareTo(money("33.50"))==0&&changed.percent().compareTo(money("33.50"))==0,"chooses the minute at the hour boundary");
        var loss=ExchangeWalletHour.change(money("40"),List.of(new ValuePoint(cutoff-60_000,money("80"))),now);
        check(loss.amount().compareTo(money("-40"))==0&&loss.percent().compareTo(money("-50"))==0,"minute tolerance and negative movement");
        var zero=ExchangeWalletHour.change(money("7"),List.of(new ValuePoint(cutoff,BigDecimal.ZERO)),now);
        check(zero.amount().compareTo(money("7"))==0&&zero.percent()==null,"zero baseline does not render fictitious percent");
        check(ExchangeWalletHour.change(money("40"),List.of(new ValuePoint(cutoff-180_000,money("80"))),now)==null,
                "old data cannot stand in for an hour-old quote");
        check(ExchangeWalletHour.change(null,List.of(prior),now)==null,"partial valuations are not compared");
        check(ExchangeWalletHour.change(money("40"),List.of(new ValuePoint(cutoff+60_000,money("80"))),now)==null,
                "new accounts do not use points newer than the hour");
        System.out.println("Wallet hour: exact signed units/percentage, bounded past anchor, zero and missing data passed.");
    }
    private static BigDecimal money(String n){return new BigDecimal(n);}
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
}
