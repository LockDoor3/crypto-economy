---
navigation:
  parent: "category-shop.md"
  title: "Antarmuka pasar"
  icon: "crypto_economy:market_interface"
  position: 130
item_ids:
  - "crypto_economy:market_interface"
  - "crypto_economy:advanced_market_interface"
  - "crypto_economy:me_market_interface"
---

# Antarmuka pasar

Jika Jade opsional terpasang, mengarahkan pandangan ke Antarmuka Pasar, Antarmuka ME, Rig Penambangan Dasar, Penambang ASIC atau salah satu bagian Server Penambangan yang dimiliki menampilkan pemilik blok sebenarnya dalam warna hijau. Ini bukan penerima pembayaran penambangan. Mod juga berfungsi tanpa Jade.

<Row>
  <ItemImage id="crypto_economy:market_interface" scale="2" />

  <ItemImage id="crypto_economy:advanced_market_interface" scale="2" />

  <ItemImage id="crypto_economy:me_market_interface" scale="2" />
</Row>

Antarmuka pasar membeli stok untuk pemiliknya dan menjual barang masukan yang memenuhi syarat. Sampelnya menentukan apa yang dibeli; sampel itu sendiri bukan stok penjualan.

**Antarmuka pasar biasa dan lanjutan hanya dapat membeli dan menjual barang setelah pemilik blok menelitinya di toko. Jika barang belum diteliti, pembelian maupun penjualan tidak akan berfungsi.**

Kedua antarmuka menggunakan aturan penjualan toko: hanya barang tidak rusak, termasuk daya tahan internal penuh untuk GPU dan kaset penambangan. Barang berpesona yang memenuhi syarat menghasilkan harga katalog dasar, bukan harga tambahan. Barang tanpa harga dan data atau isi khusus yang tidak cocok tetap dikecualikan; sampel pembelian dan penelitian tidak berubah.

## Siapa pemilik blok?

Pemain yang menempatkan salah satu antarmuka memilikinya. Antarmuka memeriksa penelitian toko pemain itu, membayar penjualan ke dompetnya, dan mendanai pembelian darinya. Hanya pemilik yang dapat mengubah sampel atau pengaturan. Mulai menambang blok menampilkan nama pemilik di atas hotbar.

Pemain lain tidak dapat menambang antarmuka Anda dengan tangan atau alat. Sebagai pemilik, gunakan beliung untuk menambang lebih cepat; tangan kosong juga bisa. Antarmuka lanjutan memiliki kekerasan batu. Jika perdagangan masih tertunda, tunggu hingga selesai sebelum menghancurkan blok.

Barang antarmuka yang jatuh menampilkan pemilik sebelumnya berwarna hijau. Menempatkannya lagi menetapkan pemasang baru sebagai pemilik; nama kosmetik ini tidak mentransfer dompet atau pengaturan lama.

## Pilih antarmuka

| Blok | Masukan / keluaran | Target stok hingga |
| --- | --- | --- |
| Biasa | 1 / 1 | 64 |
| Lanjutan | 9 / 9 | 576 |
| ME | Katalog baca saja / ekstraksi | Jumlah yang terjangkau saat ini |

## Atur pengisian stok

1. Tempatkan barang yang diinginkan di slot sampel. Tetapkan target stok sesuai keluaran dan anggaran.
2. Periksa Beli setelah memilih atau mengganti sampel. Aktifkan saat Anda siap mengizinkan blok membelanjakan USDT. Jual mengontrol barang masukan secara terpisah.
3. Jika pengisian stok berhenti, periksa penelitian, saldo, ruang keluaran, dan stok saat ini terhadap target.

Jika blok tidak dapat merekonsiliasi pembelian atau penjualan yang dipulihkan dengan bukti dompet, operasi tersebut ditahan. Blok tidak memberikan pembelian lain atau mengembalikan stok jual berdasarkan tebakan. Minta administrator memeriksa blok; menghancurkannya bukan langkah pemulihan.

## Ulangi pengaturan

Kartu konfigurasi menyalin sampel, target, dan sakelar. Tidak menggandakan barang dalam keluaran atau uang dalam dompet.

<RecipesFor id="crypto_economy:market_interface" fallbackText="" />

<RecipesFor id="crypto_economy:advanced_market_interface" fallbackText="" />

## Antarmuka Pasar ME

