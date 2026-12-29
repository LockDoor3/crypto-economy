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

ASIC ROCK には電力が必要ですが GPU やカセットは不要です。チップが内蔵されているので交換する演算モジュールはありません。

## 既定設定の場合

| パラメーター | 値 |
| --- | --- |
| ハッシュレート | 96 MH/s |
| 消費電力 | 200 FE/t |
| エネルギーバッファー | 20,000 FE（既定） |

## 始動と確認

1. FE を接続し、採掘する通貨を選択し、報酬の受取人を確認します。
2. 装置を有効化して、選択したレッドストーンモードで稼働できることを確認します。
3. 速度、電力消費、音量を変更する場合は対応するアップグレードカードを使用してください。

## 1時間あたりの公称採掘量

一度に1種類の通貨、連続電力供給、既定設定、アップグレードなし、毎秒20ティックでの例です。仮想通貨の数量であり、USDT や保証された報酬ではありません。

| 構成 | BTC / 時間 | ETH / 時間 |
| --- | --- | --- |
| ASIC ROCK | 0.03 | 1 |

<RecipesFor id="crypto_economy:asic_rock" fallbackText="" />

## 関連項目

- [アップグレードカード](upgrades.md)
- [採掘報酬](payouts.md)

[マイニングと採掘報酬](category-mining.md)

**ネザライトマイニング：** 元の所有者の ASIC は既定設定で64枚ではなく最大96枚の速度カードに対応します。65枚目以降はオレンジ・赤の高消費電力段階が適用されます。アップグレードによって20,000 FE の既定バッファーは増加しません。
