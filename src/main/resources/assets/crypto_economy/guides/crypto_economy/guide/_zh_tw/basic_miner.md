---
navigation:
  parent: "category-mining.md"
  title: "基礎礦機"
  icon: "crypto_economy:basic_mining_rig"
  position: 80
item_ids:
  - "crypto_economy:basic_mining_rig"
---

# 基礎礦機

<ItemImage id="crypto_economy:basic_mining_rig" scale="2" />

從一張工作正常的顯示卡開始。增加顯示卡會同時提高礦機的算力和每刻所需電力。

漏斗和相容物品管道可從任意側面插入工作正常的顯示卡，即使礦機開啟也可插入。提取顯示卡前需關閉礦機。

## 首次啟動

1. 為礦機供應 FE，並將工作正常的顯示卡放入運算插槽。
2. 啟用設備前選擇幣種並檢查收益接收者。
3. 同時檢查產量與能量。若礦機不斷停止，請檢查 FE 供電及紅石模式。

## 兩個未升級示例

| 已安裝顯示卡 | MH/s | FE/t 總計 |
| --- | --- | --- |
| 1 × RTX 2060 Super | 32 | 120 |
| 6 × CMP 170HX | 1,458 | 4,520 |

## 設定供電容量

以上總耗電已包含機箱的 20 FE/t。預設 35,000 FE 快取用於儲存能源，並非礦機每刻產生或所需的能量。

## 標稱每小時挖礦產量

每次挖一種幣，持續供電、預設設定、無升級，且每秒 20 刻。這些示例是虛擬幣種數量，而非 USDT 或保證收益。

| 設定 | BTC / 小時 | ETH / 小時 |
| --- | --- | --- |
| 1 × RTX 2060 Super | 0.01 | ⅓ |
| 6 × CMP 170HX | 0.455625 | 15.1875 |

<RecipesFor id="crypto_economy:basic_mining_rig" fallbackText="" />


**獄髓挖礦：** 預設設定下，原始擁有者的合格基礎礦機最多容納 96 張速度卡，而非 64 張；第 65–80 張各增加 5 個百分點的基礎耗電（橘色），第 81–96 張各增加 10 個百分點（紅色）。預設快取不會隨成就改變。參見[成就](achievements.md)。

## 相關內容

- [顯示卡](gpu.md)
- [挖礦收益](payouts.md)

[挖礦與收益](category-mining.md)
