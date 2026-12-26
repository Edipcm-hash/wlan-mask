<p align="center">
  <a href="https://github.com/Edipcm-hash/wlan-mask/releases/latest">
    <img src="docs/screenshots/banner.png" alt="W-Lan//Mask" width="100%">
  </a>
</p>

<p align="center">
  <b>Telefonunda çalışan DPI atlatma, reklam engelleme ve gizlilik tüneli.</b><br>
  Sunucu gerekmez · root gerekmez · telemetri yok · GPL-3.0
</p>

<p align="center">
  <a href="https://github.com/Edipcm-hash/wlan-mask/releases/latest"><b>⬇ Son APK'yı indir</b></a>
  &nbsp;·&nbsp; <a href="README.en.md">English</a>
  &nbsp;·&nbsp; <a href="CHANGELOG.md">Sürüm notları</a>
</p>

<p align="center">
  <a href="https://github.com/Edipcm-hash/wlan-mask/actions/workflows/android.yml"><img src="https://github.com/Edipcm-hash/wlan-mask/actions/workflows/android.yml/badge.svg" alt="Build"></a>
  <a href="docs/TEST-REPORT.md"><img src="https://img.shields.io/badge/tests-192%20passing-3DDC97" alt="Tests"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPLv3-blue.svg" alt="License: GPL v3"></a>
  <a href="https://developer.android.com"><img src="https://img.shields.io/badge/Android-8.0%2B-3DDC97" alt="Android 8.0+"></a>
  <a href="docs/PRIVACY.md"><img src="https://img.shields.io/badge/telemetry-none-D71921" alt="No telemetry"></a>
</p>

W-Lan//Mask, Android 8.0+ cihazlarda root gerektirmeden çalışan açık kaynak bir VPN
uygulamasıdır. Trafiği cihazda sonlandırır, TLS ClientHello'yu yeniden parçalar, DNS'i
şifreli çözer ve reklamları DNS katmanında engeller.

> **Son sürüm 1.4.1 — acil engelleme düzeltmesi:** Varsayılan reklam listesi artık Google
> Fonts, jsDelivr, cdnjs, unpkg, Shopify ve Amazon görselleri gibi zorunlu CDN/altyapıları
> engellemiyor; yol kapsamlı kurallar tüm alan adına uygulanmıyor. Ayrıntı: [sürüm notları](CHANGELOG.md).

## Neden W-Lan//Mask?

- **Sunucusuz DPI atlatma** — SNI, RECORD, FIXED ve RANDOM bölme; TLS 1.3 kayıt bölme; ECH algılama; trafik maskeleme.
- **Şifreli DNS + reklam engelleme** — DoT birincil, DoH yedek; 255 güvenli taban kural + PARANOID genişletmesi; zorunlu CDN/altyapılar korunur, engellenen sorgular cihazdan çıkmaz.
- **QUIC / WebRTC / torrent** — Akış başına korumalı UDP; SOCKS5'te UDP ASSOCIATE; 1 MiB soket tamponları ve TCP batching.
- **Gerçek tanılama** — Filtreli canlı terminal, canlı trafik grafiği, ISS / IP / ASN / hız, tünel içi TEST, örneklenmiş paket izi; LOG ekranından COPY / SHARE / GitHub issue.
- **Gizlilik ve kontrol** — PIN kilidi, cihaz bilgisi, DNS-only güvenli mod ve hızlı ayar kutucuğu.
- **Mono-Grid arayüz** — Saf siyah zemin, nokta-matris tipografi, tek kırmızı aksan, hareketli bağlantı halkası. Ekstra: 5 sn basılı tutunca korsan easter egg; **PLAY WITH ME**.

## Ekran görüntüleri

| Ana ekran | Canlı terminal | Ayarlar |
|:---:|:---:|:---:|
| ![Ana ekran](docs/screenshots/home.png) | ![Canlı terminal](docs/screenshots/terminal.png) | ![Ayarlar](docs/screenshots/settings.png) |

| Hata raporu (LOG) | Kendi kendine test | PLAY WITH ME |
|:---:|:---:|:---:|
| ![Hata raporu](docs/screenshots/error-report.png) | ![Kendi kendine test](docs/screenshots/self-test.png) | ![PLAY WITH ME](docs/screenshots/game.png) |

<details>
<summary>Daha fazla ekran görüntüsü</summary>

| Gelişmiş ayarlar | Easter egg | PIN kurulumu |
|:---:|:---:|:---:|
| ![Gelişmiş ayarlar](docs/screenshots/settings-advanced.png) | ![Easter egg](docs/screenshots/easter-egg.png) | ![PIN kurulumu](docs/screenshots/pin-setup.png) |

</details>

## İndir

- [Son APK](https://github.com/Edipcm-hash/wlan-mask/releases/latest) (`WLanMask-1.4.1.apk`)
- Android 8.0+ (API 26+)

```bash
adb install -r WLanMask-1.4.1.apk
```

İlk açılışta VPN iznini verin, **Bağlan** halkasına dokunun. PIN kilidi Ayarlar'dan açılır.

<details>
<summary>Kaynaktan derle</summary>

```bash
export ANDROID_HOME=$HOME/Android/Sdk
./gradlew assembleDebug          # app/build/outputs/apk/debug/
./gradlew assembleRelease        # imzalı sürüm (keystore.properties gerekir)
./gradlew testDebugUnitTest      # 192 birim testi
```

</details>

## Test ve gizlilik

- **192 birim testi, 0 hata.** Pixel 10 Pro XL / Android 17 üzerinde WiFi ve Vodafone TR LTE ile doğrulandı. Ayrıntı: [docs/TEST-REPORT.md](docs/TEST-REPORT.md)
- **Telemetri yok, reklam yok, üçüncü taraf SDK yok.** DNS şifreli; gezinme geçmişi tutulmaz. Ayrıntı: [docs/PRIVACY.md](docs/PRIVACY.md)
- **Sorun mu var?** LOG → GITHUB. Günlükler ve teşhis: [docs/DEBUGGING.md](docs/DEBUGGING.md) · Mimari: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)

## Lisans

[GPL-3.0-or-later](LICENSE) © 2026 Edip




