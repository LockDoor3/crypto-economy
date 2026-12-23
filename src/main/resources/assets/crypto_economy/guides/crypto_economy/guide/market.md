---
navigation:
  parent: "category-shop.md"
  title: "Market interfaces"
  icon: "crypto_economy:market_interface"
  position: 130
item_ids:
  - "crypto_economy:market_interface"
  - "crypto_economy:advanced_market_interface"
---

# Market interfaces

<Row>
  <ItemImage id="crypto_economy:market_interface" scale="2" />

  <ItemImage id="crypto_economy:advanced_market_interface" scale="2" />
</Row>

A market interface buys stock for its owner and sells eligible input goods. Its sample says what to buy; the sample itself is not sale stock.

**Both the regular and advanced market interfaces can buy and sell an item only after the block owner has researched it in the shop. If the item is not researched, neither buying nor selling will work.**

Both interfaces use the shop's sale rules: only undamaged goods, including full internal durability for GPUs and mining cassettes. An eligible enchanted item earns its base catalog price, not a premium. Unpriced items and nonmatching custom data or contents are still excluded; purchase samples and research are unchanged.

## Who owns the block?

The player who places either interface owns it. It checks that player's shop research, pays sales to their wallet and funds purchases from it. Only the owner can change the sample or settings. Starting to mine the block shows the owner's name above the hotbar.

Another player cannot mine your interface by hand or with a tool. As owner, use a pickaxe for faster mining; a bare hand also works. The advanced interface has the hardness of stone. If a trade is still pending, wait for it to finish before breaking the block.

## Choose an interface

| Block | Input / output | Stock target up to |
| --- | --- | --- |
| Regular | 1 / 1 | 64 |
| Advanced | 9 / 9 | 576 |

## Set up restocking

1. Place the desired item in the sample slot. Set a stock target that fits your output and budget.
2. Check Buy after choosing or replacing a sample. Enable it when you are ready for the block to spend USDT. Sell controls input goods separately.
3. If restocking stops, check research, balance, output space and the current stock against the target.

If the block cannot reconcile a restored purchase or sale with the wallet receipt, it holds that operation. It does not hand out another purchase or return sale stock on a guess. Ask the administrator to check the block; breaking it is not a recovery step.

## Repeat a setup

A configuration card copies the sample, target and switches. It does not duplicate items in the output or money in the wallet.

<RecipesFor id="crypto_economy:market_interface" fallbackText="" />

<RecipesFor id="crypto_economy:advanced_market_interface" fallbackText="" />

## Related reading

- [Research, buy & sell](shop.md)
- [Configuration card](config_card.md)

[Shop & automation](category-shop.md)
