# Sürüm Notları

## 1.4.3 — 2026-12-27

### Easter egg: Enigmatriz ASCII 01

- Bağlantı halkasına 5 saniye basılı tutunca açılan eski korsan ASCII çizimi
  (çapraz kılıçlar + korsan kafası) kaldırıldı. Yerine kullanıcının sağladığı
  **Enigmatriz ASCII 01** posteri geliyor: pembe/altın tonlarda iki figürlü, renkli ve
  yoğun ASCII kompozisyonu.
- Poster 1200×1200 WebP olarak `drawable-nodpi/easter_egg_ascii.webp` içine eklendi
  (yaklaşık 423 KB); tam genişlikte, `ContentScale.Fit` ile gösteriliyor. Çizim artık bir
  bitmap olduğu için ekran boyutundan bağımsız olarak bozulmuyor.
- Alttaki **STAY SAFE** ve **SEE YOU ON THE OTHER SIDE** dot-matrix sloganları ile
  "TAP ANYWHERE TO RETURN" ipucu korunuyor.
- Eski `PirateArt.kt` ve 12 içerik testi kaldırıldı (artık metin değil poster); suite
  **180 test, 0 hata**.
- Pixel 10 Pro XL / Android 17'de overlay açıldı; görsel tam ve okunur yüklendi.

## 1.4.2 — 2026-12-27

### Yeni logo: Wi-Fi sinyalinin içinden dikey kılıç

- `GlyphLogo` baştan çizildi: artık yarım Wi-Fi + yandan hançer değil, **üç yaylı tam Wi-Fi
  fanı** ve tam ortasından dikey geçen **sivri uçlu bir kılıç** var.
- Kılıç aşağı bakar: beyaz çelik bıçak, kırmızı yatay koruma (guard), beyaz kabza ve kırmızı
  topuz. Wi-Fi yayları bıçağın iki yanında simetrik iki parçaya ayrılır; bıçakla yaylar
  arasında temiz bir boşluk kalır. Dış yay kırmızı, iç iki yay beyazdır.
- Launcher ikonları aynı işarete geçti: `ic_launcher_foreground.xml` (renkli adaptif ikon) ve
  `ic_launcher_monochrome.xml` (temalı monokrom ikon) yeni geometriyle yeniden üretildi.
- README kapak görseli, ana ekran ve kendini test ekran görüntüleri yeni logoyla yenilendi.
- Birim testleri etkilenmedi: **192 test, 0 hata**. Logo hem ana ekranda hem launcher
  ikonunda Pixel 10 Pro XL / Android 17'de görsel doğrulandı.

## 1.4.1 — 2026-12-26

### Reklam listesi aşırı engelleme acil düzeltmesi

1.4.0'da WiFi ve mobil veride bazı sitelerin bozuk/eksik açılmasının, bazı uygulamaların
bağlanamamasının nedeni reklam listesindeki aşırı geniş DNS kurallarıydı. Varsayılan liste
reklam ve izleyici alan adlarının yanında sitelerin çalışmak için ihtiyaç duyduğu
altyapıları da engelliyordu:

