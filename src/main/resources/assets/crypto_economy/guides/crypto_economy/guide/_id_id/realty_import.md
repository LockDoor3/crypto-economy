---
navigation:
  parent: "category-realty.md"
  title: "Impor skema"
  icon: "minecraft:paper"
  position: 10
---

# Impor skema

<ItemImage id="minecraft:paper" scale="2" />

Buka **Properti** di laptop pada pemain tunggal, LAN, atau server khusus yang menjalankan versi mod sama. Pilih **Folder** untuk membuka `schematics/crypto_economy` pada klien Anda. Untuk dunia bersama, hanya geometri blok kanonis yang dibatasi dikirim; server memvalidasi akses, lokasi, dan harga. Transfer jarak jauh dibatasi hingga 32 MiB terkompresi dan 256 MiB terurai, paling banyak 16.777.216 sel setelah alokasi memori (atau batas server/heap yang lebih kecil).

Salin berkas yang telah diekstrak ke folder itu dan pilih **Segarkan**. Berkas yang didukung: `.litematic`, `.schem` (Sponge), `.schematic` (Java MCEdit Alpha lama) dan `.nbt` (struktur Java). Berkas ZIP tidak diimpor.

Katalog menampilkan format yang terdeteksi, dimensi, dan pratinjau. Berkas bernama sama dapat berisi blok berbeda.

Hanya kisi blok yang diimpor. Entitas, tick terjadwal, dan data entitas blok (NBT) tidak disalin. Misalnya, tong yang disimpan bersama barang dalam skema dibangun kosong. Berkas asli tidak dimodifikasi. Beberapa pot bunga dari berkas `.schematic` lama dapat tetap kosong jika tanaman tidak dikenali. Keadaan blok `potted_*` modern mempertahankan tanaman. Keadaan terbatas seperti kepala piston, piston bergerak, batuan dasar, penghalang, dan blok perintah ditiadakan dan tidak menjadi sel pembersihan. Kolom gelembung diimpor sebagai air dan kolom gelembung yang ada cocok dengan sumber air biasa. Rencana baru meniadakan cairan mengalir dan jatuh tanpa menjadikan sel tersebut pekerjaan pembongkaran; struktur didahulukan sebelum sumber cairan, dan tanaman air ditempatkan setelah sumber. Kabel redstone dimulai dengan daya 0. Minecraft menghitung ulang keadaan redstone aktif tanpa mengubah orientasi, jeda, atau mode.

Impor membuang offset penempatan asli. Tengah bawah skema awalnya muncul satu blok di atas laptop; Anda dapat memindahkan atau memutarnya sebelum membangun. Untuk skema multiwilayah, wilayah mempertahankan posisi relatif satu sama lain.

## Cairan, rel, dan penyangga

NBT mentah dan Litematic/NBT terkompresi GZIP didukung. Build ini (26.3) memeriksa DataVersion Litematic terhadap versi Minecraft yang berjalan. Format lain mempertahankan batas dukungannya sendiri; berkas lebih baru tidak otomatis kompatibel.

Air/lava mengalir dan jatuh dikecualikan dari rencana baru, daftar bahan, dan pembersihan. Struktur kering mendahului sumber, lalu tanaman air; kolom gelembung dihitung sebagai air. Blok tambahan dan rel memperhatikan penyangga serta orientasi yang dimaksud; blok tambahan yang benar-benar tidak tertopang dalam pesanan baru dilewati tanpa pemakaian bahan atau tagihan. Lihat [Kesalahan pembangunan](realty_errors.md).

Api biasa dan api jiwa dapat diimpor dan ditempatkan setelah blok penyangga dan cairannya. Teliti pemantik api terlebih dahulu: setiap nyala tepat berharga 0,01 USDT untuk bahan, di samping tenaga kerja penempatan. Daftar bahan menunjukkan ikon pemantik api; alat itu sendiri tidak dihabiskan. Penyangga yang ada dan tidak valid menjeda dengan aman. Api vanilla dapat menyebar atau padam menurut aturan dunia; penyalaan pembangunan tidak secara otomatis membuat portal Nether. Pesanan sebelumnya yang terkonfirmasi mempertahankan daftar blok aslinya.

ID blok tak dikenal dari mod yang tidak terpasang dalam skema yang didukung adalah sel terlindungi: dicantumkan tetapi tidak pernah ditempatkan, ditagih, atau digunakan sebagai target pembersihan, bahkan dalam mode Penuh. Ini tidak memperluas DataVersion yang didukung. Skema tanpa blok yang dapat ditempatkan ditolak, dan ID numerik MCEdit lama yang tak dikenal tidak pernah ditebak. Untuk obor dinding dan blok tambahan serupa, penyangga terencana otomatis ditempatkan terlebih dahulu; jika tidak ada penyangga valid yang ada atau direncanakan, blok tambahan yang mustahil dilewati tanpa biaya atau barang jatuh dan sisa pesanan dilanjutkan.

Untuk pesanan baru, Properti mencatat piston yang benar-benar dipasangnya dan menunda gerakannya hingga pembangunan berakhir atau dibatalkan. Ini memungkinkan sumber air ditempatkan sebelum piston baru dapat mendorong magma atau pasir jiwa ke kolomnya. Piston yang sudah ada atau tidak terkait tidak dinonaktifkan, dan mekanisme yang ditunda diperiksa ulang menggunakan pembaruan daya Minecraft biasa saat chunk di sekitarnya dimuat. Pesanan lama yang diterima mempertahankan rencana dan perilaku aslinya.

[Pesan bangunan](realty.md) · [Indeks panduan](index.md)
