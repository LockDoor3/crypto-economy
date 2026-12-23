# Integration boundaries

Crypto Economy is one NeoForge 1.21.1 / Java 21 mod. Optional integrations such as GuideME do not replace the Minecraft save or own its balances.

## World storage

The mod's own files live in `<world>/crypto_economy/`. They are created as needed:

| Data | File or directory in that folder |
| --- | --- |
| Virtual USDT journal | `crypto_exchange-usdt.journal` |
| Player shop checkpoints | `shop-recovery/<player UUID>.bin` (temporary `.new` during replacement) |
| Market supply and last spot quotes | `crypto_exchange-market-supply.json`, `crypto_exchange-last-spot.json` |
| Portfolio snapshots | `crypto_exchange-portfolio/` |
| Running construction job, optional plan and history | `crypto_economy-realty-job.dat`, `crypto_economy-realty-job.dat.plan`, `crypto_economy-realty-history/` |
| Historical server configuration migration backups, when present | `crypto-economy-config-rollback/` |
| Generated reports | `reports/` |

These are the current names. Earlier filenames remain recognized only as migration inputs. Native mining claims are stored at `<world>/data/crypto_economy_mining_claims.dat`; the original receipt IDs remain compatible. The storage change is not a conversion from an unrelated mod. The game still owns its level, player NBT, regions and SavedData, and NeoForge still owns `serverconfig/`. Current mod configuration files are grouped beneath `config/crypto_economy/`; an existing per-world override stays under `<world>/serverconfig/crypto_economy/`. New migration archives stay alongside the migrated configuration in that scope, under `crypto-economy-config-rollback/`. Copy the whole stopped world if you need a backup or want to move it to another machine; the mod folder alone does not include player inventories, research and claims.

When opening a world from an earlier build, the mod checks the known old and new paths before moving each legacy entry within the save. An interrupted series of moves can resume on the next launch. If both copies of a known entry exist, the mod stops rather than merging, overwriting or opening an empty wallet. Keep both copies for diagnosis. To downgrade, restore the complete world backup made **before** the update; do not point an older JAR at the migrated save.

## Transaction boundaries

For paid purchases and paid research, the player shop verifies the relevant changed state in the saved player record before reporting success. On the integrated host it also checks the player record in `level.dat`. A sale first reserves the items and verifies their removal, then credits the wallet using the same receipt. A payment alone is not proof of delivery. At login, conclusive matching records may be reconciled; uncertain or incomplete records, including legacy pending sales without the removal evidence, stay held. The shop does not guess whether to return items or issue another payment.

A confirmed balance-cap rejection is different: the goods stay reserved and the same sale is checked again every 200 online player ticks (about ten seconds at 20 TPS). New player-shop transactions for the affected player wait; other players and other apps remain available. A level-2 operator or the singleplayer owner can inspect an **online** player's checkpoint and wallet receipt with `/crypto_economy shop recovery <player>`. This command reports evidence; it does not release a hold, credit a balance or give items.

An unresolved market-interface receipt holds its purchase or sale lane for review rather than authorizing duplicate delivery. A restored Realty order with conflicting material/placement evidence holds its place in the single active build queue; do not treat it as an ordinary pause or initiate a replacement order.

Minecraft saves player data, chunks, block inventories and hoppers independently. The wallet and these native files do not form one atomic save. Reconciliation is not a guarantee against arbitrary power loss, partial backup restoration or changes by other mods. Preserve a whole-world backup and investigate a copy; do not replace one side of an operation or reinterpret legacy EMC as virtual USDT.

## Client work

The balance HUD requests an initial subscription when visible (retrying at most every 20 client ticks until acknowledged). After that, committed wallet changes push an authoritative balance to the affected connected player; confirmed subscriptions do not continuously poll. Rejected or replayed receipts do not publish another change. The client and server must use matching ShopWire protocol 17. The simple wallet reuses derived rows until its inputs change or a quote expires; this display cache does not execute trades. These are limits on repeat work, not an FPS guarantee. Neither live client FPS nor end-to-end shop latency has been measured here; a journal-only timing excludes native player/world saves and wallet time.

See [release checks](RELEASE-CHECKLIST.md) before publishing.
