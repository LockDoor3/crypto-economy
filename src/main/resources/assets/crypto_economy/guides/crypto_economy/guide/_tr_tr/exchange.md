---
navigation:
  parent: "category-exchange.md"
  title: "Basit cüzdan: coin al ve sat"
  icon: "minecraft:gold_ingot"
  position: 140
---

# Basit cüzdan: coin al ve sat

<ItemImage id="minecraft:gold_ingot" scale="2" />

USDT bakiyesi 10 septilyon USDT (10^25) altında basamak gruplama ile tam gösterilir; bu eşikte veya üzerinde kısaltılabilir. Yalnızca görüntü biçimidir.

## İlk spot işleminiz

1. Dizüstünü açın ve **Cüzdan**'ı seçin. **Satın al**'a basıp satın alınabilir bir coin seçin. Cüzdandaki coin satırını seçmek bunun yerine grafiğini açar; emir vermez.

2. Harcanacak oyun içi USDT tutarını veya seçili coin'den ne kadar almak istediğinizi girin. Diğer alan güncel fiyatla değişir. İki sayıyı kontrol edip **Satın al**'a basın.

3. Satmak için **Cüzdan → Sat**'a dönüp coin'i seçin. Ne kadar satacağınızı girin ve **Sat**'a basmadan USDT toplamını kontrol edin. Yalnızca serbest bakiye satılabilir. İşlemlerinizi **Geçmiş → Spot**'ta bulun.


## Cüzdanı oku

**Toplam Portföy** oyun içi USDT'yi ve değerlenebilen varlıkları içerir. Fiyat eksikse ilgili varlık fiyat dönene kadar ara toplamın dışında kalır; coin'ler kaybolmamıştır. Toplam her zaman basamak gruplama ile tam gösterilir, kısaltılmış birimle değil. Bir saatlik değişim ayrı sayıdır. Tire uygun karşılaştırma olmadığını belirtir.

Sabitlenen coin'ler cüzdanda ve Al listesinde üstte kalır. Sat, gizli coin sabitlenmiş olsa bile yalnızca serbest bakiyesi pozitif coin'leri gösterir. Grafiğini (gün, hafta, ay veya yıl) incelemek veya sabitlemek için coin'i açın. **Gönder**, satış değil başka oyuncuya transfer açar.


Gelişmiş Bilgi düğmesinin kullandığı aynı coin bilgisi iletişim kutusunu açmak için basit mod grafiğinin başlığındaki coin simgesine veya fiyat metnine tıklayın. Bu işlem alım satım başlatmaz veya sabitlemeyi değiştirmez.

## Görünüm değiştir

Limit emirleri ve vadeli işlemler için **Ayarlar → Gelişmiş görünüm** seçin. İki görünüm de aynı oyun içi cüzdanı ve geçmişi kullanır. Spot alımlarda kaldıraç kullanılmaz.

Arayüz gezinme, grafik dönemleri ve emir denetimlerini hatırlar. Girilen tutarlar ve gönderilmemiş işlemler otomatik sürdürülmez.


## Borsa başarım ödülü

Kazanılmış Netherit Borsa, sahibinin oyuncular arası transferlerinde ücreti kaldırır ve kişisel vadeli işlem sınırını 125×'ten 150×'e çıkarır. Normal transferler %2 ücret kullanır (ilgili varlığın hassasiyetine göre aşağı yuvarlanır); ödül işlem fiyatlarını veya diğer oyuncuların ücretlerini değiştirmez. Bkz. [Başarımlar](achievements.md).

Canlı Kripto sunucuda varsayılan olarak açıktır. Kısa taşıma kesintisi önceden onaylanmış fiyatları en fazla yapılandırılmış tazelik penceresi boyunca tutar (varsayılan 10 saniye, sınır dahil). Sessiz spot çiftleri aynı son işlem kimliği ve fiyatıyla yeni resmî gözlem sayesinde yeniden onaylanabilir. Vadeli işlemler doğrulanmış sağlayıcı anlık görüntüsüyle gerçek son işlem fiyatını korur ve bağımsız, taze bir mark fiyatı yine gerektirir. Özgün işlem zamanı korunur. Başarısız, eskimiş veya çelişkili yanıt onayı yenileyemez. Duraklatılan çiftler ve süresi dolan onaylar emre izin veremez; son kabul edilen veya paketlenmiş referans fiyatlar yalnızca görüntüleme için kalır. Ağı olmayan yeni dünya, canlı veri düzelene kadar paketlenmiş referans fiyatları kullanır. Spot veri akışının iki taze onayından sonra fiyat değişmese bile bekleyen canlı emirler kontrol edilir. Gecikmiş yanıtlar yeni kabul edilen fiyatların üzerine yazamaz. Yönetici sabit fiyatlı normal spot alım/satım için Canlı Kripto'yu açıkça devre dışı bırakabilir; gelişmiş Spot emirleri ve Vadeli işlemler kullanılamaz.

Mod yalnızca desteklenen 20 coin için Spot meta verilerini ister, piyasa yanıtlarını sıkıştırır ve ağ bekleme süresini sınırlar. Taşıma zaman aşımı veya bağlantı sıfırlaması başka bir resmî Binance Spot sunucusuna bir kez geçebilir; sağlayıcı kısıtları, istek sınırları, geçersiz yanıtlar ve iptal edilmiş istekler asla geçiş başlatmaz. Başarılı değişiklikler mevcut oturum için resmî fiyat kaynağını korur.

Geçici donmuş bağlantı sırasında önceden yüklenen mum geçmişi aynı açık cüzdanda görünür kalır. Seçilen coin, piyasa, aralık ve geçmiş kaydırma konumu korunur. Yeni mumlar uydurulmaz; daha fazla geçmiş yükleme bağlantı düzelince sürer. Canlı Kripto'yu açıkça devre dışı bırakmak mevcut sabit fiyat davranışını korur.

## İlgili okumalar

- [Spot: piyasa veya limit emriyle coin alıp sat](exchange_spot.md)
- [Vadeli işlemler: pozisyon aç ve kapat](exchange_futures.md)
- [Portföy: serbest bakiye, rezervler ve pozisyonlar](exchange_portfolio.md)
- [Geçmiş: işlem bul](exchange_history.md)
- [Madencilik ödemeleri](payouts.md)

[Cüzdan rehberi](category-exchange.md)
