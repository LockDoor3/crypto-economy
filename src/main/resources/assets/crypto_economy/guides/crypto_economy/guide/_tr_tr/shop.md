---
navigation:
  parent: "category-shop.md"
  title: "Araştırma, alış ve satış"
  icon: "minecraft:emerald"
  position: 120
---

# Araştırma, alış ve satış

<ItemImage id="minecraft:emerald" scale="2" />

Fiyat bir eşyanın maliyetini gösterir. Araştırma işareti satın alıp alamayacağınızı belirtir. Bunlar ayrı iki kontroldür.

Jade istemcide kuruluysa bir bloğa baktığında adının hemen altında mağaza değeri ve kendi araştırma durumun (yeşil onay veya kırmızı çarpı) görünür. Fiyatı olmayan bloklarda fiyat satırı gösterilmez. İstemci ayarlarından Jade blok fiyatlarını mağaza dışındaki fiyatlardan bağımsız olarak açıp kapatabilirsin.

USDT bakiyesi bir trilyon USDT (10^12) dahil olmak üzere basamak gruplamayla tam gösterilir; yalnızca bu sınırın üzerinde kısaltılır. Bu sadece görüntüleme biçimidir.

## Aramadan satın almaya

1. Eşyayı adı veya kategorisiyle bulun. Birim fiyatına ve araştırma işaretine bakın.
2. Kilitliyse araştırma koşullarını açın. Normal eşyalar tam yığın veya bir eşya ile ek ücret kabul edebilir. Özel donanımların kendi ücreti ve ön koşulu olabilir.
3. Kilit açıldığında miktarı seçin ve ödemeden önce toplamı kontrol edin.

Mağazada alış, araştırma veya satışa başlamadan önce imleçteki eşyayı bir yuvaya bırakın. Eşyaları yuvalar arasında her zamanki gibi taşıyabilirsiniz.

Araştırılmış eşya kartına normal tıklamak imlece değil, **ana envanterinize bir eşya** satın alır. Shift-tıklama, para, yer ve tam fiyatlandırılabilir paketlerle sınırlı olmak üzere bir yığına kadar alır. Kendi miktarınızı seçmek için karta Ctrl-tıklayın; tek eşyanın fiyatı tam sent değilse bunu kullanın.

## Neden bu fiyat?

Tarif fiyatlandırması yalnızca bir üretim başına değil, üretilen her eşya başına malzeme maliyetlerini karşılaştırır. Sabit fiyat veya dünya geçersiz kılması yoksa en ucuz geçerli yol seçilir.

Türetilen birim fiyat bir sentten azsa o çıktı için otomatik satış teklifi veya araştırma gösterilmez. Açık sabit fiyat veya dünya geçersiz kılması yine de teklif tanımlayabilir. Mağaza kategorinizi, sıralamanızı ve yalnızca araştırılmışlar filtrenizi hatırlar.

## Satış kısayollarını karıştırmayın

Elle satış için uygun araştırılmış eşyayı satış yuvasına koyun. Satılabilir envanter yığınına Shift + sol tıklama satış kısayoludur; depoya taşımaz.

**Neler satabilirim?** Elle satış yuvası, hızlı satış ve otomatik satış hasarsız eşya gerektirir. Ekran kartı veya madencilik kasetinin iç dayanıklılığı da tam olmalıdır. Örneğin tam dayanıklı uygun büyülü kılıç, tam olarak kılıcın katalog fiyatına satılır: büyüler ek kazanç sağlamaz. Eşyanın fiyatı olmalı ve özel ad veya depolanmış içerik gibi diğer verileri katalog örneğiyle eşleşmelidir. Araştırma mevcut kuralları kullanır.

## Satış bekliyorsa

Satış sanal USDT bakiye sınırını aşacaksa eşyalar tam ödemenin sığmasını beklemek üzere rezerve kalır; mağaza onları ikinci kez almaz. Doğrulanamayan kesintili satış ise beklemede tutulur. O oyuncunun mağazasında sonraki işlemler bekleyen satışı bekler, diğer oyuncular ve uygulamalar kilitlenmez.

## Araştırmayı sıfırlama

Tek oyunculuda hileleri açık veya sunucuda operatör izni 2 veya üzerindeki oyuncu kendi araştırmasını değiştirebilir. `/crypto_economy shop unlearn minecraft:stone` taşı unutturur; `/crypto_economy shop unlearn *` **sizin** tüm mağaza araştırmanızı temizler. İki komut da eşya satmaz veya iade yapmaz. Diğer oyuncular araştırmalarını korur.

## Mağaza başarımı ve görünürlük

Araştırılmamış filtresi fiyatsız eşyaları da gösterir. JEI'de yer imi yanındaki toplu Gizle işlemi geri alınabilir ve elle gizlenen eşyaları korur. Madencilik kapatılırsa ekran kartları, kasetler, sistemler, sunucu madencileri ve ilgili yükseltmeler mağazadan kaldırılır; araştırma geçmişi korunur. Netherit Mağaza kazanıldığında normal 64'lük yığın araştırması 16 eşya gerektirir; tek eşya ek ücreti dört yerine bir eşya değeridir. Özel araştırma ve alış/satış fiyatları değişmez. Bkz. [Başarımlar](achievements.md).

Kurumuş Ghast Minecraft 26.3'te bilerek fiyatlandırılmaz; tarifi mağaza fiyatını yeniden eklemez.

Uçuş 1, 2 ve 3 olan normal havai fişek roketleri gerçek tarif malzemelerine göre farklı fiyatlara sahiptir; araştırmaları ortaktır. Patlama efektli veya eşleşmeyen özel verili roketler alınıp satılmaz.

Mağazanın onaylanmış işlemlerini görmek için Geçmiş’i aç. Tümü, alımları ve satışları birleştirir; her yön için en fazla 100 grup saklanır. Aynı eşya kimliği ve işlem yönündeki işlemler, ilk işlemden itibaren sabit 60 saniye içinde kesin miktar ve toplam tutarlarla birleştirilir. Ödemeler yine anında yapılır. Eski veya kullanılamayan veriler geçmişi eksik bırakabilir.

## İlgili okumalar

- [Market arayüzleri](market.md)

[Mağaza ve otomasyon](category-shop.md)