- `fonts.googleapis.com`, `fonts.gstatic.com`, `ajax.googleapis.com`
- `cdn.jsdelivr.net`, `cdnjs.cloudflare.com`, `unpkg.com`, `cdn.shopify.com`
- `media-amazon.com` (Amazon ürün görselleri), `gravatar.com`, `t.co` (X bağlantıları)
- `connect.facebook.net`, `graph.facebook.com` (Facebook ile giriş SDK'sı)
- yorum, destek sohbeti, değerlendirme, e-posta gönderimi ve push bildirim servisleri

Ayrıca **yol kapsamlı kurallar** (`cdn.jsdelivr.net/npm/sweetalert2`, `facebook.com/tr`)
`normalize()` sırasında alan adına kırpılıp tüm CDN'i engelleyen kurala dönüşüyordu.

Düzeltmeler:

- `base.txt` 328 kuraldan 255 güvenli kurala indirildi: reklam/izleyici ağları kalıyor;
  zorunlu font/CDN/görsel/giriş/yorum/chat/e-posta/push altyapıları ve yinelenen satırlar
  temizlendi. Agresif PARANOID listesi isteyen kullanıcılar için korunuyor.
- `DomainBlockList.normalize()` artık `/`, `?` veya `#` içeren yol kapsamlı kuralları
  reddediyor; dar bir kural tüm alan adına genişletilmiyor.
- `DEFAULT_ESSENTIAL_HOSTS` koruması eklendi: bu altyapılar gelecekte listeye yanlışlıkla
  girse bile engellenemiyor; üst alan adı kuralı bile onları bloklayamıyor.
- `DomainBlockListTest` 19 → 22 test: yol kuralları, zorunlu altyapı koruması, gerçek
  `base.txt` içinden reklamların hâlâ engellendiği ve fonksiyonel servislerin engellenmediği
  doğrulanıyor. Toplam **192 birim testi, 0 hata**.

### Doğrulama (Pixel 10 Pro XL / Android 17)

- 1.4.1 WiFi'de kuruldu ve bağlandı; `fonts.gstatic.com` dahil tüm CDN'ler `DOT` ile
  çözüldü (`BLOCKED` kaydı kalmadı); LOG: `blocklist loaded: 255 base rules`.
- Amazon sayfası önce (1.4.0) stilsiz ve kırık görsellerle geliyordu; 1.4.1'de tam stili,
  ürün görselleri ve menüleriyle açıldı. Google da tam yüklendi.
- WiFi ve mobil veri (Vodafone TR LTE) üzerinde ayrı ayrı bağlantı, DNS ve gezinme test
  edildi; WiFi↔LTE geçişinde VPN tüneli çalışmaya devam etti.

## 1.4.0 — 2026-12-26

Arayüz, performans ve günlük kullanım odaklı büyük güncelleme.

### Arayüz

- **Canlı trafik grafiği**: ana ekrandaki eski üç ayrı hız kartı, tek bir `TRAFFIC`
  paneline dönüştü. İndirme (yeşil alan) ve yükleme (ince çizgi) hızları son 50 örneği
  (~20 sn) kapsayan bir grafikte canlı akar; tepe hız ve engellenen sayaç aynı panelde.
- **Animasyonlu bağlantı halkası**: bağlıyken noktaların üzerinde dolaşan bir "kuyruklu yıldız"
  efekti, bağlanırken daha hızlı hareket; basıldığında hafif küçülme animasyonu. Animasyon
  yalnızca bağlı/bağlanıyor halinde çalışır; erişilebilirlik için içerik açıklaması eklendi.
- **SHIELD paneline ROUTE satırı**: aktif yol `DIRECT · SNI · CLOUDFLARE` gibi görünür.
- **Terminal filtreleri**: `ALL`, `DNS`, `NET`, `WARN` çipleri; istediğiniz an otomatik
  kaydırmayı durdurup açmak için `FOLLOW` anahtarı. Filtreler saf fonksiyonla test edilir.

### Performans ve pil

- **Paket izi örnekleme**: tüneldeki veri/ACK paketleri artık 1:16 örnekleniyor; SYN/FIN/RST
  ve DNS kayıtları tam. Her pakette yapılan adres biçimleme + kilit maliyeti yüksek hızlı
  akışlarda ciddi biçimde azaldı. LOG raporu bunu açıkça yazıyor.
- **Arka planda UI yoklaması duraklıyor**: activity görünmezken istatistik/günlük/ağ döngüsü
  ağır iş yapmıyor; öne gelince 400 ms canlı akış yeniden başlıyor. Bağlantı kesilince
  hız geçmişi sıfırlanıyor, geri dönüşte sahte hız sıçraması engelleniyor.
- **Bildirim tekilleştirme**: VPN bildirimi yalnızca metin değişince yeniden çiziliyor.
- **Sınırlı DNS önbelleği**: en fazla 1024 kayıt; süresi dolanlar ve taşanlar temizleniyor.
- **Bağlantı halkası animasyonu** yalnızca gereken durumlarda çalışıyor.

### Test

- **189 birim testi, 0 hata** (+5: `TerminalFilterTest` 4, `PacketTraceSamplingTest` 1).
- Android 15 emülatöründe yeni trafik paneli/grafiği, animasyonlu halka, ROUTE satırı,
  terminal filtreleri ve 1.4.0 sürüm etiketi görsel doğrulandı.
- Pixel 10 Pro XL / Android 17'ye 1.4.0 kuruldu: ~30 sn boşta bekleme sonrası DNS çözümü ve
  uygulama içi TEST (TLS 1.3 + DNS + SNI bölme) geçti; trafik paneli canlı veriyle doldu.

## 1.3.1 — 2026-12-18

"Bağlantı kurulduktan ~20 saniye sonra internet gidiyor" geri bildirimi üzerine yapılan
DNS kararlılık düzeltmesi.

### Kök nedenler ve düzeltmeler

- **Boşta kalan DoT bağlantısı**: Cloudflare DoT bağlantısını kısa süre boşta kalınca kapatıyor;
  uygulama ölü soketi kullanmaya devam ediyor, sonraki DNS sorgusu başarısız oluyordu.
  Artık sorgu başarısız olunca soket kapatılıp **hemen yeniden bağlanılıyor** ve ilk sorgu
  DoT üzerinden cevaplanıyor. 30+ saniye boşta bekledikten sonra tarayıcı/uygulamalar çalışıyor.
- **Reklam listesi büyük alan adlarını engelliyordu**: `google.com`, `youtube.com`,
  `facebook.com`, `whatsapp.com` gibi 19 yaygın alan adı, "apex korumalı" listesindeydi ama
  `isBlocked()` bunları tam eşleşmede engelli sayıyordu. Bu yüzden apex alan adlarını kullanan
  uygulamalar/siteler açılmıyordu. Liste artık yalnızca alt alan adı kurallarının bu
  apex'lere bulaşmasını engelliyor; `adservice.google.com` gibi gerçek reklam alan adları
  engellenmeye devam ediyor.
- **DNS önbelleği işlem kimliği**: Önbellekten dönen yanıt, eski sorgunun transaction ID'sini
  taşıyordu; sistem çözümleyicisi bu yanıtı bazen reddedip "DNS no answer" veriyordu.
  Önbellek isabetlerinde ID artık gelen sorguya göre yazılıyor.
- **DoH yedeği**: OkHttp soket factory'si `VpnService.protect()` başarısız olunca DoH hiç
  çalışmıyordu. DoH istemcisi artık sabit sağlayıcı IP'leriyle tünelin kendi TCP yığını
  üzerinden çalışıyor; DoT erişilemezse devreye girebiliyor.
- **DoT yedeği**: DoH başarısız olduğunda düz UDP yedeği her denemede yeni, korumalı bir
  `DatagramSocket` kullanıyor (eşzamanlı sorgular arasında tampon karışması yok).
- DNS günlüğü artık `DOT` ile `DOH` ayrımını doğru gösteriyor.
- Test: yanlış kırılgan `TlsRecordSplitterTest` iddiası (rastgele son parçanın 64 bayttan
  küçük olabilmesi) düzeltildi.

### Doğrulama

- **184 birim testi, 0 hata** (`DnsWireTest` +1 işlem kimliği testi, `DomainBlockListTest` +1
  apex testi).
- Pixel 10 Pro XL / Android 17:
  - Bağlantıdan ~15 sn sonra DoT'un boşta kapanması logda görüldü (`DoT query failed`) ve
    aynı sorgu yeniden bağlanmayla cevaplandı.
  - Soğuk bekleme sonrası `google.com`, `example.com`, `www.youtube.com`,
    `www.facebook.com` çözüldü; uygulama içi TEST: TLS 1.3 + DNS + SNI bölme geçti.
  - WiFi ve Vodafone TR LTE üzerinde aynı senaryo doğrulandı.
  - DoH yedeği, DoT geçici olarak devre dışı bırakılarak ayrıca test edildi.

## 1.3.0 — 2026-12-18

Gerçek cihazda (Pixel 10 Pro XL, Android 17, Vodafone TR hücresel + WiFi) bulunan
"PROTECTED görünüyor ama internet yok" hatasının kök nedenleri giderildi.

### Kritik düzeltmeler

- **TCP yön hatası**: Sunucudan istemciye giden tüm sentetik segmentlerde (SYN-ACK, ACK,
  RST, FIN, yeniden gönderim) IP kaynak/hedef adresleri ters yazılıyordu
  (`10.7.0.5:443 → 10.7.0.2:port`). Çekirdek bu paketleri kabul etmiyordu; sonuç:
  DNS çalışıyor, tünel "bağlı" görünüyor, hiçbir TCP bağlantısı kurulmuyordu.
  Düzeltildi ve `TcpRelayDirectionTest` ile kilitlendi.
- **İstemci verisinin yankılanması**: Tünele giren uygulama verisi sunucu verisi gibi
  istemciye geri gönderiliyordu; yön ve akış kontrolü ayrıldı, veri yalnızca üst akış
  soketine gidiyor.
- **tun fd'sinin erken kapanması**: Tünel, servisin fd'sini kopyalayıp ayrı bir sahip
  olarak tutuyordu; GC kopyayı kapatınca okuyucu düşüyor, VPN simgesi kalıyor ve trafik
  boşluğa gidiyordu. Tünel artık yalnızca VpnService'in fd'sini kullanır. Okuyucu yine de
  ölürse servis VPN'i otomatik kapatır (sessiz "bağlı ama ölü" durumu kalmaz).
- **IPv6 TCP checksum**: pseudo-header 16 baytlık adresin yalnızca ilk 4 baytını
  kullanıyordu; tüm adres kapsanacak şekilde düzeltildi.
- **SOCKS5**: uzak DNS için hedef adı gereksiz yere yerel olarak çözülüyordu; artık ad
  doğrudan proxy'ye gidiyor.

### Kendi kendine test ve ağ

- Uygulama artık VPN'in dışında değil; iç soketler (DoT, DoH, UDP, üst akış TCP) tek tek
  `protect()` ediliyor. Böylece **TEST düğmesi gerçekten tünelden geçiyor** (önceden
  Wi-Fi'yi test edip yanlış "başarılı" diyordu).
- DoT sunucu IP'sine bağlanıp SNI ve sertifika doğrulamasını sağlayıcı adıyla yapar.
- DoH sağlayıcı adları için sabit önyükleme IP'leri; özel DoH adı için alttaki ağdan
  çözümleme. OkHttp soketleri `protect()` edilir.
- Bağlantı kurulunca ISP/IP paneli otomatik yenilenir; bağlıyken bu sorgu tünelin çıkış
  ISP'sini gösterir.

### Doğrulama

- 182 birim testi, 0 hata (`TcpRelayDirectionTest` + IPv6 checksum testleri dahil).
- Pixel 10 Pro XL / Android 17:
  - WiFi ve Vodafone TR hücresel veride tarayıcı `example.com` ve `google.com` yükledi.
  - WiFi kapanıp hücresel açıldığında tünel bağlantısı korundu.
  - TEST: TLS 1.3, DNS, SNI bölme — tünel üzerinden doğrulandı (loglarda tünel akışı görüldü).
  - Bağlantı kes: VPN arayüzü kalktı, anahtar simgesi kayboldu.
  - LOG: rapor + kendi kendine test tünel içinden üretildi.

### Dokümantasyon

- README (TR/EN) sadeleştirildi; **Mono-Grid** arayüz adı, yeni banner ve gerçek cihaz ekran görüntüleri eklendi.
- `docs/` altındaki eski adlandırmalar güncellendi; test raporu sadeleştirildi.

## 1.2.0 — 2026-12-13

Cihaz uyumluluğu ve hata raporlama odaklı sürüm.

### Düzeltmeler

- **Edge-to-edge (Android 15/Pixel)**: Üst çubuk artık durum çubuğunun altına taşmıyor.
  Tüm ekranlar `statusBarsPadding` + `navigationBarsPadding` uyguluyor; "Bağlan", "SET",
  "LOG" düğmeleri her cihazda dokunulabilir.
- **Bağlantı kes** artık gerçekten kesiyor: servis `ACTION_STOP` alır, 2 saniye içinde VPN
  arayüzü hâlâ ayaktaysa tekrar durdurma gönderilir; durum anında `DISCONNECTED` olur.
- **Pixel/OEM çekirdekleri**: `tun` adresi ve DNS köprüsü için açık host rotaları eklendi;
  sentezlenen yanıtların çekirdek tarafından teslim edilmesi iyileştirildi.

### Yeni

- **Hata raporu sistemi (LOG)**: cihaz/Android/kernel bilgisi, VPN ve ağ durumu, çekirdek
  anahtarları (`accept_local`, `rp_filter`), ayarlar, DNS günlüğü, son 120 paketin izi ve
  tünel içi kendi kendine test — tek ekranda. **COPY**, **SHARE** ve **GITHUB** (ön doldurulmuş
  issue) düğmeleri.
- **Paket izi**: tüneldeki son 120 paket (yön, protokol, adres, TCP bayrakları, seq/ack).
- **"CONNECTED, NO TRAFFIC" uyarısı**: 20 saniye boyunca veri akmazsa ana ekranda çıkar ve
  doğrudan rapora götürür.
- **DNS-ONLY SAFE MODE**: yalnızca DNS tünele girer; internet normal ağdan akar. Cihazda
  "PROTECTED ama hiçbir şey açılmıyor" durumunda cihazı çevrimdışı bırakmadan çalışan
  güvenli mod. Reklam engelleme + şifreli DNS korunur.

### Doğrulama

- 176 birim testi, 0 hata.
- Arayüz ve yeni LOG ekranı emülatörde doğrulandı.

## 1.1.0 — 2026-12-13

Üç büyük eksik kapatıldı: UDP/QUIC taşıma, ECH/TLS 1.3 kayıt bölme ve istatistiksel trafik
maskeleme. 176 birim testi, 195 maddelik cihaz kontrol listesi.

### Yeni

- **SOCKS5 UDP ASSOCIATE**: RFC 1928 §7. QUIC/HTTP3, WebRTC ve torrent DHT artık SOCKS5
  profili üzerinden taşınıyor; hostname hedefler proxy'de çözülür, yerel DNS sızıntısı yok.
- **Doğrudan UDP**: akış başına korumalı `DatagramSocket`; QUIC/WebRTC doğrudan modda da
  çalışır. 120 sn boşta kalma temizliği, 64 akış sınırı.
- **ECH algılama**: ClientHello'daki `0xFE0D` uzantısı algılanır, terminalde bağlantı
  başına `ECH` / `no-ECH` raporlanır.
- **TLS 1.3 kayıt bölme**: ClientHello sonrası şifreli kayıtlar ayrı TCP segmentlerine bölünür.
- **Trafik maskeleme**: segment boyutu ve segmentler arası gecikme rastgeleleştirilir
  (LIGHT / AGGRESSIVE); istatistiksel DPI parmak izine karşı.
- **Yeni ayarlar**: `CARRY UDP (QUIC / WEBRTC)`, `SPLIT TLS 1.3 RECORDS`, `TRAFFIC MASKING`.
- **Testler**: +46 test (TLS kayıt bölme 18, ECH 12, SOCKS5 UDP çerçeveleme 16).
- **README**: TR/EN, rozetler, yeni ekran görüntüleri, GitHub release akışı.

## 1.0.0 — 2026-12-13

**W-Lan//Mask** olarak ilk kararlı sürüm. Sunucusuz, tamamen cihaz üzerinde çalışan DPI
atlatma tüneli; Mono-Grid arayüzüyle yeniden tasarlandı.

### Yeni

- **Yeni kimlik**: W-Lan//Mask adı, yarım Wi-Fi + yarım hançer logosu, dot-matrix tipografi,
  saf siyah zemin ve tek kırmızı aksan. Gereksiz tüm yazılar kaldırıldı.
- **Agresif reklam engelleme**: 328 gömülü kural (base) + PARANOID modunda mobil telemetri,
  atıf SDK'sı ve C2 alan adları. Engellenen sorgular cihazdan çıkmadan `NXDOMAIN` döner.
- **Torrent optimizasyonu**: 1 MiB soket tamponları, TCP batching, keep-alive, büyük akış
  penceresi.
- **Canlı terminal**: renk kodlu, otomatik kayan `>_ TERMINAL` ekranı.
- **Ağ bilgisi**: ISS, genel IP, konum, ASN ve canlı hız göstergeleri.
- **PIN kilidi**: PBKDF2-HMAC-SHA256 (120k iterasyon), 4–8 hane, ayarlardan kurulum.
- **Cihaz bilgisi**: marka + model, Android sürümü, ABI.
- **Easter egg**: bağlan halkasına 5 sn basılı tutunca ASCII korsan kafası, çapraz kılıçlar
  ve `STAY SAFE`.
- **PLAY WITH ME**: hedef rengi yakalama oyunu; her turda hızlanır, grid büyür.
- **Hızlı ayar kutucuğu**, açılışta başlatma, uygulama bazlı yönlendirme, kill switch.
- **130 birim testi**, 100 maddelik test raporu, TR/EN README ve ekran görüntüleri.

### Altyapı

- Paket `io.wlanmask.app`, sürüm 1.0.0 (versionCode 10).
- Gradle 8.14.3 + AGP 8.13.0 + Kotlin 2.1.0 + Compose BOM 2024.12.01.
- `minSdk 26`, `targetSdk 36`, R8 küçültme, imzalı sürüm APK.
- GitHub Actions: test + debug/release derlemesi.

### Bilinen sınırlar

- UDP (DNS dışında) taşınmaz; QUIC kullanan uygulamalar TCP'ye düşer.
- IPv6 çıkışı yoktur; akışlar IPv4'e eşlenir.
- Bazı çekirdeklerde `accept_local=0` nedeniyle yerel kaynaklı yanıtlar düşebilir
  (bkz. `docs/DEBUGGING.md`).
