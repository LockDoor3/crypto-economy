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

Tested build: [1.2.2 commit `4b73b55`](https://github.com/LockDoor3/crypto-economy/commit/4b73b55acb947495f323bd2ea1aed0be18c67d46); JAR SHA-256 `4FA03A98E222949778E2B1F6B9B03EC56A8EFAABAA301561505E326BA982FBF0`. The later Jade and model-surface update is not the measured binary. The initial ASIC load test was paused before continuous power was connected. The later independently measured ASIC scenario is documented below.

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

## 30 powered ASIC Rock units (additional scenario)

Tested the later [final CTM-compatible 1.2.2 build](https://github.com/LockDoor3/crypto-economy/commit/81123fc14fd1804466e29385d2f35392a4a99a2f), JAR SHA-256 `1DD74A1D10F2DC6EAB480EB1E1F575D78127F7A871B55C445EBC19E6B41DA75D`. Thirty ASIC Rock units, enabled and powered (operator confirmed), in three rows on a platform in the same natural world, with CTM enabled. Different viewpoint from idle baseline; FPS numbers are not a controlled renderer comparison. One-minute process sample 19:10:07–19:11:08 UTC+3; Spark was collected at 19:11:10 and the screenshot at 19:11:11.

| Metric | 30 ASIC Rock |
|---|---:|
| TPS (1 min) | 20.0 |
| MSPT median (1 min) | 12.2 |
| MSPT P95 (1 min) | 16.1 |
| MSPT max (1 min) | 189.4 |
| FPS (debug screenshot) | 213 |
| Process CPU % (Spark, 1 min) | 15 |
| Process CPU % (60 OS samples, mean) | 15.33 |
| Mean working set (GiB) | 12.00 |

No sustained TPS reduction was observed; one isolated longer tick was recorded. This is a single mining workload observation, not a proof of speedup or a benchmark of all miner types. Other mining workload observations follow; construction remains unmeasured.

![30 ASIC Rock units, Spark and F3 charts](asic-30-spark.png)

[Raw Spark](asic-30-spark.txt), [process samples](asic-30-memory.csv), [measurement JSON](asic-30-measurement.json).

## 30 powered Basic Mining Rig units

Same final CTM-compatible JAR and platform as the ASIC scenario; thirty Basic Mining Rig units (operator confirmed), with the ASICs removed. Process sampling 19:14:29–19:15:29 UTC+3; Spark collected at 19:15:44 and screenshot at 19:15:46. The rolling one-minute Spark window overlaps most, but not all, of the process sample window.

| Metric | 30 Basic Mining Rig |
|---|---:|
| TPS (1 min) | 20.0 |
| MSPT median (1 min) | 12.1 |
| MSPT P95 (1 min) | 14.6 |
| MSPT max (1 min) | 147.9 |
| FPS (debug screenshot) | 230 |
| Process CPU % (Spark, 1 min) | 13 |
| Process CPU % (59 OS samples, mean) | 14.91 |
| Mean working set (GiB) | 12.14 |

![30 Basic Mining Rig units, Spark and F3 charts](basic-30-spark.png)

[Raw Spark](basic-30-spark.txt), [process samples](basic-30-memory.csv), [measurement JSON](basic-30-measurement.json).

## Server Miner scaling: 30, 100 and 280 units

Every scenario held 20.0 TPS over the measured minute. Operators reported the Server Miners were powered and enabled, with 96 speed cards **per unit** in the 280-unit test (standard full speed without the Netherite bonus); no claim is made for 128-card bonus configurations. CTM remained enabled. Same final JAR and platform, approximately the same viewing angle; number of visible rigs increases. The FPS row is a point-in-time screenshot, not a minute mean. Spark and OS sample windows overlap, but are not perfectly aligned for 100 and 280. These are single-run observed values, not a statistical guarantee.

| Metric | 30 Server Miner | 100 Server Miner | 280 Server Miner |
|---|---:|---:|---:|
| TPS (1 min) | 20.0 | 20.0 | 20.0 |
| MSPT median (1 min) | 11.9 | 12.1 | 13.0 |
| MSPT P95 (1 min) | 15.4 | 14.9 | 15.9 |
| MSPT max (1 min) | 183.2 | 151.1 | 151.9 |
| FPS (debug screenshot) | 234 | 197 | 161 |
| Process CPU % (Spark, 1 min) | 14 | 13 | 13 |
| Process CPU % (OS samples, mean) | 14.90 | 14.69 | 15.04 |
| Mean working set (GiB) | 12.18 | 12.36 | 12.38 |

**Result:** no sustained TPS reduction was observed up to 280 enabled Server Miners on this system and workload. Client FPS fell as more rigs were visible; isolated long ticks are shown honestly. Construction, concurrent activity, longer endurance and 500+ unit tests remain unmeasured.

### 30 Server Miner
![30 Server Miner, Spark and F3 charts](server-30-spark.png)

[Raw Spark](server-30-spark.txt), [process samples](server-30-memory.csv), [measurement JSON](server-30-measurement.json).

### 100 Server Miner
![100 Server Miner, Spark and F3 charts](server-100-spark.png)

[Raw Spark](server-100-spark.txt), [process samples](server-100-memory.csv), [measurement JSON](server-100-measurement.json).

### 280 Server Miner
![280 Server Miner, Spark and F3 charts](server-280-spark.png)

[Raw Spark](server-280-spark.txt), [process samples](server-280-memory.csv), [measurement JSON](server-280-measurement.json).

Count corrected from the original operator estimate of 250 to 280 (28 rows of 10, confirmed from the screenshot and by the operator). All measured values and original screenshots are unchanged.
