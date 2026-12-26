---
navigation:
  parent: "category-exchange.md"
  title: "Futures: open and close a position"
  icon: "minecraft:blaze_rod"
  position: 160
---

# Futures: open and close a position

<ItemImage id="minecraft:blaze_rod" scale="2" />

## Open a position in the game

1. In advanced view, open **Futures → Markets** and choose an available futures pair. Select **Long** if you expect the price to rise, or **Short** if you expect it to fall. Choose **Market** for immediate execution. Futures require a live, available market.

2. Enter your **Margin** in free in-game USDT. This is collateral, not a coin quantity. Set **Leverage** with the slider. In a compact window, press the displayed multiplier to open the slider. Use it to select 10× if needed; there is no separate 10× preset.

3. Check the margin, position size and liquidation price, then press **Open Long** or **Open Short** for the selected direction. Example: 10 in-game USDT in margin at 10× gives a position size of 100 USDT. This is not a USDT credit or a purchase of spot coins.


## Close a position

4. Open **Futures → Positions**, select the row for the pair and direction you want to close, and choose **Close position**. Opening an opposite position does not close this one.

5. After closing, check **History → Futures**. While the position is open, its result changes with the price. If the price moves against you far enough, the exchange may liquidate the position before you close it.


## Leverage limit

The usual server limit is 125×. A player with earned Netherite Exchange can use the 150× preset or slider limit while the reward is enabled. The server validates the entitlement when placing or executing an order; a displayed button alone cannot grant it. See [Achievements](achievements.md).

## Related reading

- [Spot: trade coins at market or limit](exchange_spot.md)
- [Portfolio: free funds, reserves and positions](exchange_portfolio.md)
- [History: find a transaction](exchange_history.md)

[Exchange guide](category-exchange.md)