Pembelian dimulai nonaktif pada setiap penempatan baru. Sebagai pemilik, klik kanan blok dengan kedua tangan kosong untuk mengaktifkan atau menonaktifkan pembelian. Saat nonaktif, tidak ada stok tersedia yang ditampilkan dan tidak ada pembelian baru diterima. Sakelar disimpan bersama blok yang ditempatkan, tetapi tidak berpindah kepada pemilik berikutnya melalui barang yang jatuh. Jaringan penyimpanan dan pipa tidak memberikan identitas pemain ke antarmuka barang umum: lindungi blok aktif dan jaringan yang terhubung dari akses tanpa izin, karena otomasi terhubung membelanjakan dana dompet pemilik yang menempatkannya.

Transaksi biasa yang dibatalkan hanya dapat menghapus catatan reservasi terakhirnya sendiri yang terbukti belum dikonfirmasi saat tidak ada catatan sesudahnya; tidak ada pembelian, transaksi historis, atau reservasi yang tidak pasti yang dihapus. Pembatalan yang berselang-seling mempertahankan catatan pelepasan permanen. Batas keamanan 250.000 pembatalan bukan di akhir yang dipertahankan menjeda reservasi umum baru, bukan AE2 atau operasi dompet lain; reservasi yang ada tetap dapat diselesaikan. Batas penulisan per tick melindungi respons server; permintaan AE2 langsung mengekstrak maksimal jumlah yang dapat direpresentasikan dalam satu operasi, meskipun jumlah katalog yang ditampilkan lebih besar. Jika pemulihan diperlukan, minta operator berwenang memeriksa catatan alih-alih mengedit jurnal.

Antarmuka Pasar ME adalah katalog toko virtual khusus ekstraksi. Sambungkan ME Storage Bus AE2, atau sistem otomasi barang kompatibel lainnya, ke sisi mana pun. Dalam AE2, gunakan satu storage bus per katalog virtual pemilik dalam jaringan: beberapa sambungan dapat menjumlahkan kuantitas tersedia yang sama, tetapi tidak dapat membelanjakan dompet bersama dua kali. AE2 opsional; kapabilitas barang NeoForge biasa tersedia tanpanya. Pratinjau barang Jade dapat membaca kapabilitas ini tanpa membeli apa pun.

Hanya barang yang saat ini memenuhi syarat dan sudah diteliti oleh pemain yang menempatkan blok yang ditawarkan. Jumlah yang ditampilkan adalah jumlah yang terjangkau dari USDT tersedia pemilik pada harga toko saat ini; semua barang dan antarmuka berbagi dompet yang sama, sehingga jumlah masing-masing tidak dapat dibeli sekaligus. Paket pecahan sen yang tidak dapat dibagi hanya dijual sebagai paket utuh, tanpa pembulatan harga. Penyisipan dan penjualan ditolak. Tidak ada inventaris fisik atau saldo independen yang dapat digandakan.

Permintaan simulasi AE2 tidak melakukan pembelian. Klien barang transaksional lainnya mencadangkan harga yang tepat sebelum ekstraksi sementara; pembatalan normal melepaskannya, dan hanya ekstraksi terkonfirmasi menjadi pembelian. Server membatasi permintaan nyata dan sementara per tick untuk menjaga kinerja. Saat terjadi gangguan, transfer belum dibayar/belum dikirim yang tidak pasti tidak pernah ditebak dari penyimpanan luar: cadangan belum terselesaikan yang tersimpan ditahan untuk diselesaikan operator. Tidak ada mod yang dapat menjamin bahwa mod penyimpanan terpisah secara independen menyimpan barang yang ditransfer setelah crash. Administrator dapat memeriksa cadangan bermasalah dengan `/crypto_economy me_market recovery list` dan menyelesaikan hasil yang terbukti melalui perintah capture/release yang memerlukan konfirmasi.

Hanya pemilik yang dapat memecahkan blok dengan tangan; otomasi menggunakan dompet pemilik tersebut. Blok yang jatuh menampilkan pemilik sebelumnya dalam hijau, seperti antarmuka biasa dan lanjutan; pemain baru yang menempatkannya menjadi pemilik. Blok baru dapat dinonaktifkan secara independen dalam konfigurasi server.

Buat satu Antarmuka Pasar ME menggunakan empat Antarmuka Pasar Lanjutan (sudut), tiga Batang Netherite, satu Bintang Nether (tengah), dan satu Papan Induk Laptop (tengah bawah). Jika batu telah diteliti dan berharga 0,01 USDT, saldo 0,64 USDT menampilkan 64 batu. Setiap barang yang memenuhi syarat mengikuti aturan yang sama.

<RecipesFor id="crypto_economy:me_market_interface" fallbackText="" />

## Bacaan terkait

- [Teliti, beli & jual](shop.md)
- [Kartu konfigurasi](config_card.md)

[Toko & otomasi](category-shop.md)
