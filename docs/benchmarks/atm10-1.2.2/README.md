[Русская версия](README_RU.md)

# Crypto Economy 1.2.2 — ATM10 8.8 compatibility benchmark (preliminary)

**Minecraft 1.21.1 / NeoForge 21.1.268 / Java 21.0.3**
Ryzen 5 7600 (6 cores / 12 threads), RTX 4070, 32 GB RAM. 2560×1387 window; render and simulation distance 12 chunks, shaders off, VSync off, uncapped FPS. Same natural world, pre-generated vicinity, position and viewing angle. No laptop or machines active. Spark reports rolling one-minute server metrics; working set recorded once per second for 60 samples. FPS shown by the F3/Sodium debug overlay is a short-window snapshot, **not** a one-minute mean. Single preliminary A/B run; no statistically proven speedup or general guarantee.

| Metric | ATM10 only | ATM10 + Crypto Economy |
|---|---:|---:|
| Physical mod JARs | 494 | 495 |
| Loaded mod identifiers (including nested dependencies) | 533 | 534 |
| TPS (1 min) | 20.0 | 20.0 |
| MSPT median (1 min) | 14.2 | 13.0 |
| MSPT P95 (1 min) | 18.3 | 18.2 |
| MSPT max (1 min) | 69.6 | 221.4 |
| FPS (debug screenshot) | 305 | 325 |
| Sodium displayed P50 FPS | 335 | 422 |
| Sodium displayed P98 FPS | 115 | 116 |
| Sodium displayed P99.5 FPS | 106 | 98 |
| Process CPU %, Spark 1 min | 15 | 15 |
| Process working set, mean GiB | 13.04 | 12.77 |
| Process working set, max GiB | 13.24 | 12.82 |
| Priced items (loaded world recipes) | — | 32501 |

**Result:** no sustained TPS reduction was observed; median and P95 tick durations were similar. A larger isolated maximum tick was recorded with Crypto Economy; cause not isolated. Process memory differences may reflect heap/GC behavior. Chunk generation and initial recipe/JEI loading were excluded. Further repeated trials and active mining, market and construction scenarios are needed before claiming full workload performance.

Tested build: [1.2.2 commit `4b73b55`](https://github.com/LockDoor3/crypto-economy/commit/4b73b55acb947495f323bd2ea1aed0be18c67d46); JAR SHA-256 `4FA03A98E222949778E2B1F6B9B03EC56A8EFAABAA301561505E326BA982FBF0`. The later Jade and model-surface update is not the measured binary. ASIC load testing was paused before continuous power was connected; no mining or construction-load result is claimed.

## Original screenshots

### ATM10 only

![Baseline](baseline-idle-no-mod.png)

### ATM10 + Crypto Economy 1.2.2

![With mod](with-mod-idle.png)

## Raw measurements

- [Baseline Spark](baseline-spark.txt), [baseline memory](baseline-idle-memory.csv), [baseline JSON](baseline-measurement.json).
- [With mod Spark](with-mod-spark.txt), [with mod memory](with-mod-idle-stable-memory.csv), [with mod JSON](with-mod-measurement.json).

## Active catalogue scrolling (additional scenario)

One minute of manually browsing the populated catalogue (32,501 priced items). The next Spark sample was taken immediately after closing the interface.

| Metric | Active Shop |
|---|---:|
| TPS (1 min) | 20.0 |
| MSPT median (1 min) | 12.0 |
| MSPT P95 (1 min) | 16.0 |
| MSPT max (1 min) | 179.0 |
| Process CPU % (Spark, 1 min) | 15 |
| Mean working set (GiB) | 12.26 |

FPS while the screen was open was not directly recorded; the screenshot after closing the Shop showed 312 FPS.

![Loaded shop catalogue](active-shop.png)

![Spark after active Shop](active-shop-spark.png)

[Raw Spark](active-shop-spark.txt), [process samples](with-mod-active-shop-memory.csv), [measurement JSON](active-shop-measurement.json).
