# Test Raporu

**Sürüm:** 1.3.1 · **Tarih:** 2026-12-18

## Özet

| Alan | Sonuç |
|---|---|
| Birim testleri (JVM) | **184 / 184** |
| Cihaz testleri | Pixel 10 Pro XL, Android 17 (SDK 37) — WiFi + Vodafone TR LTE |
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
| `DomainBlockListTest` | 19 | ✅ |
| `DotMatrixTest` | 19 | ✅ |
| `FmtTest` | 19 | ✅ |
| `PacketTest` | 8 | ✅ |
| `PinLockTest` | 16 | ✅ |
| `PirateArtTest` | 12 | ✅ |
| `Socks5UdpRelayTest` | 16 | ✅ |
| `SynAckTest` | 1 | ✅ |
| `TcpRelayDirectionTest` | 5 | ✅ |
| `TlsEchTest` | 12 | ✅ |
| `TlsRecordSplitterTest` | 18 | ✅ |
| **Toplam** | **184** | **0 hata** |

`TcpRelayDirectionTest`, "bağlandı ama internet yok" hatasına yol açan TCP yön
regresyonunu; `PacketTest` IPv6 TCP checksum'un tüm adresi kapsamasını; `DnsWireTest`
önbellek yanıtının işlem kimliğini; `DomainBlockListTest` ise `google.com` gibi apex
alan adlarının engellenmemesini korur.

## Cihaz testleri (Pixel 10 Pro XL / Android 17)

| Kontrol | Sonuç |
|---|---|
| VPN izni, tünel kurulumu, `PROTECTED` durumu | ✅ |
| DoT kanalı (`one.one.one.one:853`) ve şifreli DNS | ✅ |
| 328 taban reklam kuralının yüklenmesi | ✅ |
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

> Not: 1.3.1 öncesi 195 maddelik ayrıntılı kontrol listesi; tüm birim testleri, yukarıdaki
> cihaz tablosu ve CI ile sadeleştirildi. Ayrıntılı hata ayıklama adımları:
> [`DEBUGGING.md`](DEBUGGING.md).


