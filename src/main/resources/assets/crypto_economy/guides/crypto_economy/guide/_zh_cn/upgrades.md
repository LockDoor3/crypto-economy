---
navigation:
  parent: "category-hardware.md"
  title: "升级卡"
  icon: "crypto_economy:upgrade_energy"
  position: 60
item_ids:
  - "crypto_economy:upgrade_energy"
  - "crypto_economy:upgrade_muffling"
  - "crypto_economy:upgrade_speed"
---

# 升级卡

<Row>
  <ItemImage id="crypto_economy:upgrade_energy" scale="2" />

  <ItemImage id="crypto_economy:upgrade_muffling" scale="2" />

  <ItemImage id="crypto_economy:upgrade_speed" scale="2" />
</Row>

升级卡改变现有设备，但不能代替矿机生产所需的显卡或计算模块。

## 选择适合问题的升级

| 卡片 | 选择场景 |
| --- | --- |
| 速度 | 电力充足，希望提升产量 |
| 效率 | 耗电是主要限制 |
| 静音 | 希望运行更安静 |

默认服务器设置下，每张速度卡增加基础算力的 2%。基础矿机及 ASIC 最多接收 64 张；服务器矿机最多 96 张。三种设备中，第 65–80 张卡各为基础耗电倍率增加 5 个百分点（橙色），第 81 张及以上各增加 10 个百分点（红色）。每张卡仍提供相同的配置算力增益。最多 16 张效率卡按配置步长减少消耗（默认每张 2%）。

## 手动插入一整组

手持卡片并 Shift + 右键基础矿机、服务器矿机或 ASIC，即使运行中也可以。仅插入适合剩余容量的数量，其余留在手中。

## 添加更多速度之前

先检查可用 FE 及模块磨损情况。比较更改前后设备显示的需求；如果电力不断中断，提高速度的作用很小。

<RecipesFor id="crypto_economy:upgrade_energy" fallbackText="" />

<RecipesFor id="crypto_economy:upgrade_muffling" fallbackText="" />

<RecipesFor id="crypto_economy:upgrade_speed" fallbackText="" />


## 下界合金容量

默认限额下，原始所有者获得的下界合金挖矿成就会将基础矿机及 ASIC 的速度卡上限由 64 提升至 96 张，服务器矿机由 96 提升至 128 张。设备首次放置时保存所有权，并在正常拆除、重新安装或转移时保留。基础 / ASIC / 服务器的固定默认电池容量分别为 35,000 / 20,000 / 150,000 FE，与奖励无关。参见[成就](achievements.md)。

## 相关内容

- [ASIC ROCK](asic.md)

[硬件](category-hardware.md)
