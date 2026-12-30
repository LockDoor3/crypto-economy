package com.sss.cryptoexchange.network;

import com.google.gson.Gson;
import com.sss.cryptoexchange.economy.MarketAsset;

import java.math.BigDecimal;
import java.util.List;

import static com.sss.cryptoexchange.network.ExchangeWire.*;

public final class ExchangeWireTest {
    public static void main(String[] args) {
        var accountingBalance = new BigDecimal("999999999999999999999999.99999999");
        var tinyPrice = new BigDecimal("0.000000000123456789");
        var disconnected = new Quote(MarketAsset.SHIB, null, null, null, null, null, null, null, null, "UNKNOWN");
        var staleFuture = new Quote(MarketAsset.ATOM, null, BigDecimal.ONE, null, null, null,
                null, null, null, "TRADING", 0, new LastSpotDisplay(tinyPrice, 23_345L));
        var active = new Quote(MarketAsset.PEPE, tinyPrice, tinyPrice, BigDecimal.ZERO, tinyPrice, tinyPrice,
                BigDecimal.ONE, BigDecimal.TEN, BigDecimal.TEN, "TRADING");
        var account = new Account("5000", accountingBalance, accountingBalance, BigDecimal.ZERO, accountingBalance,
                true, List.of(), List.of(), List.of(), List.of(), null,
                List.of(new ValuePoint(1800000000000L, accountingBalance)), MarketAsset.PEPE,
                List.of(new TradeMarker(1800000000000L, tinyPrice, true)));
        var original = new Reply(12, Query.ACCOUNT, MarketAsset.PEPE, "1m", 1, true, List.of(disconnected, active, staleFuture),
                account, List.of(), List.of(), new Health("LIVE", "LIVE", "RETRYING"));
        var gson = new Gson();
        var restored = gson.fromJson(gson.toJson(original), Reply.class);
        var displayOnly = restored.quotes().get(2);
        if (displayOnly.price() != null || !displayOnly.lastSpot().equals(staleFuture.lastSpot()))
            throw new AssertionError("Stale futures informational price must remain separate from execution price");
        if (!original.equals(restored)) {
            throw new AssertionError("UI packet snapshot did not survive serialization exactly");
        }
        var fundingTeam=java.util.UUID.randomUUID();
        var shared = new Account(account.emc(),account.free(),account.total(),account.pending(),account.equity(),
                account.partial(),account.holdings(),account.positions(),account.spotOrders(),account.futuresOrders(),
                account.stats(),account.series(),account.markerAsset(),account.markers(),account.rates(),account.allocation(),
                account.portfolio(),account.futuresCapacity(),fundingTeam);
        if(!fundingTeam.equals(gson.fromJson(gson.toJson(shared),Account.class).fundingTeam()))throw new AssertionError("Shared account marker lost");
        var oldAccount=gson.toJsonTree(account).getAsJsonObject();oldAccount.remove("fundingTeam");
        if(gson.fromJson(oldAccount,Account.class).sharedBalance())throw new AssertionError("Old packet must default to personal");
        System.out.println("UI packet preserves exact amounts, server status and unavailable quotes.");
    }
}
