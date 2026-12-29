---
navigation:
  parent: "category-shop.md"
  title: "Market arayüzleri"
  icon: "crypto_economy:market_interface"
  position: 130
item_ids:
  - "crypto_economy:market_interface"
  - "crypto_economy:advanced_market_interface"
  - "crypto_economy:me_market_interface"
---

# Market arayüzleri

İsteğe bağlı Jade kurulduğunda sahipli Market Arayüzü, ME Arayüzü, Temel Madencilik Sistemi, ASIC Madenci veya Sunucu Madencisinin iki yarısından birine bakmak gerçek blok sahibini yeşil gösterir. Bu kişi madencilik ödemesinin alıcısı değildir. Mod Jade olmadan da çalışır.

<Row>
  <ItemImage id="crypto_economy:market_interface" scale="2" />

  <ItemImage id="crypto_economy:advanced_market_interface" scale="2" />

  <ItemImage id="crypto_economy:me_market_interface" scale="2" />
</Row>

Market arayüzü sahibi adına stok alır ve uygun giriş mallarını satar. Örnek ne alınacağını belirtir; örnek kendi başına satış stoku değildir.

**Normal ve gelişmiş market arayüzleri, bir eşyayı ancak blok sahibi mağazada araştırdıktan sonra alıp satabilir. Eşya araştırılmamışsa ne alış ne satış çalışır.**

İkisi de mağazanın satış kurallarını kullanır: yalnızca hasarsız mallar, ekran kartları ve madencilik kasetleri için tam iç dayanıklılık dahil. Uygun büyülü eşya ek ücret değil, temel katalog fiyatı kazandırır. Fiyatsız veya eşleşmeyen özel veri ya da içerikli eşyalar hariç tutulur; alış örnekleri ve araştırma değişmez.

## Blok kime ait?

Arayüzü yerleştiren oyuncu sahibidir. O oyuncunun mağaza araştırmasını kontrol eder, satış bedelini cüzdanına öder ve alışları oradan karşılar. Örneği veya ayarları yalnızca sahibi değiştirebilir. Bloğu kazmaya başlamak sahibinin adını hızlı erişim çubuğu üzerinde gösterir.

Başka oyuncu arayüzünüzü elle veya aletle kazamaz. Sahibi olarak daha hızlı kazmak için kazma kullanın; çıplak el de olur. Gelişmiş arayüz taş sertliğindedir. İşlem bekliyorsa bloğu kırmadan önce bitmesini bekleyin.

Düşen arayüz eşyası önceki sahibini yeşil gösterir. Tekrar yerleştirmek yeni yerleştireni sahip yapar; bu görsel ad eski cüzdanı veya ayarları devretmez.

## Arayüz seçin

| Blok | Giriş / çıkış | Stok hedefi üst sınırı |
| --- | --- | --- |
| Normal | 1 / 1 | 64 |
| Gelişmiş | 9 / 9 | 576 |
| ME | Salt okunur katalog / çıkarma | Güncel satın alınabilir miktar |

## Yeniden stoklamayı ayarlayın

1. İstenen eşyayı örnek yuvasına koyun. Çıkışınıza ve bütçenize uygun stok hedefi belirleyin.
2. Örneği seçtikten veya değiştirdikten sonra Al ayarını kontrol edin. Bloğun USDT harcamasına hazır olduğunuzda açın. Sat ayarı giriş mallarını ayrı kontrol eder.
3. Stok yenileme durursa araştırmayı, bakiyeyi, çıkış boşluğunu ve mevcut stoku hedefle karşılaştırın.

Blok geri yüklenen alış veya satışı cüzdan makbuzuyla uzlaştıramazsa işlemi bekletir. Tahmin ederek ikinci alış vermez veya satış stokunu iade etmez. Yöneticiden bloğu kontrol etmesini isteyin; kırmak kurtarma yöntemi değildir.

## Ayarları tekrarlayın

Yapılandırma kartı örneği, hedefi ve anahtarları kopyalar. Çıkıştaki eşyaları veya cüzdandaki parayı çoğaltmaz.

<RecipesFor id="crypto_economy:market_interface" fallbackText="" />

<RecipesFor id="crypto_economy:advanced_market_interface" fallbackText="" />

## ME Market Arayüzü

