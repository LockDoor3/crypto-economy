<p align="center"><strong>English</strong> · <a href="README_RU.md">Русский</a></p>

<p align="center"><img src="docs/logo.png" width="144" height="144" alt="Crypto Economy logo"></p>

<h1 align="center">Crypto Economy</h1>
<p align="center">Build a mining setup, automate your item shop, and manage an in-game economy from a laptop.</p>

> **Experimental Teams branch (26.3).** This branch is an independent prototype, not the stable CurseForge release. It adds shared research, team USDT, anonymous balances, and explicit initial group settings. Use a separate test profile/world and matching JARs on the server and clients. [Design and safety notes](docs/experimental/teams-design.md) · [Validation and manual test checklist](docs/experimental/VALIDATION-RU.md).

<p align="center">
  <a href="https://www.curseforge.com/minecraft/mc-mods/crypto-economy"><img src="https://img.shields.io/badge/CurseForge-Download-F16436?style=for-the-badge&amp;logo=curseforge&amp;logoColor=white" alt="Download on CurseForge"></a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Minecraft-26.3-4D7C36?style=flat-square" alt="Minecraft 26.3">
  <img src="https://img.shields.io/badge/NeoForge-26.3.0.76%2B-E09542?style=flat-square" alt="NeoForge 26.3.0.76 or later in 26.3">
  <img src="https://img.shields.io/badge/Java-25-C55530?style=flat-square" alt="Java 25">
  <img src="https://img.shields.io/badge/Version-1.2.2-8652C7?style=flat-square" alt="1.2.2">
</p>

**Languages:** English, Russian, German, Spanish, French, Italian, Japanese, Korean, Dutch, Polish, Brazilian Portuguese, Turkish, Ukrainian, Simplified Chinese, Traditional Chinese, Czech and Indonesian. The interface and in-game GuideME follow Minecraft's language setting.

> [!IMPORTANT]
> USDT and coins are **virtual balances inside the Minecraft world**. Live quotes, when enabled, are reference data. The mod does not place real trades or provide real deposits or withdrawals.

