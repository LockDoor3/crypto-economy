---
navigation:
  parent: "category-mining.md"
  title: "基础矿机"
  icon: "crypto_economy:basic_mining_rig"
  position: 80
item_ids:
  - "crypto_economy:basic_mining_rig"
---

# 基础矿机

<ItemImage id="crypto_economy:basic_mining_rig" scale="2" />

从一张工作正常的显卡开始。增加显卡会同时提高矿机的算力和每刻所需电力。

漏斗和兼容物品管道可从任意侧面插入工作正常的显卡，即使矿机开启也可插入。提取显卡前需关闭矿机。

## 首次启动

1. 为矿机供应 FE，并将工作正常的显卡放入计算槽。
2. 启用设备前选择币种并检查收益接收者。
3. 同时检查产量与能量。若矿机不断停止，请检查 FE 供电及红石模式。

## 两个未升级示例

| 已安装显卡 | MH/s | FE/t 总计 |
| --- | --- | --- |
| 1 × RTX 2060 Super | 32 | 120 |
| 6 × CMP 170HX | 1,458 | 4,520 |

## 配置供电容量

以上总耗电已包含机箱的 20 FE/t。默认 35,000 FE 缓存用于存储能源，并非矿机每刻生成或所需的能量。

## 标称每小时挖矿产量

每次挖一种币，持续供电、默认设置、无升级，且每秒 20 刻。这些示例是虚拟币种数量，而非 USDT 或保证收益。

| 配置 | BTC / 小时 | ETH / 小时 |
| --- | --- | --- |
| 1 × RTX 2060 Super | 0.01 | ⅓ |
| 6 × CMP 170HX | 0.455625 | 15.1875 |

<RecipesFor id="crypto_economy:basic_mining_rig" fallbackText="" />


**下界合金挖矿：** 默认设置下，原始所有者的合格基础矿机最多容纳 96 张速度卡，而非 64 张；第 65–80 张各增加 5 个百分点的基础耗电（橙色），第 81–96 张各增加 10 个百分点（红色）。默认缓存不会随成就改变。参见[成就](achievements.md)。

## 相关内容

- [显卡](gpu.md)
- [挖矿收益](payouts.md)

[挖矿与收益](category-mining.md)
