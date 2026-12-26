---
navigation:
  parent: "category-mining.md"
  title: "Server miner"
  icon: "crypto_economy:server_mining_rig"
  position: 90
item_ids:
  - "crypto_economy:server_mining_rig"
---

# Server miner

<ItemImage id="crypto_economy:server_mining_rig" scale="2" />

Each of the six server bays takes one 170HX cassette. Start with one bay; a full server needs six times the compute power supply, plus the same chassis overhead.

Hoppers and compatible item pipes can insert working cassettes from any side of either half of the server, even while it is on. Switch the server off to extract a cassette.

## Commission the server

1. If buying it in the shop, study the basic mining rig before researching the server miner. Purchase price and research fee are separate.
2. Supply FE, insert a working cassette and choose a coin and payout recipient.
3. Start mining. If adding another cassette stops production, check the FE/t your power source can deliver.

## Default load, without upgrades

| Bays in use | MH/s | FE/t total |
| --- | --- | --- |
| 1 / 6 | 729 | 2,270 |
| 6 / 6 | 4,374 | 13,520 |

## Keep the units straight

Default energy storage is 150,000 FE, independent of achievement ownership and upgrades. Hash rate measures mining speed, not USDT income: the machine produces the coin you selected.

## Nominal hourly mining output

One coin at a time, continuous power, default settings, no upgrades and 20 ticks per second. These examples show virtual coins, not USDT or guaranteed payouts.

| Setup | BTC / hour | ETH / hour |
| --- | --- | --- |
| 1 × 170HX cassette | 0.2278125 | 7.59375 |
| 6 × 170HX cassettes | 1.366875 | 45.5625 |

<RecipesFor id="crypto_economy:server_mining_rig" fallbackText="" />


**Netherite Mining:** the original owner’s server miner holds up to 128 Speed cards at default settings, rather than 96; additional cards continue to increase power demand. See [Achievements](achievements.md).

## Related reading

- [Server cassettes](cassette.md)
- [Mining payouts](payouts.md)

[Mining & payouts](category-mining.md)
