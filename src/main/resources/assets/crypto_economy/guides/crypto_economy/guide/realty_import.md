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

Only the block grid is imported. Entities, scheduled ticks and block-entity data (NBT) are not copied. For example, a barrel stored with items in the schematic is built empty. The original file is not modified. Some flower pots from legacy `.schematic` files can remain empty if the plant is not recognised. A modern `potted_*` block state preserves the plant. Restricted states such as piston heads, moving pistons, bedrock, barriers, command blocks are omitted and do not become clearing cells. Bubble columns are imported as water and existing bubble columns match ordinary water sources. New plans omit flowing and falling liquid without turning those cells into demolition work; structures precede source liquids, and aquatic plants are placed after the sources. Redstone wire starts at power 0. Minecraft recalculates live redstone states without changing orientation, delay or mode.

Import discards the original placement offset. The lower centre of the schematic initially appears one block above the laptop; you can move or rotate it before building. For multi-region schematics, the regions keep their positions relative to each other.

## Liquids, rails and supports

Raw NBT and GZIP-compressed Litematic/NBT are supported. This build (26.3) checks Litematic DataVersion against the running Minecraft version. Other formats retain their own supported boundaries; newer files are not automatically compatible.

Flowing and falling water/lava are excluded from new plans, material lists and clearing. Dry structure precedes sources, then aquatic plants; bubble columns count as water. Attachments and rails respect support and the intended orientation; genuinely unsupported attachments from new orders are skipped without material use or billing. See [Construction errors](realty_errors.md).

Ordinary fire and soul fire can be imported and placed after their supporting blocks and liquids. Study flint and steel first: each flame costs exactly 0.01 USDT in materials, in addition to placement labour. The materials list shows the flint-and-steel icon; the tool itself is not consumed. Existing invalid supports pause safely. Vanilla fire can spread or extinguish according to the world rules; construction ignition does not automatically create a Nether portal. Previously confirmed orders retain their original block list.

Unknown block IDs from missing mods in a supported schematic are protected cells: they are listed but are never placed, charged or used as clearing targets, even in Full mode. This does not extend the supported DataVersion. Schematics with no placeable blocks are rejected, and unknown legacy MCEdit numeric IDs are never guessed. For wall torches and similar attachments, planned supports are placed automatically first; when no valid support exists or is planned, the impossible attachment is skipped without charge or item drops and the rest of the order continues.

For new orders, Realty journals pistons it actually installs and defers their movement until construction ends or is cancelled. This allows source water to be placed before a new piston can push magma or soul sand into its column. Pre-existing or unrelated pistons are not disabled, and deferred mechanisms are rechecked using ordinary Minecraft power updates when their surrounding chunks are loaded. Accepted older orders keep their original plan and behavior.

[Order a building](realty.md) · [Guide index](index.md)
