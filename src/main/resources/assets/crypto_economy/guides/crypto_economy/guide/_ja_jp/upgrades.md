---
navigation:
  parent: "category-hardware.md"
  title: "アップグレードカード"
  icon: "crypto_economy:upgrade_energy"
  position: 60
item_ids:
  - "crypto_economy:upgrade_energy"
  - "crypto_economy:upgrade_muffling"
  - "crypto_economy:upgrade_speed"
---

# アップグレードカード

<Row>
  <ItemImage id="crypto_economy:upgrade_energy" scale="2" />

  <ItemImage id="crypto_economy:upgrade_muffling" scale="2" />

  <ItemImage id="crypto_economy:upgrade_speed" scale="2" />
</Row>

アップグレードカードは既存装置を改良します。リグが何かを生成するために必要な GPU やカセットの代わりにはなりません。

## 課題に合ったアップグレードを選ぶ

| カード | 選択の目安 |
| --- | --- |
| 速度 | 電力に余裕があり、生成量を増やしたい |
| 効率 | 消費電力が制約になっている |
| 消音 | より静かな稼働にしたい |

既定のサーバー設定では速度カード1枚につき基本ハッシュレートの2%を加算します。基本リグと ASIC は最大64枚、サーバーマイナーは最大96枚に対応します。3台すべてで65～80枚目は1枚あたり基本電力倍率に5ポイント（オレンジ）、81枚目以降は10ポイント（赤）を加算します。カードごとの設定済みハッシュレート上昇量は変わりません。効率カードは最大16枚で、設定された段階（既定2%）に応じて消費を削減します。

## スタックを手動で装着する

カードを手に持ち、稼働中であっても基本リグ、サーバーマイナー、ASIC を Shift＋右クリックします。装着可能な数量のみ挿入され、残りは手元に残ります。

## 速度をさらに上げる前に

先に利用可能な FE とモジュールの消耗を確認してください。変更前後で表示される必要電力を比較してください。電力供給が頻繁に切れる状態では速度設定を高めても意味がありません。

<RecipesFor id="crypto_economy:upgrade_energy" fallbackText="" />

<RecipesFor id="crypto_economy:upgrade_muffling" fallbackText="" />

<RecipesFor id="crypto_economy:upgrade_speed" fallbackText="" />


## ネザライトの容量

既定上限では元の所有者がネザライトマイニングを獲得すると、基本リグと ASIC の速度カード上限が64枚から96枚、サーバーマイナーが96枚から128枚に増加します。所有権は装置の初回設置時に保存され、通常の回収・再設置・譲渡後も保持されます。固定の既定バッテリーは基本 / ASIC / サーバーで35,000 / 20,000 / 150,000 FE であり、特典に依存しません。[実績](achievements.md) を参照してください。

## 関連項目

- [ASIC ROCK](asic.md)

[ハードウェア](category-hardware.md)
