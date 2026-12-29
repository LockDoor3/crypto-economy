# Minecraft 26.3 performance benchmark — Crypto Economy 1.2.2

[Русская версия](README_RU.md) · [ATM10 1.21.1 benchmark](https://github.com/LockDoor3/crypto-economy/blob/1.21.1/docs/benchmarks/atm10-1.2.2/README.md)

> **1,000 powered Server Miners · 20.0 TPS · 11.3 ms median tick · 13.9 ms P95**

![Server tick duration scaling](tick-duration.svg)

## Results

All five scenarios held **20 TPS** over Spark's rolling one-minute window.

| Miners | TPS | Min / Med / P95 / Max, ms | FPS (snapshot) | Process CPU, % | RSS, GiB |
|---:|---:|---:|---:|---:|---:|
| 0 (idle) | 20.0 | 3.9 / 4.9 / 6.7 / 12.3 | 827 | 12.79 | 2.35 |
| 280 | 20.0 | 5.4 / 6.5 / 8.6 / 13.0 | 722 | 12.09 | 2.48 |
| 400 | 20.0 | 5.9 / 7.3 / 9.4 / 18.6 | 669 | 12.44 | 2.49 |
| 550 | 20.0 | 6.9 / 8.3 / 10.2 / 18.0 | 740 | 12.53 | 2.51 |
| 1000 | 20.0 | 9.8 / 11.3 / 13.9 / 32.1 | 697 | 13.02 | 1.93 |

![1,000 Server Miners in the real Minecraft client](screenshots/server-1000.png)

## Test environment

- December 29, 2026; Minecraft 26.3, NeoForge 26.3.0.119, Java 25.0.1; Crypto Economy 1.2.2.
- Ryzen 5 7600, RTX 4070, 32 GiB system memory; 12 GiB maximum Java heap (1 GiB initial); resolution 2560×1387.
- 14 mod JARs, including Sodium 0.9.4, Iris 1.12.3 (shaders disabled), Spark 1.10.199 and Powah. Exact filenames: [mod list](mods.txt).
- Render distance 12, simulation distance 13; VSync and frame-rate cap disabled; reduced FPS only when minimized.
- Integrated singleplayer server in a naturally generated world, stationary camera at the same position and orientation after stabilization. Same game process throughout the included runs.
- Baseline with Crypto Economy loaded but no active miners; progressively larger banks of powered Server Miners. Counts and 96 Speed Cards per miner (normal speed-card cap, not the Netherite bonus) were confirmed by the operator; no independent block-entity census was performed.
- Each scenario has a ~60-second OS process sampling window and a later Spark rolling one-minute snapshot. They are separate, partially overlapping windows (see raw data). The first idle attempt with AFK FPS throttling is excluded.

## Interpretation

At 1,000 devices, median tick duration rose from 4.9 to 11.3 ms (+6.4 ms); P95 rose from 6.7 to 13.9 ms. P95 consumed 27.8% of the 50-ms tick budget; even the observed maximum (32.1 ms) stayed under that budget in this one-minute sample. The limit was **not** reached.

FPS is a screenshot reading, not a minute average; differences are affected by scene rendering and sampling variability. OS working set is resident process memory, not allocated Java heap; it can decrease following GC or paging and is not evidence that more miners reduce memory use. CPU is the sampled process share of total logical-CPU capacity. The tests do not establish dedicated-server performance, long-run stability, multiplayer scaling, or performance on another computer. The separate ATM10 run is useful context, not a controlled cross-version comparison.

## Evidence

Original screenshots and CSVs, Spark excerpts (only benchmark-related chat lines), per-run summary including timestamps and hashes. The measured JAR is identified in [results.json](results.json).

- **Idle:** [PNG](screenshots/idle.png) · [Spark](raw/idle-spark.txt) · [CSV](raw/idle-process.csv)
- **280:** [PNG](screenshots/server-280.png) · [Spark](raw/server-280-spark.txt) · [CSV](raw/server-280-process.csv)
- **400:** [PNG](screenshots/server-400.png) · [Spark](raw/server-400-spark.txt) · [CSV](raw/server-400-process.csv)
- **550:** [PNG](screenshots/server-550.png) · [Spark](raw/server-550-spark.txt) · [CSV](raw/server-550-process.csv)
- **1000:** [PNG](screenshots/server-1000.png) · [Spark](raw/server-1000-spark.txt) · [CSV](raw/server-1000-process.csv)
