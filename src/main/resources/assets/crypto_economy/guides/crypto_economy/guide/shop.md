---
navigation:
  parent: "category-shop.md"
  title: "Research, buy & sell"
  icon: "minecraft:emerald"
  position: 120
---

# Research, buy & sell

<ItemImage id="minecraft:emerald" scale="2" />

A price tells you what one item costs. The study mark tells you whether you can buy it. Those are two separate checks.

With Jade installed on the client, looking at a block shows its Shop value and your own research mark (green check or red cross) directly below its name. Unpriced blocks have no price line. In client settings, you can turn Block prices in Jade on or off independently of Prices outside Shop.

The USDT balance is displayed in full with digit grouping through one trillion USDT (10^12) inclusive; it is abbreviated only above that threshold. This is display formatting only.

## From search to purchase

1. Find the item by name or category. Check the unit price and the research mark.
2. If locked, open its study conditions. Ordinary items may accept a full stack, or one item plus a fee. Special equipment can have its own fee and prerequisite.
3. When unlocked, choose a quantity and check the total before paying.

Put anything on the cursor into a slot before starting a shop purchase, research or sale. You can still move items between slots as usual.

A normal click on a researched item card buys **one item into your main inventory**, not onto the cursor. Shift-click buys up to one stack, limited by funds, space and whole priced lots. For a quantity you choose, Ctrl-click the card; use this when one item cannot be priced in whole cents.

## Why this price?

Recipe pricing compares the cost of the ingredients per item produced, not just per craft. The cheapest valid route wins unless a fixed price or a world override applies.

If a derived unit price is below one cent, no automatic offer or study is listed for that output. An explicit fixed price or a world override can still define an offer. The shop remembers your category, sorting and researched-only filter.

## Sell without mixing up the shortcuts

Place an eligible studied item in the sale slot for a manual sale. Shift + left-click on a sellable inventory stack is a sale shortcut, not a way to move it to storage.

**What can I sell?** The manual sale slot, quick sale and automatic sale all require an undamaged item. A GPU or mining cassette must have its full internal durability too. For example, an eligible enchanted sword at full durability sells for exactly the catalog price of the sword: enchantments do not add a bonus. The item must already have a price, and other data such as a custom name or stored contents must still match the catalog sample. Research uses its existing rules.

## If a sale is waiting

If a sale would exceed the virtual USDT balance limit, its items stay reserved until the full payment fits; the shop does not take them a second time. An interrupted sale that cannot be verified stays on hold instead. Further trades in that player's shop wait for the pending sale; other players and apps are not locked.

## Resetting research

A player with cheats enabled in singleplayer or operator permission level 2 or higher on a server can change their own research. `/crypto_economy shop unlearn minecraft:stone` forgets stone; `/crypto_economy shop unlearn *` clears all of **your** shop research. Neither command sells items or issues a refund. Other players keep their research.


## Shop achievement and visibility

The Unstudied filter also shows unpriced items. In JEI, bulk Hide beside Bookmark is reversible and preserves manually hidden items. Disabling Mining removes GPUs, cassettes, rigs, server miners and related upgrades from the shop; study history remains. For earned Netherite Shop, ordinary 64-stack research requires 16 items and the single-item surcharge is one rather than four item equivalents. Special research and buy/sell prices remain unchanged. See [Achievements](achievements.md).

Dried Ghast is intentionally unpriced in Minecraft 26.3; its recipe does not re-add a shop price.

Ordinary firework rockets with Flight 1, 2 and 3 have separate prices based on the actual recipe ingredients; their research is shared. Rockets with explosion effects or nonmatching custom data are not traded.

Open History to view confirmed shop transactions. All combines Purchases and Sales; each direction retains up to 100 groups. Transactions for the same item ID and direction during the fixed 60 seconds from the first transaction are combined with exact quantities and totals. Payments still settle immediately. Older or unavailable details may make the history incomplete.

## Related reading

- [Market interfaces](market.md)

[Shop & automation](category-shop.md)
