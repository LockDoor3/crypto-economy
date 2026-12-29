---
navigation:
  parent: "category-mining.md"
  title: "服务器矿机"
  icon: "crypto_economy:server_mining_rig"
  position: 90
item_ids:
  - "crypto_economy:server_mining_rig"
---

# 服务器矿机

<ItemImage id="crypto_economy:server_mining_rig" scale="2" />

服务器的六个槽各可安装一个 170HX 计算模块。先从一个槽开始；满载服务器需要六倍计算设备供电，加上相同的机箱开销。

漏斗和兼容物品管道可从服务器任意部分的任意侧面插入工作正常的计算模块，即使设备正在运行。提取模块前需关闭服务器矿机。

## 启用服务器矿机

1. 若在商店购买，请先研究基础矿机，再研究服务器矿机。购买价格与研究费用分开收取。
2. 供应 FE，插入工作正常的计算模块并选择币种和收益接收者。
3. 开始挖矿。若加入另一个计算模块导致产量停止，请检查电源能提供的 FE/t。

## 默认负载，无升级

| 已使用槽位 | MH/s | FE/t 总计 |
| --- | --- | --- |
| 1 / 6 | 729 | 2,270 |
| 6 / 6 | 4,374 | 13,520 |

## 准确区分单位

默认能量存储为 150,000 FE，与成就所有权及升级无关。算力衡量挖矿速度，而非 USDT 收入：设备生产你所选的币种。

## 标称每小时挖矿产量

每次挖一种币，持续供电、默认设置、无升级，且每秒 20 刻。这些示例是虚拟币种数量，而非 USDT 或保证收益。

| 配置 | BTC / 小时 | ETH / 小时 |
| --- | --- | --- |
| 1 × 170HX 计算模块 | 0.2278125 | 7.59375 |
| 6 × 170HX 计算模块 | 1.366875 | 45.5625 |

<RecipesFor id="crypto_economy:server_mining_rig" fallbackText="" />


**下界合金挖矿：** 默认设置下原始所有者的服务器矿机最多可安装 128 张速度卡，而非 96 张；额外卡会继续提升耗电。参见[成就](achievements.md)。

## 相关内容

- [服务器计算模块](cassette.md)
- [挖矿收益](payouts.md)

[挖矿与收益](category-mining.md)
