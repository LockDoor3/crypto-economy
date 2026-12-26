---
navigation:
  parent: "category-mining.md"
  title: "Mining payouts"
  icon: "minecraft:gold_nugget"
  position: 110
---

# Mining payouts

<ItemImage id="minecraft:gold_nugget" scale="2" />

A miner produces one selected coin for its chosen recipient. The mined coin is not automatically sold for USDT.

Each copied miner gets its own mining identity. Copied unpaid work is not counted again; hardware, wear and settings are kept. A normal block move retains the original unfinished period when it matches the server record.

## Read the payout screen

| Amount | Meaning |
| --- | --- |
| Produced | Total coin generated |
| Paid | Already credited to the recipient |
| Produced − paid | Amount still awaiting credit |

## When the balance does not move

1. On the machine, check the selected coin and recipient. On the laptop, look at that same coin in Mining Payouts.
2. Allow a full mining window: 1,200 running game ticks are about one minute at 20 TPS. A paused or slow world takes longer in real time.
3. Compare produced and paid, then check the coin balance, not the USDT balance. To obtain USDT, sell the coin on Spot.

If **Produced** is ahead of **Paid**, some coins may still belong to an open mining window. If crediting a completed window fails, the miner queues the unpaid credit for another attempt after 600 world ticks (about 30 seconds at 20 TPS). Check the same recipient's [transaction history](exchange_history.md) rather than counting a queued amount as spendable.

## Server mining settings

In **Server settings → Mining**, the payout multiplier defaults to 1× and can range from 0.1× to 100×. It affects newly accrued coins from all miners, not power consumption, wear, speed or efficiency upgrades, or already accrued production. Disabling mining stops accrual, FE use and wear and blocks new trades and research of mining equipment. Re-enabling retains installed components, prior research and pending credits.

## Example: one coin, one hour

At default settings with continuous power, one RTX 2060 Super at 32 MH/s has nominal output of 0.01 BTC per hour. The ASIC at 96 MH/s has three times the nominal output: 0.03 BTC. Actual production varies.


## Mining achievement

Only confirmed payouts advance mining achievements. USDT value is fixed using the price at payout time; later exchange changes do not revalue it. Older payouts whose quote was not recorded are not given a guessed USDT value. See [Achievements](achievements.md).

## Related reading

- [Crypto exchange](exchange.md)

[Mining & payouts](category-mining.md)
