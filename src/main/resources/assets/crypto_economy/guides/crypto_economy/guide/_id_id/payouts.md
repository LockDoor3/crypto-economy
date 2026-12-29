---
navigation:
  parent: "category-mining.md"
  title: "Imbalan tambang"
  icon: "minecraft:gold_nugget"
  position: 110
---

# Imbalan tambang

<ItemImage id="minecraft:gold_nugget" scale="2" />

Penambang menghasilkan satu koin pilihan untuk penerima yang dipilih. Koin yang ditambang tidak otomatis dijual untuk USDT.

Setiap penambang yang disalin mendapat identitas penambangan sendiri. Pekerjaan belum dibayar yang disalin tidak dihitung lagi; perangkat keras, keausan, dan pengaturan dipertahankan. Pemindahan blok normal mempertahankan periode awal yang belum selesai jika cocok dengan catatan server.

## Baca layar pembayaran

| Jumlah | Arti |
| --- | --- |
| Dihasilkan | Total koin yang dihasilkan |
| Dibayar | Sudah dikreditkan ke penerima |
| Dihasilkan − dibayar | Jumlah yang masih menunggu kredit |

## Saat saldo tidak berubah

1. Pada mesin, periksa koin dan penerima pilihan. Pada laptop, lihat koin yang sama dalam Pembayaran Penambangan.
2. Tunggu satu jendela penambangan penuh: 1.200 tick gim berjalan sekitar satu menit pada 20 TPS. Dunia yang dijeda atau lambat memerlukan waktu nyata lebih panjang.
3. Bandingkan yang dihasilkan dan dibayar, lalu periksa saldo koin, bukan saldo USDT. Untuk mendapatkan USDT, jual koin di Spot.

Jika **Dihasilkan** melebihi **Dibayar**, sebagian koin mungkin masih termasuk jendela penambangan aktif. Jika pengkreditan jendela selesai gagal, penambang mengantrekan kredit yang belum dibayar untuk percobaan ulang setelah 600 tick dunia (sekitar 30 detik pada 20 TPS). Periksa [riwayat transaksi](exchange_history.md) penerima yang sama, bukan menghitung jumlah dalam antrean sebagai dana yang dapat dibelanjakan.

## Pengaturan penambangan server

Di **Pengaturan server → Penambangan**, pengali pembayaran bawaan 1× dan dapat berkisar dari 0,1× hingga 100×. Ini memengaruhi koin baru yang diperoleh semua penambang, bukan konsumsi daya, keausan, peningkatan kecepatan atau efisiensi, atau produksi yang sudah diperoleh. Menonaktifkan penambangan menghentikan perolehan, penggunaan FE, dan keausan serta memblokir perdagangan dan penelitian perangkat penambangan baru. Mengaktifkan kembali mempertahankan komponen terpasang, penelitian sebelumnya, dan kredit tertunda.

## Contoh: satu koin, satu jam

Pada pengaturan bawaan dengan daya terus-menerus, satu RTX 2060 Super pada 32 MH/s memiliki hasil nominal 0,01 BTC per jam. ASIC pada 96 MH/s memiliki tiga kali hasil nominal: 0,03 BTC. Produksi aktual bervariasi.


## Pencapaian penambangan

Hanya pembayaran terkonfirmasi yang memajukan pencapaian penambangan. Nilai USDT ditetapkan menggunakan harga saat pembayaran; perubahan bursa berikutnya tidak menilai ulang. Pembayaran lama dengan kutipan harga yang tidak tercatat tidak diberi nilai USDT tebakan. Lihat [Pencapaian](achievements.md).

## Bacaan terkait

- [Bursa kripto](exchange.md)

[Penambangan & pembayaran](category-mining.md)
