---
navigation:
  parent: "category-exchange.md"
  title: "Simple wallet: buy and sell coins"
  icon: "minecraft:gold_ingot"
  position: 140
---

# Simple wallet: buy and sell coins

<ItemImage id="minecraft:gold_ingot" scale="2" />

The USDT balance is displayed in full with digit grouping below 10 septillion USDT (10^25); at or above that threshold it may be abbreviated. This is display formatting only.

## Your first spot trade

1. Open the laptop and choose **Wallet**. Press **Buy** and select any coin available for purchase. Selecting a coin row in the wallet instead opens its chart; it does not place an order.

2. Enter the amount to spend in in-game USDT, or enter how much of the selected coin you want to buy. The other field updates at the current quote. Check both numbers, then press **Buy**.

3. To sell, return to **Wallet → Sell** and select the coin. Enter how much to sell and check the USDT total before pressing **Sell**. Only the free balance can be sold. Find your trades in **History → Spot**.


## Reading the wallet

**Total Portfolio** includes in-game USDT and holdings that can be valued. If one quote is missing, its holding is left out of the subtotal until the price returns; the coins have not disappeared. The total is always displayed in full with digit grouping, never with an abbreviated unit. The one-hour change is a separate figure. A dash there means there is no suitable comparison.

Pinned coins stay at the top in the wallet and the Buy list. Sell shows only coins with a positive free balance, even if a hidden coin is pinned. Open a coin to inspect its chart (day, week, month or year) or pin it. **Send** opens a transfer to another player, not a sale.


Click the coin icon or price text in the header of its simple-mode chart to open the same coin information dialog used by the advanced Info button. This does not start a trade or change the pin.

## Switch views

Choose **Settings → Advanced view** for limit orders and futures. Both views use the same in-game wallet and history. Spot purchases do not use leverage.

The interface remembers navigation, chart periods and order controls. Entered amounts and unsubmitted transactions are not resumed automatically.


## Exchange achievement reward

Earned Netherite Exchange removes the fee on the owner’s player-to-player transfers and raises the personal futures cap from 125× to 150×. Normal transfers use the 2% fee (rounded down at that asset’s precision); the reward does not change trade prices or other players’ fees. See [Achievements](achievements.md).

Live Crypto is enabled by default on the server. A brief transport outage retains already confirmed prices for at most the configured freshness window (10 seconds by default, including the boundary). Quiet Spot pairs can be re-confirmed by a fresh official observation with the same last-trade ID and price. Futures keep the true last-traded price using a checked provider snapshot and still require an independently fresh mark price. The original transaction time is retained. A failed, stale or contradictory response cannot renew a confirmation. Paused pairs and expired confirmations cannot authorize orders; last accepted or bundled reference prices then remain display-only. A new world without a network uses bundled reference prices until live data recovers. After two fresh confirmations of the Spot feed, pending live orders are checked even when the price is unchanged. Delayed responses cannot overwrite newer accepted prices. An administrator can explicitly disable Live Crypto for fixed-price ordinary Spot purchases/sales; advanced Spot orders and Futures remain unavailable.

The mod requests Spot metadata only for its 20 supported coins, compresses market responses and limits network wait time. A transport timeout or connection reset can switch once to another official Binance Spot host; provider restrictions, rate limits, invalid responses and cancelled requests never trigger that switch. Successful changes retain the official price source for the current session.

During a temporary frozen connection, already-loaded candle history remains visible in the same open wallet. Its selected coin, market, interval and historical scroll position are retained. No new candles are fabricated; loading more history resumes after recovery. Explicitly disabling Live Crypto keeps the existing static-price behavior.

## Related reading

- [Spot: trade coins at market or limit](exchange_spot.md)
- [Futures: open and close a position](exchange_futures.md)
- [Portfolio: free funds, reserves and positions](exchange_portfolio.md)
- [History: find a transaction](exchange_history.md)
- [Mining payouts](payouts.md)

[Wallet guide](category-exchange.md)
