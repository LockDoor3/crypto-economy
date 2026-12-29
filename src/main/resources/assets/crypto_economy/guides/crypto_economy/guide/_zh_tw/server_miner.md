---
navigation:
  parent: "category-mining.md"
  title: "伺服器礦機"
  icon: "crypto_economy:server_mining_rig"
  position: 90
item_ids:
  - "crypto_economy:server_mining_rig"
---

# 伺服器礦機

<ItemImage id="crypto_economy:server_mining_rig" scale="2" />

伺服器的六個槽各可安裝一個 170HX 運算模組。先從一個槽開始；滿載伺服器需要六倍計算設備供電，加上相同的機箱額外耗電。

漏斗和相容物品管道可從伺服器任意部分的任意側面插入工作正常的運算模組，即使設備正在執行。提取模組前需關閉伺服器礦機。

## 啟用伺服器礦機

1. 若在商店購買，請先研究基礎礦機，再研究伺服器礦機。購買價格與研究費用分開收取。
2. 供應 FE，插入工作正常的運算模組並選擇幣種和收益接收者。
3. 開始挖礦。若加入另一個運算模組導致產量停止，請檢查電源能提供的 FE/t。

## 預設負載，無升級

| 已使用插槽 | MH/s | FE/t 總計 |
| --- | --- | --- |
| 1 / 6 | 729 | 2,270 |
| 6 / 6 | 4,374 | 13,520 |

## 準確區分單位

預設能量儲存為 150,000 FE，與成就所有權及升級無關。算力衡量挖礦速度，而非 USDT 收入：設備生產你所選的幣種。

## 標稱每小時挖礦產量

每次挖一種幣，持續供電、預設設定、無升級，且每秒 20 刻。這些示例是虛擬幣種數量，而非 USDT 或保證收益。

| 設定 | BTC / 小時 | ETH / 小時 |
| --- | --- | --- |
| 1 × 170HX 運算模組 | 0.2278125 | 7.59375 |
| 6 × 170HX 運算模組 | 1.366875 | 45.5625 |

<RecipesFor id="crypto_economy:server_mining_rig" fallbackText="" />


**獄髓挖礦：** 預設設定下原始擁有者的伺服器礦機最多可安裝 128 張速度卡，而非 96 張；額外卡會繼續提升耗電。參見[成就](achievements.md)。

## 相關內容

- [伺服器運算模組](cassette.md)
- [挖礦收益](payouts.md)

[挖礦與收益](category-mining.md)