Her yeni yerleştirmede alışlar kapalı başlar. Sahibi olarak iki eliniz de boşken bloğa sağ tıklayıp alışları açın veya kapatın. Kapalıyken kullanılabilir stok gösterilmez, yeni alış kabul edilmez. Anahtar yerleştirilmiş blokta saklanır ancak düşen eşya ile sonraki sahibe aktarılmaz. Depolama ağları ve borular genel eşya arayüzüne oyuncu kimliği sağlamaz: açık bloğu ve bağlı ağı yetkisiz erişimden koruyun, çünkü bağlı otomasyon yerleştiren sahibin cüzdanından harcar.

Normal iptal edilen işlem yalnızca arkasından başka kayıt gelmemişse kendi kanıtlanmış son, kesinleşmemiş rezerv kaydını kaldırabilir; alış, geçmiş işlem veya belirsiz rezerv silinmez. Araya başka işlem giren iptaller kalıcı serbest bırakma kayıtlarını korur. Sonda olmayan saklanan 250.000 iptal güvenlik sınırı yeni genel rezervleri duraklatır, AE2'yi veya ilgisiz cüzdan işlemlerini değil; mevcut rezervler hâlâ sonuçlanabilir. Tick başına yazma sınırları sunucu tepkisini korur; doğrudan AE2 istekleri katalogda daha büyük miktar gösterilse bile en fazla tek işlemde temsil edilebilir miktarı çıkarır. Kurtarma gerekiyorsa günlüğü düzenlemek yerine yetkili operatörden kayıtları incelemesini isteyin.

ME Market Arayüzü sanal, yalnızca çıkarma yapılan bir mağaza kataloğudur. Herhangi bir yüzüne AE2 ME Depolama Veriyolu veya başka uyumlu eşya otomasyonu bağlayın. AE2'de ağdaki her sahip sanal kataloğu için bir depolama veriyolu kullanın: birden çok bağlantı aynı kullanılabilir miktarları toplayabilir ancak ortak cüzdanı iki kez harcayamaz. AE2 isteğe bağlıdır; normal NeoForge eşya yeteneği onsuz da vardır. Jade'in eşya önizlemesi alış yapmadan bu yeteneği okuyabilir.

Yalnızca bloğu yerleştiren oyuncunun güncel uygun araştırılmış eşyaları sunulur. Gösterilen miktar güncel mağaza fiyatıyla sahibinin kullanılabilir USDT'sinden alınabilecek adettir; tüm eşyalar ve arayüzler aynı cüzdanı paylaşır, bu ayrı miktarların tamamı aynı anda alınamaz. Bölünemeyen kesirli sent paketleri fiyat yuvarlamadan yalnızca tam paket olarak satılır. Eşya girişi ve satış reddedilir. Çoğaltılacak fiziksel envanter veya bağımsız bakiye yoktur.

AE2'nin simüle sorguları alış yapmaz. Diğer işlemsel eşya istemcileri geçici çıkarma öncesi kesin fiyatı rezerve eder; normal iptal rezervi serbest bırakır ve yalnızca kesinleşen çıkarma alış olur. Sunucu performans için gerçek ve geçici istekleri tick başına sınırlar. Kesintide belirsiz ödenmemiş/teslim edilmemiş aktarım dış depolamadan tahmin edilmez: kalıcı çözülmemiş rezerv operatörün çözmesi için bekletilir. Hiçbir mod ayrı depolama modunun çöküş sonrası aktarılan eşyayı bağımsız kaydettiğini garanti edemez. Yönetici tartışmalı rezervleri `/crypto_economy me_market recovery list` ile inceleyebilir ve kanıtlanmış sonucu onay gerektiren capture/release komutlarıyla çözebilir.

Bloğu elle yalnızca sahibi kırabilir; otomasyon o sahibin cüzdanını kullanır. Düşen blok, normal ve gelişmiş arayüzler gibi önceki sahibini yeşil gösterir; yeni yerleştiren oyuncu sahip olur. Yeni blok sunucu yapılandırmasında bağımsız kapatılabilir.

Dört Gelişmiş Market Arayüzü (köşeler), üç Netherit Külçesi, Nether Yıldızı (merkez) ve Dizüstü Bilgisayar Anakartı (alt orta) ile bir ME Market Arayüzü üretin. Taş araştırılmışsa ve 0,01 USDT tutuyorsa 0,64 USDT bakiye 64 taş gösterir. Her uygun eşya aynı kurala uyar.

<RecipesFor id="crypto_economy:me_market_interface" fallbackText="" />

## İlgili okumalar

- [Araştırma, alış ve satış](shop.md)
- [Yapılandırma kartı](config_card.md)

[Mağaza ve otomasyon](category-shop.md)

