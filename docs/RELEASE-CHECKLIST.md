# Crypto Economy 1.0.0 release checklist

This is a checklist for the maintainer, not a statement that a public release has been made.

## Source and build

- Target: [LockDoor3/crypto-economy](https://github.com/LockDoor3/crypto-economy). Check the remote state immediately before staging. This working folder has no Git history; do not upload it wholesale. If the remote has commits, use a clean checkout of its actual target branch and review a selective diff. For an empty remote, prepare a separate clean staging directory containing only the reviewed release files, then inspect the complete staged list before making a first commit.
- Review both READMEs, `LICENSE`, `docs/`, the Gradle wrapper and required build files, and release source, generated resources and tests. Exclude local saves, instance copies, screenshots, logs, backups, archives, transient Gradle caches, built JARs and credentials. Check the actual staged list even when `.gitignore` is present.
- Build with JDK 21 using `gradlew.bat clean build` on Windows or `./gradlew clean build` elsewhere. Keep the built `crypto-economy-1.0.0.jar` and record its SHA-256.
- Open the actual release JAR and verify `META-INF/neoforge.mods.toml`, `META-INF/LICENSE` and all notices under `META-INF/third-party/`. Verify it declares Minecraft 1.21.1 and NeoForge 21.1.148+ (21.1.x), and has only its declared game dependencies and no developer-only Gambling classes.
- Use disposable profiles/worlds for release testing: standalone, optional GuideME and optional JEI, then matching client/server JARs for shared features. For Realty, test singleplayer, LAN and dedicated with two separate peers using matching JARs; verify server-side pricing, only one active build per world, owner-specific order/history, authenticated laptop binding, bounded geometry and denied remote requests. Test blocking obstacles and deferred unresearched material, without cancelling the job or double charging. Exercise research and purchase, a saved order and its material reserve, cancellation and a new order reusing leftover reserve, and re-entry to both guide variants. Do not infer hard-crash atomicity across world saves, player inventories and the wallet solely from an ordinary build/test pass.

## Transaction recovery gates

On a disposable copy with matching client/server versions, record the results of these checks separately from ordinary unit tests:

- Toggle global mining OFF and ON: existing rigs consume no FE/wear or generate/payout while off; pending production and research survive; every mining-only trade path is disabled, including stale market and Realty quotes. Test payout multiplier 1×, 0.1×, 2× and 100× with the same speed/efficiency upgrades and preserve old credits.
- In the shop, click a researched card once: one item enters the main inventory and the cursor is unchanged. Check Shift bulk against capacity and balance, the quantity dialog, and a full inventory (no debit). Verify purchases and paid research after re-entry for both an integrated host and a dedicated-server player.
- For a sale waiting at the balance cap, check that the goods remain reserved, the same receipt is used when room is freed, and the final balance and inventory reflect one sale. Check that unrelated players and apps stay usable. Verify a legacy pending sale without removal evidence stays held; the operator's recovery command must not change anything.
- On a restored test copy with uncertain evidence, check that the affected market lane or Realty order stays held rather than authorizing another delivery, placement, cancellation or refund. A held Realty order still occupies the single build slot. Keep the original backup intact.
- Time the whole shop action, not just the recovery journal. Record server tick time and client FPS separately; native player persistence and, for the integrated host, world metadata are part of the cost. Do not claim a live performance result without measuring it.

## Asset provenance and notices

- SSS_Loc confirmed authorship of the 13 current shipped OGG files, named in the [audio and font notice](upstream/gambling/THIRD-PARTY.md). This is owner confirmation, not independent provenance verification. Do not copy older backup recordings into the release.
- Keep the existing reference-data, upstream exchange/gambling, Mekanism, Nunito and Web3 Icons notices, and the [per-ticker coin artwork credit](../src/main/resources/META-INF/third-party/coin-artwork.md). The maintainer confirmed permission on 2026-12-23 to publish the supplied GRAM artwork in Crypto Economy. This is maintainer confirmation, not independent provenance verification. Do not change the license scope to make these checks pass.

Once these gates are clear, inspect the staged diff and release notes before committing, tagging or uploading anything. No repository write, tag or release is implied by this file.
