---
navigation:
  parent: "category-realty.md"
  title: "Configure placement"
  icon: "minecraft:compass"
  position: 30
---

# Configure placement

<ItemImage id="minecraft:compass" scale="2" />

Use the preview controls to move, rotate or mirror the schematic. Choose **Speed settings** to compare placement pace and labour price for new orders. Old orders keep their saved rates.

| Mode | Blocks/s | USDT per block |
| --- | --- | --- |
| Slow | 4 | 5 |
| Normal | 10 | 15 |
| Fast | 50 | 35 |
| Very fast | 200 blocks/s at 20 TPS, in batches | 75 |
| Instant | Starts without a deliberate wait; up to 750 placements per server tick subject to the batch time budget | 150 |

Use a placement arrow for one block, or hold **Shift** and click it for ten. This moves the schematic, not the player. The placement boundary still applies.

## Read the preview before building

Closing the material list opened from placement returns to the same placement preview, not to the laptop launcher. Use **Back** on the placement screen itself to leave it.

| Counter | What happens in that cell |
| --- | --- |
| Place | A new block goes into the world. This includes replacements. |
| Remove | The old block is cleared and the cell stays empty. |
| Replace | An old block is exchanged for a new one. It is already in **Place**; do not add it again. |

Hold the middle mouse button to look around and use your usual movement and jump keys. Moving the player does not move the schematic. If you have moved this way, **Back** closes the preview rather than reopening the laptop. Leaving the 500-block preview area also closes it. This does not extend the allowed build radius.

## Replacement modes

**Replace blocks** changes existing blocks only where the schematic places something. **Replace fully** can also clear cells explicitly recorded as air. A cell omitted from a structure `.nbt` is not explicit air. A hidden material is not turned into air either. Ignored blocks are not turned into air either.

Both replacement options can destroy blocks. Read the separate review before confirming full replacement. Blocks with stored data and protected positions are still checked. Both replacement options permit removing a plain, empty single chest or barrel only after the server checks that it has no items, loot table, custom name, lock or other stored data. Unoccupied vanilla beds may be removed when both halves are included in the confirmed plan and permitted by the server. Plain enchanting tables, unconfigured beacons, bells and daylight detectors also qualify if they have no protected data and are not in use. Double chests and other unapproved block entities remain protected. The check is repeated before removal; protected positions remain protected.

[Order a building](realty.md) · [Guide index](index.md)
