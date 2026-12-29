---
navigation:
  parent: "category-realty.md"
  title: "Kesalahan konstruksi"
  icon: "minecraft:barrier"
  position: 40
---

# Kesalahan konstruksi

<ItemImage id="minecraft:barrier" scale="2" />

**Berkas hilang atau tidak terbaca:** buka folder skema instans saat ini, ekstrak berkas, periksa formatnya, dan segarkan. Berkas atau skema berukuran terlalu besar dapat ditolak saat dibaca.

**Lokasi terhalang:** pindahkan pratinjau ke medan yang dihasilkan dan dimuat dalam radius serta batas dunia yang diizinkan. Minggirlah jika pratinjau bersinggungan dengan pemain Anda. Mod memeriksa posisi terisi, blok terlindungi, dan penyimpanan sebelum membangun.

**Bahan atau dana:** bahan toko yang belum diteliti tampil sebagai kekurangan, tetapi tidak mencegah pesanan. Teliti untuk melanjutkan penempatannya. Untuk blok tanpa harga yang memenuhi syarat, pasok barang yang cocok atau sembunyikan bahan. Jika perkiraan berubah, buka kembali atau segarkan dan periksa total baru sebelum mengonfirmasi. Pekerjaan aktif lainnya dapat menghalangi pekerjaan baru.

**Batas ukuran:** bawaan 5.000.000 perubahan blok, 10.000.000 sel lokasi diperiksa, dan 5.000.000 sel diimpor termasuk udara. Pengaturan server dapat menaikkan menjadi 250.000.000 / 500.000.000 / 50,000,000. Berkas terkompresi dan NBT terurai secara bawaan 16 / 256 MiB dan dapat dinaikkan menjadi 1.024 / 16.384 MiB. Batas efektif bergantung pada heap JVM. Jangkauan penempatan dari titik pembelian masih paling jauh 500 blok.

**Pembangunan menunggu:** periksa **Bangunan Saya** untuk jeda manual, keberadaan pemain, dan chunk yang dimuat. Klik **Menunggu bahan**, atau buka **Bahan yang kurang** dari pesanan aktif. Gunakan **Ambil dari inventaris** dengan barang biasa yang cocok untuk mengisi jumlah dicadangkan / diperlukan, atau secara eksplisit lanjutkan tanpa jumlah yang kurang. Membawa barang saja tidak mengisi cadangan, dan mod tidak membelinya secara otomatis.

**Terhalang atau menunggu stok:** blok tak terduga menjeda pesanan aktif tanpa mengembalikan dana atau menghabiskan penempatan itu. Pulihkan lokasi yang dikonfirmasi untuk melanjutkan, atau batalkan secara eksplisit. Pemilik pesanan mendapat pemberitahuan chat pribadi dalam gim, bukan siaran. Penyelesaian berhasil tetap menampilkan nama dan biaya bangunan dengan suaranya, tanpa pesan chat penyelesaian.

**Pemulihan diperlukan:** jika catatan bahan atau penempatan yang dipulihkan tidak dapat diverifikasi, pesanan mempertahankan tempatnya dalam satu slot pembangunan aktif dunia. Pesanan tidak melanjutkan penempatan blok atau mengeluarkan pengembalian dana otomatis. Ini bukan jeda manual: jangan buat pesanan kedua atau hapus pesanan pertama. Simpan cadangan dunia untuk administrator.

**Dinonaktifkan di server:** tombol Properti yang tidak tersedia mencerminkan pengaturan server, bukan masalah saldo. Operator dapat memeriksa `/crypto_economy settings realty`; tambahkan `on` atau `off` untuk mengubahnya. Menonaktifkan akses tidak membatalkan pesanan yang telah diterima. Dengan JAR klien dan server yang cocok, mengaktifkan Properti memungkinkan impor skema lokal melalui geometri kanonis terbatas; izin dan batas server tetap berlaku.

## Baca pemberitahuan jeda

Pemberitahuan chat pribadi mengidentifikasi penyebab nyata lebih tepat daripada status umum “blok menghalangi”. Entitas hidup yang menghalangi disertai nama/jenis, koordinat aktual, dan koordinat blok yang dimaksud; pindahkan entitas itu. Pemberitahuan penyangga hilang mengidentifikasi blok tambahan dan posisi penyangga yang diperlukan. Jika penyangga adalah penempatan terencana lainnya, pembangunan mengurutkan dependensi belum dibayar terlebih dahulu tanpa mengubah bagian awal yang sudah dibayar. Jika penyangga hilang setelah penempatannya selesai, pulihkan jika diizinkan rencana daripada menghancurkan blok yang tidak terkait. Penyangga bersiklus atau belum diteliti tetap dijeda tanpa tagihan baru. Air/lava mengalir tidak perlu dibersihkan; sumber aktual, isi terlindungi, dan sel terkonfirmasi yang berubah tetap terlindungi. Cadangkan dunia sebelum mengganti build mod: pesanan aktif dapat mencatat checkpoint urutan dependensi baru dan build sebelumnya mungkin tidak memahaminya. Pesan dibatasi frekuensinya; pekerjaan dijeda mempertahankan checkpoint dan dana cadangannya. Jangan pernah menghapus paksa blok atau membuang checkpoint untuk melewati verifikasi.

Jika penempatan sumber air dalam pesanan lama terhalang magma atau pasir jiwa di samping piston lengket, mekanisme mungkin telah menggeser bloknya sendiri ke kolom air yang akan datang. Jangan hapus blok secara sembarangan: mungkin bagian lift yang sudah dibayar. Pesanan baru menunda piston baru yang dipasangnya sendiri; tidak mengubah pesanan lama yang telah diterima secara retroaktif. Jurnal penempatan piston yang tidak dapat diverifikasi menjeda pesanan baru alih-alih menebak kepemilikan blok.

[Pesan bangunan](realty.md) · [Indeks panduan](index.md)
