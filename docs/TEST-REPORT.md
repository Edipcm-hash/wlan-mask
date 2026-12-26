# Test Raporu

**Sürüm:** 1.4.3 · **Tarih:** 2026-12-27

## Özet

| Alan | Sonuç |
|---|---|
| Birim testleri (JVM) | **180 / 180** |
| Cihaz testleri | Pixel 10 Pro XL, Android 17 (SDK 37) — WiFi + Vodafone TR LTE; Android 15 emülatör (arayüz) |
| CI | GitHub Actions `Build & Test` ✅ |

```bash
./gradlew testDebugUnitTest
```

## Birim testleri

| Test sınıfı | Test | Sonuç |
|---|---:|---|
| `ClientHelloSplitterTest` | 8 | ✅ |
| `ColorGameTest` | 16 | ✅ |
| `DnsWireTest` | 15 | ✅ |
| `DomainBlockListTest` | 22 | ✅ |
| `DotMatrixTest` | 19 | ✅ |
| `FmtTest` | 19 | ✅ |
| `PacketTest` | 8 | ✅ |
| `PacketTraceSamplingTest` | 1 | ✅ |
| `PinLockTest` | 16 | ✅ |
| `Socks5UdpRelayTest` | 16 | ✅ |
| `SynAckTest` | 1 | ✅ |
| `TcpRelayDirectionTest` | 5 | ✅ |
| `TerminalFilterTest` | 4 | ✅ |
| `TlsEchTest` | 12 | ✅ |
| `TlsRecordSplitterTest` | 18 | ✅ |
| **Toplam** | **180** | **0 hata** |

`TcpRelayDirectionTest`, "bağlandı ama internet yok" hatasına yol açan TCP yön
regresyonunu; `PacketTest` IPv6 TCP checksum'un tüm adresi kapsamasını; `DnsWireTest`
önbellek yanıtının işlem kimliğini; `DomainBlockListTest` ise `google.com` gibi apex
alan adlarının, zorunlu CDN/altyapıların ve yol kapsamlı kuralların yanlış engelleme
üretmemesini korur. `PacketTraceSamplingTest` veri/ACK izinin 1:16 örneklendiğini,
`TerminalFilterTest` terminal filtrelerinin doğru satırları seçtiğini doğrular.

## Cihaz testleri (Pixel 10 Pro XL / Android 17)

| Kontrol | Sonuç |
|---|---|
| VPN izni, tünel kurulumu, `PROTECTED` durumu | ✅ |
| DoT kanalı (`one.one.one.one:853`) ve şifreli DNS | ✅ |
| 255 taban reklam kuralının yüklenmesi | ✅ |
| Brave ile `example.com` ve `google.com` — WiFi | ✅ |
| Aynı siteler — Vodafone TR LTE | ✅ |
| Bağlantı açıkken WiFi → LTE geçişi | ✅ |
| Uygulama içi TEST: TLS 1.3 (1.1.1.1:443), DNS, SNI bölme | ✅ |
| TEST'in gerçekten tünelden geçmesi (log: `handshake complete 1.1.1.1:443`) | ✅ |
| Hata raporu (LOG) üretimi; tünel içi test `ok=true` | ✅ |
| Bağlantı kesme: `tun0` ve anahtar simgesinin kalkması | ✅ |
| Yeniden bağlanma | ✅ |
| 1.3.1: ~25–35 sn boşta bekleme sonrası ilk DNS sorgusunun DoT'u yeniden bağlayıp cevaplaması | ✅ |
| 1.3.1: `google.com`, `www.youtube.com`, `www.facebook.com` apex çözümü | ✅ |
| 1.3.1: Boşta bekleme sonrası uygulama içi TEST — TLS 1.3, DNS, SNI bölme | ✅ |
| 1.3.1: Vodafone TR LTE üzerinde boşta bekleme sonrası DNS çözümü | ✅ |
| 1.3.1: DoH yedeği (DoT geçici olarak devre dışı bırakılarak) | ✅ |
| 1.4.0: Canlı trafik grafiği (50 örnek / ~20 sn) emülatörde veriyle doldu | ✅ |
| 1.4.0: Animasyonlu bağlantı halkası, yeni TrafficPanel ve ROUTE satırı görsel doğrulandı | ✅ |
| 1.4.0: Terminal ALL/DNS/NET/WARN filtreleri; FOLLOW anahtarı; 1.4.0-debug emülatörde | ✅ |
| 1.4.0: Pixel 10 Pro XL / Android 17'ye kurulum; temiz açılış, trafik paneli, ROUTE satırı | ✅ |
| 1.4.0: ~30 sn boşta bekleme sonrası DNS çözümü ve uygulama içi TEST (TLS 1.3, DNS, SNI) | ✅ |
| 1.4.1: `fonts.gstatic.com`, `cdn.jsdelivr.net`, `cdnjs.cloudflare.com`, `unpkg.com`, `media-amazon.com` çözümü | ✅ |
| 1.4.1: Amazon tam stili ve görselleriyle yüklendi (1.4.0'da stilsiz/bozuktu) | ✅ |
| 1.4.1: LOG'da `blocklist loaded: 255 base rules`; `www.gstatic.com DOT`; normal gezinmede yanlış engelleme yok | ✅ |
| 1.4.1: WiFi'de Google ve Amazon; mobil veride `fonts.gstatic.com` ve `example.com` çözümü | ✅ |
| 1.4.1: 33 bağlantı, 0 başarısız bağlantı; 56 DNS sorgusu; yeni tünelde trafik akışı | ✅ |
| 1.4.2: Yeni Wi-Fi + dikey kılıç logosu ana ekranda, kendini test ekranında ve launcher ikonunda | ✅ |
| 1.4.2: 1.4.1 engelleme düzeltmeleri korunuyor; `blocklist loaded: 255 base rules`, Google/TEST başarılı | ✅ |
| 1.4.3: Easter egg'de Enigmatriz ASCII 01 görseli tam genişlikte açıldı; STAY SAFE sloganı korundu | ✅ |

> Not: 1.4.0 öncesi 195 maddelik ayrıntılı kontrol listesi; tüm birim testleri, yukarıdaki
> cihaz tablosu ve CI ile sadeleştirildi. Ayrıntılı hata ayıklama adımları:
> [`DEBUGGING.md`](DEBUGGING.md).


