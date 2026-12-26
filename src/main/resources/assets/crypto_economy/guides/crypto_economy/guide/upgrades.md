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

With default server settings, each Speed card adds 2% of base hash rate. Basic rigs and ASICs accept up to 64; the server miner takes up to 96. On all three machines, cards 65–80 add 5 percentage points each to the base power multiplier (orange), and cards 81 and above add 10 points each (red). Each card still gives the same configured hash-rate gain. Up to 16 Efficiency cards reduce consumption by configured steps (2% by default).

## Install a stack by hand

Hold the cards and Shift + right-click a basic rig, server miner or ASIC, even while it is running. Only the number that fits is inserted; the rest stays in your hand.

## Before adding more speed

Check available FE and module wear first. Compare the machine’s displayed demand before and after the change; a higher speed setting is of little use if power keeps cutting out.

<RecipesFor id="crypto_economy:upgrade_energy" fallbackText="" />

<RecipesFor id="crypto_economy:upgrade_muffling" fallbackText="" />

<RecipesFor id="crypto_economy:upgrade_speed" fallbackText="" />


## Netherite capacity

With default limits, the original owner's earned Netherite Mining increases a basic rig and ASIC from 64 to 96 Speed cards and a server miner from 96 to 128. Ownership is stored when the machine is first placed and survives ordinary removal/reinstallation or transfer. The fixed default batteries are 35,000 / 20,000 / 150,000 FE for Basic / ASIC / Server, independent of the perk. See [Achievements](achievements.md).

## Related reading

- [ASIC ROCK](asic.md)

[Hardware](category-hardware.md)
