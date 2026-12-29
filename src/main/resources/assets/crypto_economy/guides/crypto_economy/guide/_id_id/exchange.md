---
navigation:
  parent: "category-exchange.md"
  title: "Dompet sederhana: beli dan jual koin"
  icon: "minecraft:gold_ingot"
  position: 140
---

# Dompet sederhana: beli dan jual koin

<ItemImage id="minecraft:gold_ingot" scale="2" />

Saldo USDT ditampilkan penuh dengan pengelompokan digit di bawah 10 septiliun USDT (10^25); pada atau di atas ambang itu dapat disingkat. Ini hanya format tampilan.

## Transaksi spot pertama Anda

1. Buka laptop dan pilih **Dompet**. Tekan **Beli** dan pilih koin yang tersedia untuk dibeli. Memilih baris koin di dompet justru membuka grafiknya; tidak membuat pesanan.

2. Masukkan jumlah yang akan dibelanjakan dalam USDT gim, atau jumlah koin pilihan yang ingin dibeli. Kolom lain diperbarui pada kutipan harga saat ini. Periksa kedua angka, lalu tekan **Beli**.

3. Untuk menjual, kembali ke **Dompet → Jual** lalu pilih koin. Masukkan jumlah yang akan dijual dan periksa total USDT sebelum menekan **Jual**. Hanya saldo bebas yang dapat dijual. Temukan transaksi Anda di **Riwayat → Spot**.


## Membaca dompet

**Total Portofolio** mencakup USDT gim dan kepemilikan yang bisa dinilai. Jika satu kutipan harga hilang, kepemilikannya dikecualikan dari subtotal hingga harga kembali; koin tidak hilang. Total selalu ditampilkan penuh dengan pengelompokan digit, tidak dengan satuan singkat. Perubahan satu jam adalah angka terpisah. Tanda pisah berarti tidak ada pembanding yang sesuai.

Koin yang disematkan tetap di atas dalam dompet dan daftar Beli. Jual hanya menampilkan koin dengan saldo bebas positif, bahkan jika koin tersembunyi disematkan. Buka koin untuk memeriksa grafik (hari, minggu, bulan, atau tahun) atau menyematkannya. **Kirim** membuka transfer ke pemain lain, bukan penjualan.


Klik ikon koin atau teks harga di kepala grafik mode sederhana untuk membuka dialog informasi koin yang sama dengan tombol Info lanjutan. Ini tidak memulai transaksi atau mengubah sematan.

## Beralih tampilan

Pilih **Pengaturan → Tampilan lanjutan** untuk pesanan limit dan futures. Kedua tampilan menggunakan dompet dan riwayat gim yang sama. Pembelian spot tidak menggunakan leverage.

Antarmuka mengingat navigasi, periode grafik, dan kontrol pesanan. Jumlah yang dimasukkan dan transaksi yang belum dikirim tidak dilanjutkan otomatis.


## Hadiah pencapaian bursa

Netherite Bursa yang diperoleh menghapus biaya transfer antarpemain milik pemiliknya dan menaikkan batas futures pribadi dari 125× menjadi 150×. Transfer biasa menggunakan biaya 2% (dibulatkan ke bawah sesuai presisi aset); hadiah tidak mengubah harga transaksi atau biaya pemain lain. Lihat [Pencapaian](achievements.md).

Live Crypto diaktifkan secara bawaan di server. Gangguan koneksi singkat mempertahankan harga yang sudah dikonfirmasi paling lama selama jendela kesegaran terkonfigurasi (10 detik secara bawaan, termasuk batasnya). Pasangan Spot yang sepi dapat dikonfirmasi ulang melalui pengamatan resmi terbaru dengan ID dan harga transaksi terakhir yang sama. Futures mempertahankan harga transaksi terakhir yang sebenarnya melalui snapshot penyedia yang diperiksa dan tetap memerlukan harga mark yang baru secara independen. Waktu transaksi asli dipertahankan. Respons gagal, kedaluwarsa, atau bertentangan tidak dapat memperbarui konfirmasi. Pasangan dijeda dan konfirmasi kedaluwarsa tidak dapat mengizinkan pesanan; harga referensi terakhir yang diterima atau bawaan hanya untuk tampilan. Dunia baru tanpa jaringan menggunakan harga referensi bawaan hingga data langsung pulih. Setelah dua konfirmasi baru dari umpan Spot, pesanan langsung tertunda diperiksa bahkan jika harga tidak berubah. Respons terlambat tidak dapat menimpa harga yang lebih baru dan telah diterima. Administrator dapat menonaktifkan Live Crypto secara eksplisit untuk pembelian/penjualan Spot biasa dengan harga tetap; pesanan Spot lanjutan dan Futures tetap tidak tersedia.

Mod meminta metadata Spot hanya untuk 20 koin yang didukung, mengompres respons pasar, dan membatasi waktu tunggu jaringan. Timeout transportasi atau pengaturan ulang koneksi dapat beralih satu kali ke host resmi Binance Spot lainnya; pembatasan penyedia, batas laju permintaan, respons tidak valid, dan permintaan yang dibatalkan tidak memicu peralihan tersebut. Peralihan yang berhasil mempertahankan sumber harga resmi untuk sesi saat ini.

Saat koneksi membeku sementara, riwayat candle yang sudah dimuat tetap terlihat dalam dompet terbuka yang sama. Koin, pasar, interval, dan posisi gulir riwayat yang dipilih dipertahankan. Tidak ada candle baru yang direkayasa; pemuatan riwayat tambahan dilanjutkan setelah pemulihan. Menonaktifkan Live Crypto secara eksplisit mempertahankan perilaku harga tetap yang ada.

## Bacaan terkait

- [Spot: perdagangan koin dengan harga pasar atau limit](exchange_spot.md)
- [Futures: buka dan tutup posisi](exchange_futures.md)
- [Portofolio: dana bebas, cadangan, dan posisi](exchange_portfolio.md)
- [Riwayat: temukan transaksi](exchange_history.md)
- [Pembayaran penambangan](payouts.md)

[Panduan dompet](category-exchange.md)
