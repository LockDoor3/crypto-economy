---
navigation:
  parent: "category-realty.md"
  title: "Import a schematic"
  icon: "minecraft:paper"
  position: 10
---

# Import a schematic

<ItemImage id="minecraft:paper" scale="2" />

Open **Realty** on the laptop in singleplayer, LAN or a dedicated server running the same mod version. Select **Folder** to open `schematics/crypto_economy` on your client. For shared worlds, only bounded canonical block geometry is sent; the server validates your access, site and price. Remote transfers are limited to 32 MiB compressed and 256 MiB decoded, at most 16,777,216 cells after the memory allowance (or smaller server/heap limits).

Copy the unpacked file into that folder and select **Refresh**. Supported files: `.litematic`, `.schem` (Sponge), `.schematic` (legacy Java MCEdit Alpha) and `.nbt` (Java structure). A ZIP file is not imported.

The catalog shows the detected format, dimensions and a preview. Files with the same name can contain different blocks.

Only the block grid is imported. Entities, scheduled ticks and block-entity data (NBT) are not copied. For example, a barrel stored with items in the schematic is built empty. The original file is not modified. Some flower pots from legacy `.schematic` files can remain empty if the plant is not recognised. A modern `potted_*` block state preserves the plant. Restricted states such as piston heads, moving pistons, bedrock, barriers, command blocks, fire and soul fire are omitted and do not become clearing cells. Bubble columns are imported as water and existing bubble columns match ordinary water sources. New plans omit flowing and falling liquid without turning those cells into demolition work; structures precede source liquids, and aquatic plants are placed after the sources. Redstone wire starts at power 0. Minecraft recalculates live redstone states without changing orientation, delay or mode.

Import discards the original placement offset. The lower centre of the schematic initially appears one block above the laptop; you can move or rotate it before building. For multi-region schematics, the regions keep their positions relative to each other.

[Order a building](realty.md) · [Guide index](index.md)
