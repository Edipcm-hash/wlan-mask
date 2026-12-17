# W-Lan//Mask

**Açık kaynak · tamamen ücretsiz · cihaz üzerinde çalışan DPI atlatma, reklam engelleme ve gizlilik tüneli**

[![Build](https://github.com/Edipcm-hash/wlan-mask/actions/workflows/android.yml/badge.svg)](https://github.com/Edipcm-hash/wlan-mask/actions/workflows/android.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC97)](https://developer.android.com)
[![Tests](https://img.shields.io/badge/tests-182%20passing-3DDC97)](#test)
[![No telemetry](https://img.shields.io/badge/telemetry-none-D71921)](#gizlilik)

Android 8.0+ · root yok · telemetri yok · GPL-3.0-or-later

W-Lan//Mask, derin paket incelemesini (DPI) ve SNI tabanlı filtreleri **sunucu gerektirmeden**
atlatmak için tasarlanmış bir Android VPN uygulamasıdır. Trafiği kullanıcı alanında sonlandırır,
TLS ClientHello paketlerini yeniden parçalar, DNS'i şifreli çözer, reklamları ve izleyicileri
cihazda engeller.

**Nothing OS estetiği:** saf siyah zemin, dot-matrix tipografi, tek kırmızı aksan, gereksiz hiçbir
yazı yok.

> İndir: [Son sürüm APK](https://github.com/Edipcm-hash/wlan-mask/releases/latest) ·
> English: [README.en.md](README.en.md)

---

## Özellikler

| Alan | Ne yapar |
|---|---|
| **SNI bölme** | TLS ClientHello'yu hostname'in içinden küçük TCP segmentlerine böler. |
| **4 strateji** | `SNI`, `RECORD`, `FIXED`, `RANDOM` + ayarlanabilir gecikme ve ek SNI maskeleme. |
| **Şifreli DNS** | DoT birincil, DoH yedek, TTL önbelleği, AAAA filtreleme, IPv6→IPv4 eşleme. |
| **Agresif reklam engelleme** | 300+ gömülü kural + PARANOID modunda mobil telemetri/atıf SDK'ları. DNS katmanında, cihazda. |
| **Torrent optimizasyonu** | 1 MiB soket tamponları, TCP batching, keep-alive; büyük akışlar için pencere ayarı. |
| **UDP / QUIC / WebRTC** | Doğrudan modda akış başına UDP soketi; SOCKS5 profilinde **SOCKS5 UDP ASSOCIATE** ile QUIC, WebRTC ve DHT taşınır. |
| **ECH ayrıştırma** | ClientHello'daki Encrypted Client Hello uzantısı algılanır, terminalde bağlantı başına raporlanır; kullanıcı ECHConfigList sağlarsa dış ECH uzantısı enjekte edilir. |
| **TLS 1.3 kayıt bölme** | ClientHello sonrası şifreli kayıtlar da ayrı TCP segmentlerine bölünür. |
| **Trafik maskeleme** | Segment boyutları ve segmentler arası gecikmeler rastgeleleştirilir (LIGHT / AGGRESSIVE). |
| **Canlı terminal** | Her paket-yolu olayı renk kodlu, otomatik kayan `>_ TERMINAL` ekranı. |
| **Ağ bilgisi** | ISS, genel IP, konum, ASN; canlı indirme/yükleme hızı. |
| **PIN kilidi** | 4–8 haneli, PBKDF2-HMAC-SHA256 ile saklanır; uygulamaya girişte sorulur. |
| **Cihaz bilgisi** | Marka + model, Android sürümü, ABI. |
| **Easter egg** | Bağlan halkasına **5 sn** basılı tut → ASCII korsan kafası + çapraz kılıçlar + `STAY SAFE`. |
| **PLAY WITH ME** | Renkli toplar arasından hedef rengi yakala; her turda hızlanır. |
| **Hızlı ayar kutucuğu** | Bildirim panelinden tek dokunuş. |
| **Hata raporu (LOG)** | Cihaz, kernel anahtarları, ağ/VPN durumu, DNS günlüğü, paket izi ve tünel testi tek ekranda; COPY / SHARE / GITHUB issue. |
| **DNS-only güvenli mod** | Cihaz "PROTECTED ama hiçbir şey açılmıyor" derse: yalnızca DNS tünele girer, internet normal ağdan akar. |
| **Türkçe + İngilizce** | Sistem diline göre. |

---

## Ekran görüntüleri

| Ana ekran | Ayarlar |
|---|---|
| ![home](docs/screenshots/home.png) | ![settings](docs/screenshots/settings.png) |

| Gelişmiş ayarlar | Canlı terminal |
|---|---|
| ![advanced](docs/screenshots/settings-advanced.png) | ![terminal](docs/screenshots/terminal.png) |

| Easter egg | PLAY WITH ME |
|---|---|
| ![easter egg](docs/screenshots/easter-egg.png) | ![game](docs/screenshots/game.png) |

| Hata raporu / Error report |
|---|
| ![error report](docs/screenshots/error-report.png) |

![PIN](docs/screenshots/pin-setup.png)

---

## Kurulum

```bash
adb install -r WLanMask-1.3.0.apk
```

İlk açılışta VPN izni istenir; **Bağlan** halkasına dokunun. PIN kilidi ayarlardan açılır.

### Kaynaktan derleme

```bash
export ANDROID_HOME=$HOME/Android/Sdk
./gradlew assembleDebug          # app/build/outputs/apk/debug/
./gradlew assembleRelease        # imzalı sürüm (keystore.properties gerekir)
./gradlew testDebugUnitTest      # 182 birim testi
```

---

## Nasıl çalışır?

```
┌─────────────┐  IP paketleri  ┌────────────────────────────────────────────┐
│ Uygulamalar │ ─────────────▶ │ MaskVpnService (VpnService + tun)          │
└─────────────┘                │        │                                   │
                               │        ▼                                   │
                               │  TunnelCore ── TCP ─▶ TcpRelay ─▶ DPI split│
                               │       │                 ├─▶ TLS 1.3 records │
                               │       │                 ├─▶ masking        │
                               │       │                 └─▶ SOCKS5 / HTTP  │
                               │       └─ UDP ─▶ UdpForwarder               │
                               │                 ├─ direct per-flow socket  │
                               │                 └─ SOCKS5 UDP ASSOCIATE    │
                               │       └─ UDP:53 ─▶ DnsResolver             │
                               │                      ├─ blocklist (NXDOMAIN)│
                               │                      ├─ DoT / DoH           │
                               │                      └─ AAAA filter        │
                               └────────────────────────────────────────────┘
```

Ayrıntılar: [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md)

---

## Reklam engelleme

- `app/src/main/resources/blocklist/src/base.txt` — 300+ reklam/izleyici alan adı.
- `aggressive.txt` — PARANOID modunda yüklenen mobil telemetri, atıf SDK'sı ve C2 alan adları.
- Kural, alan adını **ve tüm alt alan adlarını** engeller.
- Engellenen sorgu cihazdan **hiç çıkmaz**; istemciye anında `NXDOMAIN` döner.
- Kendi listenizi `ALLOWLIST` alanına ekleyebilirsiniz.

## Torrent

- 1 MiB alıcı/gönderici tamponu, TCP batching (`TCP_NODELAY` kapalı), keep-alive.
- Tünel TCP akışlarını kayan pencereyle taşır.
- DHT/UDP izleyicileri için SOCKS5 UDP ASSOCIATE veya doğrudan UDP kullanın.

## UDP / QUIC / WebRTC

- Doğrudan mod: akış başına korumalı `DatagramSocket`; QUIC, WebRTC, oyunlar, DHT.
- SOCKS5: RFC 1928 §7 UDP ASSOCIATE; hostname hedefte proxy çözer, yerel DNS sızıntısı yok.
- HTTP CONNECT: UDP taşınamaz, QUIC TCP'ye düşer (uygulama bunu açıkça gösterir).

## ECH ve TLS 1.3

- ECH uzantısı (`0xFE0D`) ClientHello'da algılanır ve terminalde raporlanır; geçerli bir
  ECHConfigList verilirse dış ECH uzantısı enjekte edilir.
- ClientHello sonrası **şifreli TLS 1.3 kayıtları** ayrı TCP segmentlerine bölünür.
- Trafik maskeleme segment boyutu ve zamanlamayı rastgeleleştirir.

---

## Bağlanıyor ama internet yok?

> **1.3.0** ile TCP yön hatası ve tun fd'sinin erken kapanması düzeltildi; bu belirti
> Pixel 10 Pro XL'de hem WiFi hem Vodafone TR hücresel veride giderildi. Hâlâ görürsen
> aşağıdaki raporu gönder.

Android 15 / bazı OEM çekirdekleri, kullanıcı alanı tünelinin yanıtlarını teslim etmeyebilir.
Belirti: ana ekranda `PROTECTED` yazar ve bildirim simgesi çıkar ama hiçbir site açılmaz.
Bu durumda:

1. Ana ekranda **LOG** düğmesine basın (20 saniye sonra "CONNECTED, NO TRAFFIC" uyarısı da çıkar).
2. **GITHUB** düğmesi cihaz, kernel anahtarları, ağ/VPN durumu, DNS günlüğü ve son 120 paketin
   izini içeren raporu ön doldurulmuş bir issue olarak açar. **COPY** veya **SHARE** ile de
   gönderebilirsiniz.
3. Hemen internete ihtiyacınız varsa **Ayarlar → COMPATIBILITY → DNS-ONLY SAFE MODE**:
   yalnızca DNS tünele girer, internet normal ağdan akar; reklam engelleme ve şifreli DNS
   çalışmaya devam eder.



182 birim testi + 195 maddelik cihaz kontrol listesi.

```bash
./gradlew testDebugUnitTest
```

Rapor: [`docs/TEST-REPORT.md`](docs/TEST-REPORT.md)

---

## Gizlilik

Telemetri yok, reklam yok, üçüncü taraf SDK yok. DNS sorguları şifreli. Ağ geçmişi tutulmaz.
Ayrıntı: [`docs/PRIVACY.md`](docs/PRIVACY.md)

## Bilinen sınırlar

- HTTP CONNECT profili UDP taşımaz.
- IPv6 çıkışı yoktur; akışlar IPv4'e eşlenir.
- Bazı çekirdeklerde `accept_local=0` nedeniyle yerel kaynaklı yanıtlar düşebilir
  (bkz. [`docs/DEBUGGING.md`](docs/DEBUGGING.md)).
- DPI atlatma durumsuz SNI filtrelerinde çok etkilidir; TLS'i sonlandıran sistemlerde kendi
  proxy'niz (SOCKS5) gerekir.

## Katkı

Issue ve PR'lar memnuniyetle karşılanır. Lütfen `docs/DEBUGGING.md` içindeki günlük toplama
adımlarını izleyin.

## Lisans

[GPL-3.0-or-later](LICENSE) © 2026 Edip




