# Sürüm Notları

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
- **ECH algılama ve enjeksiyon**: ClientHello'daki `0xFE0D` uzantısı algılanır, terminalde
  bağlantı başına `ECH` / `no-ECH` raporlanır; geçerli ECHConfigList ile dış ECH uzantısı
  enjekte edilir (handshake + kayıt uzunlukları yeniden hesaplanır).
- **TLS 1.3 kayıt bölme**: ClientHello sonrası şifreli kayıtlar ayrı TCP segmentlerine bölünür.
- **Trafik maskeleme**: segment boyutu ve segmentler arası gecikme rastgeleleştirilir
  (LIGHT / AGGRESSIVE); istatistiksel DPI parmak izine karşı.
- **Yeni ayarlar**: `CARRY UDP (QUIC / WEBRTC)`, `SPLIT TLS 1.3 RECORDS`, `TRAFFIC MASKING`.
- **Testler**: +46 test (TLS kayıt bölme 18, ECH 12, SOCKS5 UDP çerçeveleme 16).
- **README**: TR/EN, rozetler, yeni ekran görüntüleri, GitHub release akışı.

## 1.0.0 — 2026-12-13

**W-Lan//Mask** olarak ilk kararlı sürüm. Sunucusuz, tamamen cihaz üzerinde çalışan DPI
atlatma tüneli; Nothing OS estetiğiyle yeniden tasarlandı.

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


