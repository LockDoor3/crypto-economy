---
navigation:
  parent: "category-mining.md"
  title: "Rig penambangan dasar"
  icon: "crypto_economy:basic_mining_rig"
  position: 80
item_ids:
  - "crypto_economy:basic_mining_rig"
---

# Rig penambangan dasar

<ItemImage id="crypto_economy:basic_mining_rig" scale="2" />

Mulai dengan satu GPU yang berfungsi. Menambah kartu meningkatkan laju hash rig dan daya yang dibutuhkan tiap tick.

Corong dan pipa barang yang kompatibel dapat memasukkan GPU yang berfungsi dari sisi mana pun, bahkan saat rig menyala. Matikan rig untuk mengeluarkan GPU.

## Pengoperasian pertama

1. Pasok FE ke rig dan tempatkan GPU yang berfungsi di slot komputasi.
2. Pilih koin dan periksa penerima pembayaran sebelum mengaktifkan mesin.
3. Periksa produksi dan energi bersama. Jika rig terus berhenti, periksa suplai FE dan mode redstone.

## Dua contoh tanpa modifikasi

| GPU terpasang | MH/s | Total FE/t |
| --- | --- | --- |
| 1 × RTX 2060 Super | 32 | 120 |
| 6 × CMP 170HX | 1.458 | 4.520 |

## Sesuaikan sambungan daya

Total ini sudah mencakup konsumsi rangka 20 FE/t. Penyimpanan bawaan 35.000 FE menyimpan energi; ini bukan jumlah energi yang dihasilkan atau dibutuhkan rig setiap tick.

## Hasil penambangan nominal per jam

Satu koin dalam satu waktu, daya terus-menerus, pengaturan bawaan, tanpa peningkatan dan 20 tick per detik. Contoh ini menampilkan koin virtual, bukan USDT atau pembayaran yang dijamin.

| Konfigurasi | BTC / jam | ETH / jam |
| --- | --- | --- |
| 1 × RTX 2060 Super | 0,01 | ⅓ |
| 6 × CMP 170HX | 0,455625 | 15,1875 |

<RecipesFor id="crypto_economy:basic_mining_rig" fallbackText="" />


**Penambangan Netherite:** rig dasar yang memenuhi syarat milik pemilik asli menampung hingga 96 kartu Kecepatan pada pengaturan bawaan, bukan 64; kartu 65–80 menambah masing-masing 5 poin persentase pada daya dasar (jingga), dan 81–96 masing-masing menambah 10 (merah). Penyimpanan bawaan tidak berubah karena pencapaian. Lihat [Pencapaian](achievements.md).

## Bacaan terkait

- [Kartu grafis](gpu.md)
- [Pembayaran penambangan](payouts.md)

[Penambangan & pembayaran](category-mining.md)
