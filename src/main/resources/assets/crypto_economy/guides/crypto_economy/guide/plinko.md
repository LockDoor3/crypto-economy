---
navigation:
  parent: "category-games.md"
  title: "Plinko"
  icon: "minecraft:slime_ball"
  position: 230
---

# Plinko

<ItemImage id="minecraft:slime_ball" scale="2" />

Plinko settles a drop using the bottom slot where the chip finishes. A slot’s label shows its payout factor.

## Drop a chip

1. Set the virtual stake, number of rows and risk level. Check the factors shown in the bottom slots for that setup.
2. Start the drop. The chip’s route is an animation; the final slot is what settles the round.
3. Compare the displayed result with the stake and check the settled round in History.

## Read a slot’s payout

For one chip, a factor below 1 returns less than its stake, 1 returns the stake amount, and above 1 returns more. The 100-ball option launches a batch and charges the stake for 99 balls.

Individual chips still use the existing 200 ms interval, with up to 30 individual chips in flight. The configured shared Gambling cooldown starts only after the final chip of the series settles; it does not interrupt an active series.

## Related reading

[How the games work](games.md)

[Games](category-games.md)
