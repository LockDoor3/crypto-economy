---
navigation:
  parent: "category-mining.md"
  title: "ASIC ROCK"
  icon: "crypto_economy:asic_rock"
  position: 100
item_ids:
  - "crypto_economy:asic_rock"
---

# ASIC ROCK

<ItemImage id="crypto_economy:asic_rock" scale="2" />

ASIC ROCK 需要电力，但不需要显卡或计算模块。其芯片内置，因此无需更换计算模块。

## 默认设置

| 参数 | 数值 |
| --- | --- |
| 算力 | 96 MH/s |
| 耗电 | 200 FE/t |
| 能量缓存 | 20,000 FE（默认） |

## 启动与检查

1. 接入 FE，选择币种并核验收益接收者。
2. 启用设备，确认红石模式允许其运行。
3. 若需更改速度、耗电或声音，请使用对应升级卡。

## 标称每小时挖矿产量

每次挖一种币，持续供电、默认设置、无升级，且每秒 20 刻。这些示例是虚拟币种数量，而非 USDT 或保证收益。

| 配置 | BTC / 小时 | ETH / 小时 |
| --- | --- | --- |
| ASIC ROCK | 0.03 | 1 |

<RecipesFor id="crypto_economy:asic_rock" fallbackText="" />

## 相关内容

- [升级卡](upgrades.md)
- [挖矿收益](payouts.md)

[挖矿与收益](category-mining.md)

**下界合金挖矿：** 原始所有者的 ASIC 在默认设置下最多接收 96 而非 64 张速度卡。超过 64 张的部分适用橙色/红色高耗电等级；默认 20,000 FE 缓存不会随升级增加。
