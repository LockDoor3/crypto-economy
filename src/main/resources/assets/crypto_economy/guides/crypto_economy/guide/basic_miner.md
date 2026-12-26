---
navigation:
  parent: "category-mining.md"
  title: "Basic mining rig"
  icon: "crypto_economy:basic_mining_rig"
  position: 80
item_ids:
  - "crypto_economy:basic_mining_rig"
---

# Basic mining rig

<ItemImage id="crypto_economy:basic_mining_rig" scale="2" />

Start with one working GPU. Adding more cards raises both the rig’s hash rate and the power it needs each tick.

Hoppers and compatible item pipes can insert working GPUs from any side, even while the rig is on. Switch the rig off to extract a GPU.

## First start

1. Supply FE to the rig and place a working GPU in a compute slot.
2. Choose a coin and check the payout recipient before enabling the machine.
3. Check production and energy together. If the rig keeps stopping, check the FE supply and the redstone mode.

## Two unmodified examples

| Installed GPUs | MH/s | FE/t total |
| --- | --- | --- |
| 1 × RTX 2060 Super | 32 | 120 |
| 6 × CMP 170HX | 1,458 | 4,520 |

## Size the power connection

These totals already include the chassis draw of 20 FE/t. The 35,000 FE default buffer stores energy; it is not the amount of energy the rig produces or needs every tick.

## Nominal hourly mining output

One coin at a time, continuous power, default settings, no upgrades and 20 ticks per second. These examples show virtual coins, not USDT or guaranteed payouts.

| Setup | BTC / hour | ETH / hour |
| --- | --- | --- |
| 1 × RTX 2060 Super | 0.01 | ⅓ |
| 6 × CMP 170HX | 0.455625 | 15.1875 |

<RecipesFor id="crypto_economy:basic_mining_rig" fallbackText="" />


**Netherite Mining:** the original owner’s eligible basic rig holds up to 96 Speed cards at default settings, rather than 64; cards 65–80 add 5 percentage points each to base power (orange), and 81–96 add 10 each (red). The default buffer does not change with achievements. See [Achievements](achievements.md).

## Related reading

- [Graphics cards](gpu.md)
- [Mining payouts](payouts.md)

[Mining & payouts](category-mining.md)
