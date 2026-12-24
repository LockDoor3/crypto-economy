---
navigation:
  parent: "category-realty.md"
  title: "Construction errors"
  icon: "minecraft:barrier"
  position: 40
---

# Construction errors

<ItemImage id="minecraft:barrier" scale="2" />

**File missing or unreadable:** open the current instance’s schematic folder, unpack the file, check its format, and refresh. An oversized file or schematic can be rejected when reading it.

**Site blocked:** move the preview to generated, loaded terrain within the allowed radius and world border. Step out of the way if the preview intersects your player. The mod checks occupied positions, protected blocks and storage before building.

**Materials or funds:** unstudied shop materials appear as missing, but do not prevent an order. Study them to continue their placements. For eligible unpriced blocks, supply the matching item or hide the material. If the estimate has changed, reopen or refresh it and check the new total before confirming. Another active job can also block a new one.

**Size limits:** defaults are 5,000,000 block changes, 10,000,000 inspected site cells and 5,000,000 imported cells including air. Server settings can raise them to 250,000,000 / 500,000,000 / 50,000,000. Compressed file and decoded NBT default to 16 / 256 MiB and can be raised to 1,024 / 16,384 MiB. Effective limits depend on the JVM heap. Placement reach from the purchase point is still at most 500 blocks.

**Construction waiting:** check **My Builds** for a manual pause, player presence and loaded chunks. Click **Waiting for materials**, or open **Missing materials** from the active order. Use **Take from inventory** with ordinary matching items to fill the reserved / required amount, or explicitly continue without the missing quantity. Carrying the items alone does not refill the reserve, and the mod does not buy them automatically.

**Blocked or waiting for stock:** An unexpected block pauses the active order without refunding or consuming that placement. Restore the confirmed site to resume, or explicitly cancel. the order owner gets a private in-game chat notice, not a broadcast. Successful completion still shows the building's name and cost with its sound, without a completion chat message.

**Recovery required:** if a restored material or placement record cannot be verified, the order holds its place in the world's single active build slot. It does not continue placing blocks or issue an automatic refund. This is not a manual pause: do not place a second order or delete the first one. Keep the world backup for the administrator.

**Disabled on server:** the unavailable Realty button reflects the server setting, not a balance problem. An operator can check `/crypto_economy settings realty`; add `on` or `off` to change it. Disabling access does not cancel accepted orders. With matching client and server JARs, enabling Realty allows local schematic import through bounded canonical geometry; server permissions and limits still apply.

[Order a building](realty.md) · [Guide index](index.md)
