---
navigation:
  parent: "category-shop.md"
  title: "Market interfaces"
  icon: "crypto_economy:market_interface"
  position: 130
item_ids:
  - "crypto_economy:market_interface"
  - "crypto_economy:advanced_market_interface"
  - "crypto_economy:me_market_interface"
---

# Market interfaces

With optional Jade installed, pointing at an owned Market Interface, ME Interface, Basic Mining Rig, ASIC Miner or either half of a Server Miner displays the actual block owner in green. This is not the mining payout recipient. The mod also works without Jade.

<Row>
  <ItemImage id="crypto_economy:market_interface" scale="2" />

  <ItemImage id="crypto_economy:advanced_market_interface" scale="2" />

  <ItemImage id="crypto_economy:me_market_interface" scale="2" />
</Row>

A market interface buys stock for its owner and sells eligible input goods. Its sample says what to buy; the sample itself is not sale stock.

**Both the regular and advanced market interfaces can buy and sell an item only after the block owner has researched it in the shop. If the item is not researched, neither buying nor selling will work.**

Both interfaces use the shop's sale rules: only undamaged goods, including full internal durability for GPUs and mining cassettes. An eligible enchanted item earns its base catalog price, not a premium. Unpriced items and nonmatching custom data or contents are still excluded; purchase samples and research are unchanged.

## Who owns the block?

The player who places either interface owns it. It checks that player's shop research, pays sales to their wallet and funds purchases from it. Only the owner can change the sample or settings. Starting to mine the block shows the owner's name above the hotbar.

Another player cannot mine your interface by hand or with a tool. As owner, use a pickaxe for faster mining; a bare hand also works. The advanced interface has the hardness of stone. If a trade is still pending, wait for it to finish before breaking the block.

The dropped interface item displays the previous owner in green. Placing it again assigns the new placer as owner; this cosmetic name does not transfer the old wallet or settings.

## Choose an interface

| Block | Input / output | Stock target up to |
| --- | --- | --- |
| Regular | 1 / 1 | 64 |
| Advanced | 9 / 9 | 576 |
| ME | Read-only catalogue / extraction | Current affordable quantity |

## Set up restocking

1. Place the desired item in the sample slot. Set a stock target that fits your output and budget.
2. Check Buy after choosing or replacing a sample. Enable it when you are ready for the block to spend USDT. Sell controls input goods separately.
3. If restocking stops, check research, balance, output space and the current stock against the target.

If the block cannot reconcile a restored purchase or sale with the wallet receipt, it holds that operation. It does not hand out another purchase or return sale stock on a guess. Ask the administrator to check the block; breaking it is not a recovery step.

## Repeat a setup

A configuration card copies the sample, target and switches. It does not duplicate items in the output or money in the wallet.

<RecipesFor id="crypto_economy:market_interface" fallbackText="" />

<RecipesFor id="crypto_economy:advanced_market_interface" fallbackText="" />

## ME Market Interface

Purchases start disabled on every new placement. Right-click the block with both hands empty as its owner to enable or disable purchasing. While disabled, no available stock is exposed and no new purchase is accepted. The switch is saved with the placed block, but does not transfer to the next owner through the dropped item. Storage networks and pipes do not provide a player identity to the general item interface: protect the enabled block and the attached network from unauthorized access, because attached automation spends the placing owner's wallet.

An ordinary cancelled transaction may remove only its own proven last, uncommitted reservation record when nothing follows it; no purchase, historical transaction or uncertain reservation is removed. Interleaved cancellations retain their durable release records. A safety ceiling of 250,000 retained non-tail cancellations pauses new generic reservations, not AE2 or unrelated wallet operations; existing reservations can still settle. Per-tick write limits protect server responsiveness; direct AE2 requests extract at most the representable single-operation quantity, even when the displayed catalogue quantity is larger. If recovery is required, ask a permitted operator to inspect the records instead of editing the journal.

The ME Market Interface is a virtual, extraction-only shop catalogue. Connect an AE2 ME Storage Bus, or another compatible item-automation system, to any face. In AE2, use one storage bus per owner's virtual catalogue in a network: multiple mounts can add the same available quantities together, but cannot spend the shared wallet twice. AE2 is optional; the ordinary NeoForge item capability is available without it. Jade's item preview can read that capability without buying anything.

Only currently eligible, researched items of the player who placed the block are offered. The displayed amount is the number affordable from the owner's available USDT at the current shop price; all items and interfaces share the same wallet, so these separate quantities cannot all be bought simultaneously. Indivisible fractional-cent bundles are sold only as whole bundles, without rounding prices. Insertions and sales are rejected. There is no physical inventory or independent balance to duplicate.

AE2's simulated queries perform no purchase. Other transactional item clients reserve the exact price before a tentative extraction; a normal abort releases it, and only a committed extraction becomes a purchase. The server bounds real and tentative requests per tick to protect performance. On interruption, an uncertain unpaid/undelivered transfer is never guessed from outside storage: a persisted unresolved reserve is held for an operator to resolve. No mod can guarantee that a separate storage mod has independently saved a transferred item after a crash. An administrator can inspect disputed reserves with `/crypto_economy me_market recovery list` and resolve a proven outcome with the confirmation-required capture/release commands.

Only the owner can break the block by hand; automation uses that owner's wallet. A dropped block displays its previous owner in green, as do the ordinary and advanced interfaces; a new player placing it becomes its owner. The new block can be disabled independently in the server configuration.

Craft one ME Market Interface using four Advanced Market Interfaces (corners), three Netherite Ingots, a Nether Star (centre), and a Laptop Motherboard (bottom centre). If stone is studied and costs 0.01 USDT, a 0.64 USDT balance exposes 64 stone. Every eligible item follows the same rule.

<RecipesFor id="crypto_economy:me_market_interface" fallbackText="" />

## Related reading

- [Research, buy & sell](shop.md)
- [Configuration card](config_card.md)

[Shop & automation](category-shop.md)
