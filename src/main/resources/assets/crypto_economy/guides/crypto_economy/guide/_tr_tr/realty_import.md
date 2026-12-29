---
navigation:
  parent: "category-realty.md"
  title: "Şema içe aktarma"
  icon: "minecraft:paper"
  position: 10
---

# Şema içe aktarma

<ItemImage id="minecraft:paper" scale="2" />

Tek oyunculuda, LAN'da veya aynı mod sürümü çalışan özel sunucuda dizüstü bilgisayardan **Emlak**'ı açın. İstemcinizde `schematics/crypto_economy` klasörünü açmak için **Klasör** seçin. Paylaşılan dünyalarda yalnızca sınırlandırılmış standart blok geometrisi gönderilir; sunucu erişiminizi, alanı ve fiyatı doğrular. Uzak aktarımlar sıkıştırılmış 32 MiB ve çözülmüş 256 MiB ile, bellek payı sonrası en fazla 16.777.216 hücreyle (veya daha düşük sunucu/öbek sınırlarıyla) sınırlıdır.

Paketi açılmış dosyayı bu klasöre kopyalayın ve **Yenile** seçin. Desteklenen dosyalar: `.litematic`, `.schem` (Sponge), `.schematic` (eski Java MCEdit Alpha) ve `.nbt` (Java yapı). ZIP dosyası içe aktarılmaz.

Katalog algılanan biçimi, boyutları ve önizlemeyi gösterir. Aynı adlı dosyalar farklı bloklar içerebilir.

Yalnızca blok ızgarası içe aktarılır. Varlıklar, planlı tick'ler ve blok varlığı verileri (NBT) kopyalanmaz. Örneğin şemada eşyalarla saklanan fıçı boş inşa edilir. Özgün dosya değiştirilmez. Eski `.schematic` dosyalarındaki bazı saksılar bitki tanınmazsa boş kalabilir. Modern `potted_*` blok durumu bitkiyi korur. Piston başları, hareketli pistonlar, katman taşı, bariyerler, komut blokları gibi kısıtlı durumlar atlanır ve temizlenecek hücreye dönüşmez. Kabarcık sütunları su olarak içe aktarılır ve mevcut kabarcık sütunları normal su kaynaklarıyla eşleşir. Yeni planlar akan ve düşen sıvıyı hücreleri yıkım işine çevirmeden atlar; yapılar kaynak sıvılardan önce, su bitkileri ise kaynaklardan sonra yerleştirilir. Kızıltaş kablosu güç 0 ile başlar. Minecraft yönü, gecikmeyi veya modu değiştirmeden canlı kızıltaş durumlarını yeniden hesaplar.

İçe aktarma özgün konum ofsetini atar. Şemanın alt merkezi başlangıçta bilgisayarın bir blok üzerinde belirir; inşa öncesi taşıyabilir veya döndürebilirsiniz. Çok bölgeli şemalarda bölgeler birbirine göre konumlarını korur.

## Sıvılar, raylar ve destekler

Ham NBT ve GZIP sıkıştırmalı Litematic/NBT desteklenir. Bu derleme (26.3) Litematic DataVersion'ı çalışan Minecraft sürümüyle karşılaştırır. Diğer biçimler kendi desteklenen sınırlarını korur; daha yeni dosyalar otomatik uyumlu olmaz.

Akan ve düşen su/lav yeni planlardan, malzeme listelerinden ve temizlemeden çıkarılır. Kuru yapı kaynaklardan önce, su bitkileri sonra yerleştirilir; kabarcık sütunları su sayılır. Takılı eşyalar ve raylar desteği ve amaçlanan yönü gözetir; yeni siparişlerde gerçekten desteksiz takılı eşyalar malzeme kullanmadan veya ücret almadan atlanır. Bkz. [İnşaat hataları](realty_errors.md).

Normal ateş ve ruh ateşi içe aktarılıp destek blokları ve sıvılardan sonra yerleştirilebilir. Önce çakmak taşı ve çeliği araştırın: her alev işçilik dışında tam 0,01 USDT malzeme tutar. Malzeme listesi çakmak taşı ve çelik simgesini gösterir; alet tüketilmez. Mevcut geçersiz desteklerde güvenli duraklatılır. Vanilla ateş dünya kurallarına göre yayılabilir veya sönebilir; inşaatta ateş yakmak otomatik Nether portalı oluşturmaz. Önceden onaylanan siparişler özgün blok listesini korur.

Desteklenen şemadaki eksik modlardan bilinmeyen blok kimlikleri korunan hücrelerdir: listelenir ama Tam modda bile yerleştirilmez, ücretlendirilmez ve temizleme hedefi olmaz. Bu, desteklenen DataVersion'ı genişletmez. Yerleştirilebilir blok içermeyen şemalar reddedilir, bilinmeyen eski MCEdit sayısal kimlikleri tahmin edilmez. Duvar meşaleleri ve benzeri takılı eşyaların planlı destekleri otomatik önce yerleştirilir; geçerli destek yok ve planlanmamışsa imkânsız takılı eşya ücret ve eşya düşürmeden atlanır, siparişin kalanı devam eder.

Yeni siparişlerde Emlak gerçekten kurduğu pistonları günlüğe kaydeder ve hareketlerini inşaat bitene veya iptal edilene kadar erteler. Böylece yeni piston magma veya ruh kumunu sütuna itmeden kaynak su yerleştirilebilir. Önceden var olan veya ilgisiz pistonlar kapatılmaz; ertelenmiş mekanizmalar çevre chunk'ları yüklendiğinde normal Minecraft güç güncellemeleriyle yeniden kontrol edilir. Kabul edilmiş eski siparişler özgün planı ve davranışını korur.

[Bina sipariş etme](realty.md) · [Rehber dizini](index.md)

