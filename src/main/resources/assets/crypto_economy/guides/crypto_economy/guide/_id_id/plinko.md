---
navigation:
  parent: "category-games.md"
  title: "Plinko"
  icon: "minecraft:slime_ball"
  position: 230
---

# Plinko

<ItemImage id="minecraft:slime_ball" scale="2" />

Plinko menyelesaikan jatuhan menggunakan slot bawah tempat cip berakhir. Label slot menunjukkan faktor pembayarannya.

## Jatuhkan cip

1. Tetapkan taruhan virtual, jumlah baris, dan tingkat risiko. Periksa faktor yang ditampilkan di slot bawah untuk pengaturan itu.
2. Mulai jatuhan. Rute cip adalah animasi; slot akhir yang menyelesaikan putaran.
3. Bandingkan hasil yang ditampilkan dengan taruhan dan periksa putaran selesai di Riwayat.

## Baca pembayaran slot

Untuk satu cip, faktor di bawah 1 mengembalikan kurang dari taruhan, 1 mengembalikan jumlah taruhan, dan di atas 1 mengembalikan lebih. Opsi 100 bola meluncurkan satu batch dan membebankan taruhan untuk 99 bola.

Cip individual masih menggunakan interval 200 ms yang ada, dengan hingga 30 cip individual sedang bergerak. Waktu tunggu Perjudian bersama yang dikonfigurasi dimulai hanya setelah cip terakhir dari rangkaian selesai; tidak menginterupsi rangkaian aktif.

## Bacaan terkait

[Cara permainan bekerja](games.md)

[Permainan](category-games.md)
