# Refactoring validation (experimental, based on 1.2.1)

## Scope

- Split five large classes into 13 cohesive helpers. The wallet input / notices / statistics / tooltips, Crash chart and statistics UI, shop geometry and sale feedback, construction site inspection and placement rules, and ledger display-history index now have explicit boundaries.
- The ledger transaction journal, ownership, balance arithmetic, settlement, construction ordering, price policy and saves are not redesigned. Resource and data payloads were compared against the localized 1.2.1 artifacts: all 1,149 / 1,149 / 1,130 entries match after line-ending normalization.
- The canonical portable set contains 82 independent Java files (4,449 lines), pinned and compiled without Minecraft dependencies. See [shared-core.md](shared-core.md) for the explicit sync process. Buildable standalone copies remain in each edition; this is not yet a multi-module monorepo or a shared binary dependency.
- Six new standalone regressions and three previously manual checks run under Gradle `check`. The localized guide and amount checks are now ordinary build gates.
- CI configuration covers the minimum and known control loader for each edition and fails on missing/insufficient GameTest summaries. Hosted Actions has not yet been run.

## Local verification, 2026-12-29

| Minecraft | Minimum loader, full build | Gradle verification entrypoints (including added checks) | Required GameTests at minimum | Control loader | Required GameTests at control |
| --- | --- | ---: | ---: | --- | ---: |
| 1.20.1 | Forge 47.0.0, PASS | 87 | 21/21 | Forge 47.4.28 | 21/21 |
| 1.21.1 | NeoForge 21.1.1, PASS | 87 | 29/29 | NeoForge 21.1.148 | 29/29 |
| 26.3 | NeoForge 26.3.0.76, PASS | 109 | 1/1 | NeoForge 26.3.0.119 | 1/1 |

Totals: 283 successful executable verification entrypoints, 102/102 required headless GameTests, and 7 synchronizer unit tests per edition. Six new tests cover market settlement and crash recovery (576 assertions per edition), partial Spot/Futures updates for all 20 assets (80 cases per edition), trade fields, Crash animation state, shop dialogue geometry (2,277 viewport combinations per edition), and ledger display history. Existing testing includes exact monetary thresholds, construction support/fluid/piston behavior, mining and achievements, and 17 language sets with native guides. The 26.3 server fixture has only one required GameTest; its additional native Java checks are important and not a substitute for client testing.

## Remaining verification

A clean graphical comparison in Minecraft across GUI scales and realistic large modpack playtesting is still required. CI is configured but its hosted results must be checked once the experimental branch is published. Source comparison and compile-time geometry checks are not pixel screenshots or FPS benchmarks. A separate robustness observation for follow-up: a malformed Spot provider response containing conflicting duplicate symbols is currently order-dependent; no real provider occurrence was observed and its logic has intentionally not changed in this behavior-preserving refactor.

The published 1.2.1 source branches, its localized JARs, Prism instances, and user worlds were left unchanged.