**Performance validation:** ATM10 8.8 (Minecraft 1.21.1) maintained **20 TPS with 280 powered Server Miners**, each with 96 Speed Cards, during a one-minute stress test (median 13.0 MSPT; P95 15.9 MSPT). [Full benchmark, screenshots and raw measurements](https://github.com/LockDoor3/crypto-economy/blob/1.21.1/docs/benchmarks/atm10-1.2.2/README.md).

**26.3 stress test:** 1,000 powered Server Miners with 96 Speed Cards each maintained **20 TPS** (11.3 ms median, 13.9 ms P95, 32.1 ms maximum). [Full report, chart and raw measurements](docs/benchmarks/26.3-1.2.2/README.md).

<p align="center">
  <a href="#install">Install</a> ·
  <a href="#achievements">Achievements</a> ·
  <a href="#exchange-wallet">Wallet</a> ·
  <a href="#coins">Coins</a> ·
  <a href="#shop">Shop</a> ·
  <a href="#games">Games</a> ·
  <a href="#schematic-construction">Construction</a> ·
  <a href="#mining-and-payouts">Mining and payouts</a> ·
  <a href="#item-guide">Item guide</a> ·
  <a href="#build-from-source">Build</a>
</p>

## What you can do

| Feature | In game |
| --- | --- |
| **Laptop** | Craft the screen, keyboard and motherboard, then assemble the laptop. Open the wallet, mini-games, mining payouts, shop or real estate app from its launcher. |
| **Mining** | Equip a basic rig with graphics cards, load a server miner with cassettes, or use an ASIC with a built-in chip. Install upgrades and track the coins credited to the selected recipient. |
| **Shop** | Study items before buying them. Where a price is calculated from recipes, the shop compares valid routes per item. |
| **Market interfaces** | Buy and sell items the block owner has researched in the shop. The regular block has one input and one output slot; the advanced block has nine of each; the ME block exposes a virtual purchasable catalogue. |
| **Wallet** | Check holdings, send funds to another player and review your activity. Switch to the advanced view to use the full trading terminal. |
| **Mini-games** | Choose from Crash, Roulette, Upgrader, Mines, Cases, Slots, Lottery and Plinko. Availability depends on server settings. |
| **Real estate** | Preview a schematic in the world, inspect its materials and price, then order and track construction. |

## Install

> This is a separate Minecraft 26.3 NeoForge port. Do not load an existing 1.20.1 or 1.21.1 world in this build until cross-version save migration has been explicitly tested on a copy.

With fresh client settings, the balance HUD and prices outside the shop are enabled. Existing saved preferences are preserved. The four default appearance themes are Blue, Gray, Purple and Green; the Netherite theme is earned through General achievements. A previously saved White selection falls back to Gray. The separate white glow effect remains available.

Download the matching Minecraft version from [CurseForge](https://www.curseforge.com/minecraft/mc-mods/crypto-economy).

To produce a JAR from this checkout, see [Build from source](#build-from-source).

1. Use **Minecraft Java Edition 26.3**, **Java 25** and **NeoForge 26.3.0.76 or later in 26.3**.
2. Put `crypto-economy-1.2.2.jar` in the profile’s `mods/` directory.
3. For multiplayer, install the **same JAR** on the server and every client. Two development builds can show the same version but use different network protocols.

### Configuration files

Crypto Economy keeps its configuration together in `config/crypto_economy/`: `crypto_economy-client.toml` (client preferences), `crypto_economy-server.toml` (server settings), and `shop_prices.toml` (optional custom item prices). NeoForge 26.3 uses the instance server config by default; an existing `<world>/serverconfig/crypto_economy/crypto_economy-server.toml` overrides it for that world. Default templates use the same subfolder under `defaultconfigs/` (or the configured template directory). Existing flat Crypto Economy files and its own generated backups are migrated to these folders without replacing newer canonical values. Other mods' files stay untouched.

The server creates `shop_prices.toml` with commented examples. To change one item's price, remove the leading `#` or add an entry in the existing `[prices]` table:

```toml
[prices]
"minecraft:carrot" = "0.64"
```

Restart the server/world or use `/reload` to apply the file. Values are positive decimal USDT per single item (quoted, up to two decimals); existing server-config `/setprice` offers take priority. Custom item overrides do not recalculate other recipe prices. An invalid edit is rejected atomically; previous valid overrides remain until restart. A client cannot set a server's prices.

### Back up or move a world

With the game or server stopped, back up the **whole world**, not just its wallet. Crypto Economy keeps its own wallet journal, market files, portfolio snapshots and Realty orders under `<world>/crypto_economy/`. On first load after updating, the mod moves its known loose files from older saves into that folder. Minecraft player data and SavedData stay in their normal locations; mod configs are grouped as described above. If an old file and its destination both exist, migration stops rather than guessing which to keep. Restore a complete pre-update backup to roll back. [Storage details](docs/INTEGRATION.md#world-storage)

## First steps

Place the laptop, then **Shift + right-click** to open its lid. Right-click again to open the launcher. Each app has its own screen. If you prefer mining, begin with a basic rig and compatible graphics cards, then use **Mining Payouts** on the laptop.

The launcher divider cycles through theme, RGB, white and red-orange by clicking it. The selection is saved separately from the theme. With the default theme divider, a fresh laptop opening has a 1% chance of temporarily showing a random alternate divider. A manually selected effect is not replaced.

## Achievements

Craft the laptop to start the vanilla advancements tree: six branches of five sequential tiers, with the same category icons and tier colours. Existing worlds with a recorded laptop craft restore their original root; owning a laptop from Creative or a command does not count as a craft. The trophy beside the laptop settings opens **Achievements**, with six categories and five sequential tiers (Copper, Iron, Gold, Diamond, Netherite). Select a category card to open its wider five-tier window. Hover over a tier to see every requirement in the detail panel beneath the cards. The close button returns to the category overview. A previously earned tier remains earned; a later tier cannot unlock before the preceding one.

Each category has a personal reward only at Netherite:

| Category | Netherite reward |
| --- | --- |
| General | Exclusive black-purple laptop theme |
| Realty | Per-block labour: 2 / 5 / 25 / 65 / 140 USDT (slow to instant); materials and already confirmed orders are unchanged |
| Shop | Standard research consumes 16 items instead of 64; single-stack research uses 1 instead of 4; special research is unchanged |
| Mining | +32 speed cards in eligible Basic, Server and ASIC miners bound to the original owner |
| Exchange | No personal transfer fee, up to 150× futures leverage |
| Gambling | Themed effects on net wins, independently toggleable; odds and payouts unchanged |

Administrators with cheats may grant a tier and its prerequisites using `/crypto_economy achievement <category> <tier> [player]`, or all six categories using `/crypto_economy achievement all [tier] [player]`. In-game, omitting the player targets yourself; bare `all` defaults to Netherite. Console commands require an explicit player. Toggle achievements with `/crypto_economy settings achievements on/off`. Disabling the system suspends rewards, not progress.

[Achievements guide](src/main/resources/assets/crypto_economy/guides/crypto_economy/guide/achievements.md)

## Exchange wallet

The USDT balance in Shop and Gambling is displayed in full through one trillion USDT (10^12) inclusive, and is abbreviated only above it. Wallet displays the full balance below 10 septillion USDT (10^25). Total portfolio value is never abbreviated. Grouped decimal digits are display-only; stored balances do not change.

The Wallet app opens in **simple mode**. The centre shows the portfolio’s value in virtual USDT. If a held coin has no quote or an open position cannot be valued, the wallet shows the **known subtotal** and labels it partial; it does not mark the missing asset as worthless. The hourly change compares portfolio values, not the selected coin’s price. It is not shown as a percentage when a comparison is unavailable.

- **Pinned** lists the coins you pin on their chart. **Assets** lists the rest. The largest valued holdings come first in each section. Pinned coins remain at the top of Buy; Sell hides all coins with no free balance, including pinned ones.
- Select a coin to view its day, week, month or year chart without placing an order. To make a trade, choose **Buy** or **Sell**; only the available balance can be sold. **Back** from a trade opened in the wallet returns to the wallet; a trade opened from a chart returns to that chart.
- **History** lists transactions. Filter by transfers, spot, futures, mining, shop or real estate. To open the full trading terminal, enable the advanced view in the exchange settings. Both views use the same wallet and history.

- Open a coin’s chart in simple mode, then click its icon or price text in the top row to open the existing coin information window. In advanced mode the Info button opens that same window.
- Under **Portfolio → Statistics → All**, Realty spending shows committed construction debits; refunds are separate and do not increase that total.

The exchange remembers view, chart periods and trade controls. It does not resubmit transactions or restore entered amounts.

Live Crypto is enabled by default. A brief network interruption does not immediately invalidate a confirmed trading price: the default maximum age is 10 seconds from its last valid provider confirmation, not from the last in-game request. Quiet pairs keep their real last-traded price; failed, stale or contradictory responses cannot extend eligibility. Futures also require a fresh mark price. When confirmation expires, trading pauses and reference prices are informational only. During a temporary freeze, the already-loaded chart stays visible in the same open wallet with its selected market, coin, interval and historical scroll position. See the [Wallet guide](src/main/resources/assets/crypto_economy/guides/crypto_economy/guide/exchange.md) for details.

### Advanced trading

| Screen | What you do there |
| --- | --- |
| Spot | Select an available pair; use the free balance to buy or sell at market, or set a limit price. A limit order can wait rather than fill immediately. |
| Futures | Choose an available pair, direction, margin in game USDT and leverage. A position is not a spot holding. Close it in **Positions**; opening an opposite position is not the same action. |
| Portfolio | Check free balances, locked funds and positions before starting the next trade. |
| History | Check whether a transaction was a transfer, trade or payment; filter by operation instead of comparing totals from unrelated screens. |

## Coins

The catalogue contains **20 exchange assets**, **9** of which can be selected on a mining machine. Names are taken from the [exchange roster](src/main/java/com/sss/cryptoexchange/economy/MarketAsset.java). A dash means the coin is not offered by the miners, not that it is absent from the exchange.

| Ticker | In-game name | Mineable | Ticker | In-game name | Mineable |
| --- | --- | :---: | --- | --- | :---: |
| BTC | Bitcoin | Yes | LTC | Litecoin | — |
| ETH | Ethereum | Yes | DOT | Polkadot | — |
| BNB | BNB | Yes | GRAM | Gram | — |
| SOL | Solana | Yes | SHIB | Shiba Inu | — |
| XRP | XRP | Yes | UNI | Uniswap | — |
| DOGE | Dogecoin | Yes | ATOM | Cosmos | — |
| TRX | TRON | Yes | AAVE | Aave | — |
| ADA | Cardano | Yes | SUI | Sui | — |
| AVAX | Avalanche | Yes | PEPE | Pepe | — |
| LINK | Chainlink | — | XLM | Stellar | — |

This is the in-game roster, not a promise that a quote or a futures market is available for every asset at all times. USDT is the virtual settlement balance, not a 21st coin to mine.

<!-- Optional: add the author's individual coin descriptions here. -->

## Schematic construction

**Where it works:** choose **Realty** in the laptop launcher in singleplayer, a LAN world or a dedicated NeoForge server with matching Crypto Economy client/server JARs. The client imports a local schematic; in shared worlds it sends bounded canonical block geometry rather than the file itself or stored block entities. The server verifies the laptop, owner, site and actual price before starting. The server keeps the existing one-active-construction-per-world limit; each player sees only their own orders.

1. **Import.** Choose **Folder**, copy an unpacked `.litematic`, `.schem` (Sponge), legacy `.schematic` or Java structure `.nbt` into `schematics/crypto_economy/`, then **Refresh**. A ZIP is not a schematic. The catalogue shows dimensions, format and a miniature. Imports of Litematica, Sponge and Java structure NBT with Minecraft data versions from 1.20.1 through 26.3 have been checked against the native registry and data conversion. Versions newer than 26.3 are rejected. A block unavailable in the current modpack is shown in the material list without a price and cannot be selected; its cell is never built or cleared, even in full-replacement mode. Invalid properties of known blocks are rejected. Validate imported schematics in a test world; this does not imply compatibility with complete older world saves. Three starter houses by Reysun are included automatically when you first use the mod. Existing files are never overwritten. The author is displayed when present in the schematic's metadata. Litematic accepts raw or gzip-compressed NBT; a Minecraft data version newer than 26.3 is not supported.
2. **Preview.** **Buy** opens placement without charging you. The bottom centre of the imported area is anchored above the laptop, rather than at distant coordinates saved by the exporter. Regions of one `.litematic` keep their spacing. Move, rotate or mirror the preview before confirming. A placement arrow moves the schematic by one block; **Shift + click** moves it ten in the same direction. Both use the same placement limits. Hold the middle mouse button to look around and use your movement keys. Beyond 500 blocks from the laptop or menu-opening point, the preview closes; after moving, **Back** closes it instead of reopening the laptop remotely.
3. **Read the estimate.** Closing the material list opened from placement returns to the same placement preview, not to the laptop launcher. The catalogue uses Normal labour; placement uses the chosen speed and actual site. Materials and labour are separate. **Green** means the estimate is complete and affordable, **orange** means incomplete, and **red** means the known cost already exceeds the available balance. **To place** includes replacements; **To remove** leaves air; **To replace** swaps one block for another. Do not add all three numbers together. The time estimate excludes waits for materials and server delays.
4. **Build.** Check the final price and replacement mode. **Replace blocks** changes occupied cells only where the schematic needs a new block. **Full replacement** can also clear cells where the schematic explicitly contains air. In full replacement, each existing block removed or swapped adds **0.10 USDT**; matching cells do not count. For orders that place blocks, the **100 USDT order fee** is reserved on confirmation and kept only after the first actual placement. The separate one-time **app access** fee is enabled by default at **5,000 USDT** and is configurable. Both replacement options permit removing a plain, empty single chest or barrel only after the server checks that it has no items, loot table, custom name, lock or other stored data. Unoccupied vanilla beds may be removed when both halves are included in the confirmed plan and permitted by the server. Plain enchanting tables, unconfigured beacons, bells and daylight detectors also qualify if they have no protected data and are not in use. Double chests and other unapproved block entities remain protected. The check is repeated before removal; protected positions remain protected.
5. **Track and supply.** In **My Builds**, open the order's **Missing materials** list or click its waiting status. For eligible unpriced blocks, bring ordinary matching items and select **Take from inventory**. The counter shows reserved / required (for example 0/64). The button moves no more than the missing amount into the reserve (up to 17,280 of each type held at once; refill after use). Fully supplied entries leave this list, but remain in order materials. Reserve items are consumed on placement in the normal sequence and cannot be withdrawn to inventory. **Continue without them** skips only the confirmed shortfall; those cells stay untouched and unspent USDT is returned. You can pause, resume or cancel. Unused reserved items remain available for future orders that need them. Successful completion shows the name and actual price for seven seconds, with a vanilla experience pickup sound and no XP award.

**Materials and balance.** Catalogue, materials and order screens share the animated available USDT badge. Hover over the badge and press Ctrl+C to copy the exact amount. The Unstudied tab also lists unpriced materials. The bulk Hide action next to Bookmark in JEI excludes unpriced or unstudied materials from the estimate and build; clicking again restores only its own changes while preserving manual Hide selections. Unknown or technical cells remain protected. Wire, repeaters, comparators, levers and vanilla wall signs are placed after supports. In a new order, an attachment with genuinely absent support and a confirmed empty cell is skipped without using items or billing; an unfinished planned support or ambiguous recovery pauses instead.

**Research and obstacles.** An unstudied shop material does not prevent ordering the schematic. Its placements wait while eligible blocks are built. Open **Missing materials** to see which items to study; studying them in the shop releases their placements without purchasing the order again. These entries cannot be supplied from inventory or skipped as reserve shortages. If a new obstacle appears at a confirmed position (for example an unexpected solid block), construction pauses at that position. Restore the confirmed site to resume automatically. Owner-only pause messages identify the obstructing block in yellow and its coordinates in white; protected blocks and missing supports have distinct instructions. Vanilla rails are placed with their confirmed shape and normal later physics. The pause does not issue a refund or charge again; cancellation remains a separate action.

In the placement preview, an eligible unpriced row reads **Available** in green if the inventory has enough actual items; otherwise it reads **No price** in orange. A double slab uses two items but one placement (39 cells including 13 doubles need 52 slabs). The preview does not move items into the reserve. During construction, the server automatically reserves eligible unpriced materials from your inventory when they are needed. Manual deposit remains available. Shortage and blocking notices go only to the owner's Minecraft chat; completion uses the existing banner and sound, not chat. An ambiguous saved reserve receipt puts the order in recovery wait, with no automatic refund or further placement. While that order is held, it occupies the world's only active Realty order slot.

| Placement speed for a new order | Target pace at 20 TPS | Labour, game USDT per block |
| --- | --- | ---: |
| Slow | 4 blocks/s | 5 |
| Normal | 10 blocks/s | 15 |
| Fast | 50 blocks/s | 35 |
| Very fast | 200 blocks/s at 20 TPS, in batches | 75 |
| Instant | Starts without a deliberate wait; up to 750 placements per server tick, subject to a batch time budget | 150 |

**Changing speed mid-build.** Pause the order yourself and select **Change speed**. For an eligible order, the quote compares the old and new rates on remaining placements only. Speeding up can require an extra payment; slowing down can return funds. Materials, clearing and previously placed blocks are not repriced. The order stays paused until you resume it.

### Construction limits

| What is limited | Default | Highest setting |
| --- | ---: | ---: |
| Actual world changes per order (including clearing) | 5,000,000 | 250,000,000 |
| Cells checked on site | 10,000,000 | 500,000,000 |
| Schematic cells, including air | 5,000,000 | 50,000,000 |
| Compressed file size | 16 MiB | 1,024 MiB |
| Decoded NBT budget | 256 MiB | 16,384 MiB |

In multiplayer, the separate transport safety limits are 32 MiB compressed and 256 MiB decoded canonical geometry, with at most 16,777,216 cells after the decoded-memory allowance (or lower server and heap limits). Singleplayer uses the separate local-file limits. The imported schematic limit of 50 million cells still bounds work in a single schematic, regardless of higher configured operation and site limits. A small compressed file can still exceed the decoded NBT or cell limit. Raising one limit does not raise the others. The effective limits for decoding, scanning, importing and construction also depend on the JVM heap. Placement reach has a separate maximum of **500 blocks**.

World administrators can toggle Realty under **Server settings**, or use `/crypto_economy settings realty on` and `/crypto_economy settings realty off`. When disabled, the laptop tile stays visible but cannot open new orders. Existing orders are not cancelled.

**What is copied?** Block states, not stored items, entities or scheduled ticks. A barrel imported with a stack inside is built empty. A modern potted plant lists the empty pot and the plant separately; a double slab needs two slabs. Each still occupies one position for placement labour. Redstone dust enters the world with zero stored signal; the game recalculates power as the circuit is built. Orientation and settings such as repeater delay and comparator mode are preserved. Technical blocks, including piston heads, bedrock, barriers and command blocks, are skipped and do not become clearing cells in full replacement. Source files are not changed. Separate water and lava source blocks use fluid material quotes. Water sources are free; a lava source costs the current shop price of a lava bucket minus the price of an empty bucket. Powder snow costs 0.04 USDT per placed block, without purchasing an extra bucket. A milk bucket defaults to the current empty bucket price plus 0.01 USDT; cake recipes account for the three returned buckets. New imports exclude flowing and falling water or lava from the material bill, labour and placement plan; their positions are not clearing cells. Minecraft forms the flow naturally from placed sources. New plans place standalone water/lava sources after structures and before kelp/seagrass; vanilla bubble columns match ordinary water sources. Waterlogging adds no bucket. Labour for actual placements is separate. If a confirmed empty cell has already filled with exactly the planned water level, no placement is charged for that cell. If flowing water or lava reaches a confirmed empty cell, the construction can still install its planned block or fluid source with the usual labour fee and protection checks. Existing water or lava sources are not treated as flowing liquid. Flowing water or lava already present at an otherwise authorized site is not an obstruction or a demolition fee. A waterlogged placement may preserve an existing water source without authorizing its removal; ordinary source replacement still requires the existing consent checks.

[Import a schematic](src/main/resources/assets/crypto_economy/guides/crypto_economy/guide/realty_import.md) · [Place an order](src/main/resources/assets/crypto_economy/guides/crypto_economy/guide/realty.md) · [Placement settings](src/main/resources/assets/crypto_economy/guides/crypto_economy/guide/realty_settings.md) · [Read an estimate](src/main/resources/assets/crypto_economy/guides/crypto_economy/guide/realty_prices.md) · [Construction errors](src/main/resources/assets/crypto_economy/guides/crypto_economy/guide/realty_errors.md)

## Shop

1. Search for an item or select its category. Read **price per item** and **research status** separately: having enough money does not unlock an unstudied item.
2. Ordinary items may accept a full stack to study, or one item plus a fee. Special equipment can have its own fee and prerequisites. Once studied, set the purchase quantity and check the total.
3. To sell an eligible studied item, use the sale slot. **Shift + left-click** on a sellable inventory stack is a sale shortcut, not a way to move it to storage. Automated purchases and sales use the owner's researched items; see [Market interfaces](#market-interfaces).

Put anything on the cursor into a slot before starting a shop purchase, research or sale. You can still move items between slots as usual.

A normal click on a researched item card buys **one item into your main inventory**, not onto the cursor. Shift-click buys up to one stack, limited by funds, space and whole priced lots. For a quantity you choose, Ctrl-click the card; use this when one item cannot be priced in whole cents.

**Condition and sale price.** Manual, quick and automatic shop sales and both market interfaces accept only undamaged items; GPUs and mining cassettes must also have no internal wear. An otherwise eligible enchanted item sells for its base catalog price, without an enchantment bonus. Enchantments do not give an unpriced item a price or make nonmatching names, stored contents or other custom data eligible. Research requirements have not changed.

If a sale would exceed the virtual USDT balance limit, its items stay reserved until the full payment fits; the shop does not take them a second time. An interrupted sale that cannot be verified stays on hold instead. Further trades in that player's shop wait for the pending sale; other players and apps are not locked.

The shop remembers sorting, category and the researched-only filter. Recipe outputs below one cent per unit do not get an automatic shop offer or study option; an explicit price can still define one.

GPU study is a separate payment in virtual USDT and does not consume hardware. **RTX 2060 Super** study costs a fixed **1,000 USDT**; its default purchase price remains **750 USDT** and can be configured independently. Other GPUs cost four times their current per-unit shop price to study; a 170HX cassette costs five times its current per-unit price to study and requires prior research of the CMP 170HX graphics card.

**Administrative research commands.** With cheats enabled in singleplayer, or as a level-2-or-higher server operator, use `/crypto_economy shop learn <item>` or `/crypto_economy shop unlearn <item>` for your own character. For example, `/crypto_economy shop unlearn minecraft:stone` removes the stone unlock. The literal `*` in place of the item applies the command to all applicable entries; `unlearn *` clears **your own** shop research, not everyone’s.

[Research, buy and sell](src/main/resources/assets/crypto_economy/guides/crypto_economy/guide/shop.md) · [How prices are calculated](docs/RECIPE-PRICING.md)

Ordinary firework rockets with Flight 1, 2 and 3 have separate prices based on the actual recipe ingredients; their research is shared. Rockets with explosion effects or nonmatching custom data are not traded.

## Market interfaces

With optional Jade installed, pointing at an owned Market Interface, ME Interface, Basic Mining Rig, ASIC Miner or either half of a Server Miner displays the actual block owner in green. This is not the mining payout recipient. The mod also works without Jade.

The ordinary and advanced interfaces both belong to the player who placed them. Their purchases, sales and research checks use that player’s account. Other players cannot open the controls, change the sample or mine an owned interface directly. Start mining to see the owner above the hotbar. A pickaxe is faster; the owner can also recover either block by hand. The advanced block has the hardness of stone. A pending transaction must finish before the block can be mined.

If the block cannot reconcile a restored purchase or sale with the wallet receipt, it holds that operation. It does not hand out another purchase or return sale stock on a guess. Ask the administrator to check the block; breaking it is not a recovery step.

The dropped interface item displays the previous owner in green. Placing it again assigns the new placer as owner; this cosmetic name does not transfer the old wallet or settings.

## ME Market Interface

Purchases start disabled on every new placement. Right-click the block with both hands empty as its owner to enable or disable purchasing. While disabled, no available stock is exposed and no new purchase is accepted. The switch is saved with the placed block, but does not transfer to the next owner through the dropped item. Storage networks and pipes do not provide a player identity to the general item interface: protect the enabled block and the attached network from unauthorized access, because attached automation spends the placing owner's wallet.

An ordinary cancelled transaction may remove only its own proven last, uncommitted reservation record when nothing follows it; no purchase, historical transaction or uncertain reservation is removed. Interleaved cancellations retain their durable release records. A safety ceiling of 250,000 retained non-tail cancellations pauses new generic reservations, not AE2 or unrelated wallet operations; existing reservations can still settle. Per-tick write limits protect server responsiveness; direct AE2 requests extract at most the representable single-operation quantity, even when the displayed catalogue quantity is larger. If recovery is required, ask a permitted operator to inspect the records instead of editing the journal.

The ME Market Interface is a virtual, extraction-only shop catalogue. Connect an AE2 ME Storage Bus, or another compatible item-automation system, to any face. In AE2, use one storage bus per owner's virtual catalogue in a network: multiple mounts can add the same available quantities together, but cannot spend the shared wallet twice. AE2 is optional; the ordinary NeoForge item capability is available without it. Jade's item preview can read that capability without buying anything.

Only currently eligible, researched items of the player who placed the block are offered. The displayed amount is the number affordable from the owner's available USDT at the current shop price; all items and interfaces share the same wallet, so these separate quantities cannot all be bought simultaneously. Indivisible fractional-cent bundles are sold only as whole bundles, without rounding prices. Insertions and sales are rejected. There is no physical inventory or independent balance to duplicate.

AE2's simulated queries perform no purchase. Other transactional item clients reserve the exact price before a tentative extraction; a normal abort releases it, and only a committed extraction becomes a purchase. The server bounds real and tentative requests per tick to protect performance. On interruption, an uncertain unpaid/undelivered transfer is never guessed from outside storage: a persisted unresolved reserve is held for an operator to resolve. No mod can guarantee that a separate storage mod has independently saved a transferred item after a crash. An administrator can inspect disputed reserves with `/crypto_economy me_market recovery list` and resolve a proven outcome with the confirmation-required capture/release commands.

Only the owner can break the block by hand; automation uses that owner's wallet. A dropped block displays its previous owner in green, as do the ordinary and advanced interfaces; a new player placing it becomes its owner. The new block can be disabled independently in the server configuration.

Craft one ME Market Interface using four Advanced Market Interfaces (corners), three Netherite Ingots, a Nether Star (centre), and a Laptop Motherboard (bottom centre). If stone is studied and costs 0.01 USDT, a 0.64 USDT balance exposes 64 stone. Every eligible item follows the same rule.

## Mining and payouts

In **Server settings → Mining**, mining is enabled by default and the payout multiplier is 1× (range 0.1–100×; up to six decimal places). The multiplier affects only newly accrued coins, not hashrate hardware, FE use, wear or already-earned credits. The server switch pauses all rigs without consuming FE or wear and temporarily disables new shop/market trades and research for mining equipment; researched items, installed equipment and unpaid accrued production remain stored. Re-enabling resumes the normal payout and trade paths. On a dedicated server, a permitted operator can use `/crypto_economy settings mining on|off` and `/crypto_economy settings mining payout_multiplier <value|reset>`.

The basic rig accepts only graphics cards and the server miner accepts only compute cassettes through NeoForge item automation, from every side. Supported hoppers or pipes can insert these components while the switch is on or off, but may extract them only when the rig's own switch is off. Both halves of the server miner expose the same six slots; upgrades are not accessible through this component port.

Copied or pasted rigs receive independent mining identities; equipment, wear and settings are retained, but copied unpublished production is not credited again. A verified ordinary pickup and placement retains the original rig's pending production. Previously credited amounts are not recalculated.

**Reading a payout:** select a coin and recipient on the powered machine. Open **Mining payout** on the laptop: the overview shows current production and lifetime credits, and **History** shows prior payouts. If “Earlier payout pending” appears, some mined coin is still awaiting credit. Check that coin’s wallet balance, not USDT. A machine mines one selected coin at a time.

### Compare mining setups

The table shows machines with **default settings and no upgrades**. MH/s measures mining speed, FE/t is the energy drawn per tick, and the buffer is the energy the machine can store.

| Machine | Installed hardware | MH/s | FE/t | Buffer (FE) |
| --- | --- | ---: | ---: | ---: |
| Basic mining rig | 1 × RTX 2060 Super | 32 | 120 | 35,000 |
| Basic mining rig, full | 6 × CMP 170HX | 1,458 | 4,520 | 35,000 |
| Server miner, full | 6 × 170HX Compute Cassette | 4,374 | 13,520 | 150,000 |
| ASIC ROCK | Built-in chip; no graphics cards needed | 96 | 200 | 20,000 |

An empty basic rig has **0 MH/s**. Each server cassette supplies **729 MH/s** and draws **2,250 FE/t**, equivalent to three CMP 170HX cards. The basic and server totals above already include **20 FE/t** for the chassis.

| Graphics card | MH/s per card | FE/t per card |
| --- | ---: | ---: |
| RTX 2060 Super | 32 | 100 |
| RTX 3060 Ti | 48 | 150 |
| RTX 3090 Ti | 72 | 225 |
| RTX 4090 | 108 | 330 |
| RTX 5090 | 162 | 550 |
| CMP 170HX | 243 | 750 |

### How much does a rig mine?

Each column below assumes **one hour mining only that coin**, continuously at 20 ticks per second. These are nominal amounts of **virtual coin**, not USDT or guaranteed payouts.

| Setup | BTC per hour | ETH per hour |
| --- | ---: | ---: |
| Basic rig, 1 × RTX 2060 Super | 0.01 | ⅓ |
| ASIC ROCK | 0.03 | 1 |
| Basic rig, 6 × CMP 170HX | 0.455625 | 15.1875 |
| Server miner, 6 × 170HX Compute Cassette | 1.366875 | 45.5625 |

For example, the ASIC’s **96 MH/s** is three times the speed of a single RTX 2060 Super, so its nominal hourly output is also three times higher for the same coin. Actual production varies with mining cycles, server settings and tick rate, upgrades, remaining component life and available power. Check **Mining Payouts** on the laptop for accrued and paid amounts. The coins are not automatically sold for USDT.

Source: [hardware and coin defaults](src/main/java/com/sss/mining/Rules.java) · [machine calculations](src/main/java/com/sss/mining/Rig.java) · [payout accounting](src/main/java/com/sss/mining/Claims.java).

## Games

The **Gambling** app spends virtual USDT from the same world wallet. Check the stake and the condition that ends the round; the stake can be lost. World settings can limit the available games or stakes. The profile keeps the game's results.

| Game | What happens in a round |
| --- | --- |
| [Crash](src/main/resources/assets/crypto_economy/guides/crypto_economy/guide/crash.md) | The multiplier climbs. Cashing out before it stops locks in the displayed payout. |
| [Roulette](src/main/resources/assets/crypto_economy/guides/crypto_economy/guide/roulette.md) | Select an outcome before the spin and compare it with the result. |
| [Upgrader](src/main/resources/assets/crypto_economy/guides/crypto_economy/guide/upgrader.md) | Choose a target reward and check the chance of success before committing the stake. |
| [Mines](src/main/resources/assets/crypto_economy/guides/crypto_economy/guide/mines.md) | Reveal cells on a 5 × 5 board; cash out before uncovering a mine. |
| [Cases](src/main/resources/assets/crypto_economy/guides/crypto_economy/guide/cases.md) | Inspect a case's reward list before opening it. |
| [Slots](src/main/resources/assets/crypto_economy/guides/crypto_economy/guide/slots.md) | Set a stake and read the symbols and payout after the reels stop. |
| [Lottery](src/main/resources/assets/crypto_economy/guides/crypto_economy/guide/lottery.md) | Scratch a ticket or uncover a map and check its result. |
| [Plinko](src/main/resources/assets/crypto_economy/guides/crypto_economy/guide/plinko.md) | Drop a chip and follow it to a payout slot. |

**Slots autoplay:** select 10, 25, 50, 75, 100, 250, 500, 1000 or ∞ rounds. The centred ∞ button selects unlimited rounds, not a larger stake; enable Stop on bonus to stop paid autoplay when a bonus begins. Each paid round still uses the selected stake.

## Item guide

Hover over a supported item and hold **G** to open its page. Crypto Economy includes a built-in guide. The optional **GuideME** illustrated handbook is retained, with GuideME 26.3.7-alpha syntax checked; full visual rendering is not separately verified. Where a recipe card is shown, it uses recipes from the current world, not a screenshot. Hover over an ingredient or result to inspect it.

The native 170HX cassette page describes how to obtain the cassette; it does not display a recipe card.

Start with [Using the laptop](src/main/resources/assets/crypto_economy/guides/crypto_economy/guide/laptop.md), [Market interfaces](src/main/resources/assets/crypto_economy/guides/crypto_economy/guide/market.md) or [Mining payouts](src/main/resources/assets/crypto_economy/guides/crypto_economy/guide/payouts.md).

### More about the mod

- [Recipe pricing](docs/RECIPE-PRICING.md)
- [Integration notes](docs/INTEGRATION.md)
- [Upstream notes](docs/upstream)

## License and credits

**Author: SSS_Loc.** All original Crypto Economy code, documentation and assets that the author has the right to license are distributed under the [MIT License](LICENSE). You may use, modify and redistribute this material, including in add-ons, modpacks and forks, subject to the MIT license notice requirement. [Third-party material](NOTICE) retains its own licenses and permissions.

The [build metadata](src/main/resources/META-INF/neoforge.mods.toml) refers to bundled component notices. See [upstream notices](docs/upstream) and the [artwork credits by ticker](src/main/resources/META-INF/third-party/coin-artwork.md). The [Web3 Icons notice](src/main/resources/META-INF/third-party/web3icons.LICENCE) covers the listed SHIB, SUI and PEPE artwork, not every coin icon. Third-party component notices apply only to the material identified in them.

The three starter schematics (Average house, Barn house and Hitech house) were built by **Reysun** and are included with permission for distribution as part of Crypto Economy. They are not licensed for separate redistribution or reuse without the author's permission.

## Build from source

Use JDK 25 and the checked-in Gradle Wrapper. The first build needs internet access to download Gradle, NeoForge and their dependencies:

```bash
./gradlew build
```

On Windows, run `gradlew.bat build`. The build runs the configured checks and produces `build/libs/crypto-economy-1.2.2.jar`. To run just the checks, use `./gradlew check` (Windows: `gradlew.bat check`).

See [Issues](https://github.com/LockDoor3/crypto-economy/issues) to report bugs. Include the mod and NeoForge versions, the expected result and the shortest steps to reproduce it, but remove any private details from logs.
