---
navigation:
  parent: "category-realty.md"
  title: "Konfigurasi penempatan"
  icon: "minecraft:compass"
  position: 30
---

# Konfigurasi penempatan

<ItemImage id="minecraft:compass" scale="2" />

Gunakan kontrol pratinjau untuk menggeser, memutar, atau mencerminkan skema. Pilih **Pengaturan kecepatan** untuk membandingkan laju penempatan dan harga tenaga kerja pesanan baru. Pesanan lama mempertahankan tarif tersimpan.

| Mode | Blok/dtk | USDT per blok |
| --- | --- | --- |
| Lambat | 4 | 5 |
| Normal | 10 | 15 |
| Cepat | 50 | 35 |
| Sangat cepat | 200 blok/dtk pada 20 TPS, dalam batch | 75 |
| Instan | Dimulai tanpa waktu tunggu sengaja; hingga 750 penempatan per tick server sesuai anggaran waktu batch | 150 |

Gunakan panah penempatan untuk satu blok, atau tahan **Shift** dan klik untuk sepuluh. Ini memindahkan skema, bukan pemain. Batas penempatan masih berlaku.

## Baca pratinjau sebelum membangun

Menutup daftar bahan dari penempatan kembali ke pratinjau penempatan yang sama, bukan peluncur laptop. Gunakan **Kembali** pada layar penempatan untuk meninggalkannya.

| Penghitung | Yang terjadi pada sel itu |
| --- | --- |
| Tempatkan | Blok baru masuk ke dunia. Ini mencakup penggantian. |
| Hapus | Blok lama dibersihkan dan sel tetap kosong. |
| Ganti | Blok lama ditukar dengan blok baru. Sudah termasuk dalam **Tempatkan**; jangan tambahkan lagi. |

Tahan tombol tengah mouse untuk melihat sekeliling dan gunakan tombol gerak serta lompat biasa. Menggerakkan pemain tidak memindahkan skema. Jika Anda telah bergerak dengan cara ini, **Kembali** menutup pratinjau alih-alih membuka kembali laptop. Meninggalkan area pratinjau 500 blok juga menutupnya. Ini tidak memperluas radius pembangunan yang diizinkan.

## Mode penggantian

**Ganti blok** mengubah blok yang ada hanya di tempat skema menempatkan sesuatu. **Ganti sepenuhnya** juga dapat membersihkan sel yang direkam secara eksplisit sebagai udara. Sel yang tidak dicantumkan dalam struktur `.nbt` bukan udara eksplisit. Bahan yang disembunyikan juga tidak diubah menjadi udara. Blok yang diabaikan juga tidak diubah menjadi udara.

Kedua opsi penggantian dapat menghancurkan blok. Baca tinjauan terpisah sebelum mengonfirmasi penggantian penuh. Blok dengan data tersimpan dan posisi terlindungi tetap diperiksa. Kedua opsi mengizinkan penghapusan peti tunggal biasa yang kosong atau tong hanya setelah server memastikan tidak ada barang, tabel jarahan, nama khusus, kunci, atau data tersimpan lainnya. Tempat tidur vanilla tidak ditempati dapat dihapus jika kedua bagiannya termasuk dalam rencana yang dikonfirmasi dan diizinkan server. Meja pesona biasa, suar belum dikonfigurasi, lonceng, dan sensor cahaya juga memenuhi syarat jika tidak memiliki data terlindungi dan tidak digunakan. Peti ganda dan entitas blok lain yang tidak disetujui tetap terlindungi. Pemeriksaan diulang sebelum penghapusan; posisi terlindungi tetap terlindungi.

[Pesan bangunan](realty.md) · [Indeks panduan](index.md)
