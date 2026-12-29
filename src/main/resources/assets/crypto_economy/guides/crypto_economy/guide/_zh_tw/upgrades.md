---
navigation:
  parent: "category-hardware.md"
  title: "升級卡"
  icon: "crypto_economy:upgrade_energy"
  position: 60
item_ids:
  - "crypto_economy:upgrade_energy"
  - "crypto_economy:upgrade_muffling"
  - "crypto_economy:upgrade_speed"
---

# 升級卡

<Row>
  <ItemImage id="crypto_economy:upgrade_energy" scale="2" />

  <ItemImage id="crypto_economy:upgrade_muffling" scale="2" />

  <ItemImage id="crypto_economy:upgrade_speed" scale="2" />
</Row>

升級卡改變現有設備，但不能代替礦機生產所需的顯示卡或運算模組。

## 選擇適合問題的升級

| 卡片 | 選擇場景 |
| --- | --- |
| 速度 | 電力充足，希望提升產量 |
| 效率 | 耗電是主要限制 |
| 靜音 | 希望執行更安靜 |

預設伺服器設定下，每張速度卡增加基礎算力的 2%。基礎礦機及 ASIC 最多接收 64 張；伺服器礦機最多 96 張。三種設備中，第 65–80 張卡各為基礎耗電倍率增加 5 個百分點（橘色），第 81 張及以上各增加 10 個百分點（紅色）。每張卡仍提供相同的設定算力增益。最多 16 張效率卡按設定步長減少消耗（預設每張 2%）。

## 手動插入一整組

手持卡片並 Shift + 滑鼠右鍵基礎礦機、伺服器礦機或 ASIC，即使執行中也可以。僅插入適合剩餘容量的數量，其餘留在手中。

## 新增更多速度之前

先檢查可用 FE 及模組磨損情況。比較更改前後設備顯示的需求；如果電力不斷中斷，提高速度的作用很小。

<RecipesFor id="crypto_economy:upgrade_energy" fallbackText="" />

<RecipesFor id="crypto_economy:upgrade_muffling" fallbackText="" />

<RecipesFor id="crypto_economy:upgrade_speed" fallbackText="" />


## 獄髓容量

預設限額下，原始擁有者獲得的獄髓挖礦成就會將基礎礦機及 ASIC 的速度卡上限由 64 提升至 96 張，伺服器礦機由 96 提升至 128 張。設備首次放置時儲存所有權，並在正常拆除、重新安裝或轉移時保留。基礎 / ASIC / 伺服器的固定預設電池容量分別為 35,000 / 20,000 / 150,000 FE，與獎勵無關。參見[成就](achievements.md)。

## 相關內容

- [ASIC ROCK](asic.md)

[硬體](category-hardware.md)
