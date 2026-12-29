---
navigation:
  parent: "category-shop.md"
  title: "Teliti, beli & jual"
  icon: "minecraft:emerald"
  position: 120
---

# Teliti, beli & jual

<ItemImage id="minecraft:emerald" scale="2" />

Harga menunjukkan biaya satu barang. Tanda penelitian menunjukkan apakah Anda dapat membelinya. Keduanya adalah pemeriksaan terpisah.

Jika Jade terpasang di klien, saat melihat blok, harga toko dan status riset milikmu (centang hijau atau silang merah) akan muncul tepat di bawah namanya. Blok tanpa harga tidak menampilkan baris harga. Di pengaturan klien, harga blok di Jade dapat diaktifkan atau dinonaktifkan secara terpisah dari harga di luar toko.

Saldo USDT ditampilkan penuh dengan pengelompokan digit hingga satu triliun USDT (10^12) termasuk batas; disingkat hanya di atas ambang itu. Ini hanya format tampilan.

## Dari pencarian ke pembelian

1. Cari barang berdasarkan nama atau kategori. Periksa harga satuan dan tanda penelitian.
2. Jika terkunci, buka syarat penelitian. Barang biasa dapat menerima satu tumpuk penuh atau satu barang plus biaya. Peralatan khusus dapat memiliki biaya dan prasyarat tersendiri.
3. Setelah dibuka, pilih jumlah dan periksa total sebelum membayar.

Letakkan apa pun pada kursor ke dalam slot sebelum memulai pembelian, penelitian, atau penjualan toko. Anda masih dapat memindahkan barang antar-slot seperti biasa.

Klik biasa pada kartu barang yang diteliti membeli **satu barang ke inventaris utama**, bukan ke kursor. Shift-klik membeli hingga satu tumpuk, dibatasi dana, ruang, dan paket berharga utuh. Untuk memilih jumlah, Ctrl-klik kartu; gunakan saat satu barang tidak dapat dihargai dalam sen utuh.

## Mengapa harga ini?

Penentuan harga resep membandingkan biaya bahan per barang yang dihasilkan, bukan hanya per perakitan. Jalur valid termurah menang kecuali harga tetap atau penggantian harga dunia berlaku.

Jika harga satuan turunan di bawah satu sen, tidak ada penawaran atau penelitian otomatis yang dicantumkan untuk hasil tersebut. Harga tetap eksplisit atau penggantian harga dunia masih dapat menetapkan penawaran. Toko mengingat kategori, pengurutan, dan filter hanya yang diteliti.

## Jual tanpa tertukar pintasan

Tempatkan barang yang sudah diteliti dan memenuhi syarat di slot penjualan untuk penjualan manual. Shift + klik kiri pada tumpukan inventaris yang dapat dijual adalah pintasan penjualan, bukan cara memindahkannya ke penyimpanan.

**Apa yang bisa saya jual?** Slot penjualan manual, penjualan cepat, dan penjualan otomatis semuanya memerlukan barang tidak rusak. GPU atau kaset penambangan juga harus memiliki daya tahan internal penuh. Misalnya, pedang berpesona yang memenuhi syarat dengan daya tahan penuh dijual tepat pada harga katalog pedang: pesona tidak menambah bonus. Barang harus sudah memiliki harga, dan data lain seperti nama khusus atau isi tersimpan harus tetap cocok dengan sampel katalog. Penelitian menggunakan aturan yang sudah ada.

## Jika penjualan menunggu

Jika penjualan akan melampaui batas saldo USDT virtual, barang tetap dicadangkan hingga pembayaran penuh muat; toko tidak mengambilnya untuk kedua kali. Penjualan terputus yang tidak dapat diverifikasi tetap ditahan. Perdagangan berikutnya di toko pemain itu menunggu penjualan tertunda; pemain dan aplikasi lain tidak terkunci.

## Mengatur ulang penelitian

Pemain dengan cheat aktif dalam pemain tunggal atau izin operator tingkat 2 atau lebih tinggi pada server dapat mengubah penelitian sendiri. `/crypto_economy shop unlearn minecraft:stone` melupakan batu; `/crypto_economy shop unlearn *` menghapus semua penelitian toko **Anda**. Kedua perintah tidak menjual barang atau mengembalikan dana. Pemain lain mempertahankan penelitiannya.


## Pencapaian dan visibilitas toko

Filter Belum diteliti juga menampilkan barang tanpa harga. Di JEI, Sembunyikan massal di samping Tandai dapat diurungkan dan mempertahankan barang yang disembunyikan manual. Menonaktifkan Penambangan menghapus GPU, kaset, rig, server penambangan, dan peningkatan terkait dari toko; riwayat penelitian tetap ada. Dengan Netherite Toko yang diperoleh, penelitian biasa tumpukan 64 memerlukan 16 barang dan biaya tambahan untuk barang tunggal satu, bukan empat ekuivalen barang. Penelitian khusus dan harga beli/jual tidak berubah. Lihat [Pencapaian](achievements.md).

Ghast Kering sengaja tidak memiliki harga dalam Minecraft 26.3; resepnya tidak menambahkan kembali harga toko.

Roket kembang api biasa dengan durasi terbang 1, 2, dan 3 memiliki harga terpisah berdasarkan bahan resep aktual; penelitiannya digunakan bersama. Roket dengan efek ledakan atau data khusus yang tidak cocok tidak diperdagangkan.

Buka Riwayat untuk melihat transaksi toko yang telah dikonfirmasi. Semua menggabungkan pembelian dan penjualan; setiap arah menyimpan hingga 100 kelompok. Transaksi dengan ID barang dan arah yang sama dalam periode tetap 60 detik sejak transaksi pertama digabungkan dengan jumlah barang dan total pembayaran yang tepat. Pembayaran tetap diselesaikan segera. Data lama atau tidak tersedia dapat menyebabkan riwayat tidak lengkap.

## Bacaan terkait

- [Antarmuka pasar](market.md)

[Toko & otomasi](category-shop.md)
