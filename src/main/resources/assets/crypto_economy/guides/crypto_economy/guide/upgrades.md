---
navigation:
  parent: "category-hardware.md"
  title: "Upgrade cards"
  icon: "crypto_economy:upgrade_energy"
  position: 60
item_ids:
  - "crypto_economy:upgrade_energy"
  - "crypto_economy:upgrade_muffling"
  - "crypto_economy:upgrade_speed"
---

# Upgrade cards

<Row>
  <ItemImage id="crypto_economy:upgrade_energy" scale="2" />

  <ItemImage id="crypto_economy:upgrade_muffling" scale="2" />

  <ItemImage id="crypto_economy:upgrade_speed" scale="2" />
</Row>

Upgrade cards change an existing machine. They do not replace the GPU or cassette a rig needs to produce anything.

## Match the upgrade to the problem

| Card | Choose it when… |
| --- | --- |
| Speed | You have power to spare and want more output |
| Efficiency | Power draw is the constraint |
| Muffling | You want quieter operation |

With default server settings, each Speed card adds 2% of base hash rate. Basic rigs and ASICs accept up to 64; the server miner takes up to 96. In the server miner, cards 65–80 add 5% each to the base power multiplier, and cards 81–96 add 10% each, without extra speed per card. Up to 16 Efficiency cards reduce consumption by configured steps (2% by default).

## Install a stack by hand

Hold the cards and Shift + right-click a basic rig, server miner or ASIC, even while it is running. Only the number that fits is inserted; the rest stays in your hand.

## Before adding more speed

Check available FE and module wear first. Compare the machine’s displayed demand before and after the change; a higher speed setting is of little use if power keeps cutting out.

<RecipesFor id="crypto_economy:upgrade_energy" fallbackText="" />

<RecipesFor id="crypto_economy:upgrade_muffling" fallbackText="" />

<RecipesFor id="crypto_economy:upgrade_speed" fallbackText="" />

## Related reading

- [ASIC ROCK](asic.md)

[Hardware](category-hardware.md)
