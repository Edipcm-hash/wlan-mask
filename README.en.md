<p align="center">
  <a href="https://github.com/Edipcm-hash/wlan-mask/releases/latest">
    <img src="docs/screenshots/banner.png" alt="W-Lan//Mask" width="100%">
  </a>
</p>

<p align="center">
  <b>On-device DPI evasion, ad blocking and a privacy tunnel for your phone.</b><br>
  Serverless · no root · no telemetry · GPL-3.0
</p>

<p align="center">
  <a href="https://github.com/Edipcm-hash/wlan-mask/releases/latest"><b>⬇ Download the latest APK</b></a>
  &nbsp;·&nbsp; <a href="README.md">Türkçe</a>
  &nbsp;·&nbsp; <a href="CHANGELOG.md">Release notes</a>
</p>

<p align="center">
  <a href="https://github.com/Edipcm-hash/wlan-mask/actions/workflows/android.yml"><img src="https://github.com/Edipcm-hash/wlan-mask/actions/workflows/android.yml/badge.svg" alt="Build"></a>
  <a href="docs/TEST-REPORT.md"><img src="https://img.shields.io/badge/tests-192%20passing-3DDC97" alt="Tests"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPLv3-blue.svg" alt="License: GPL v3"></a>
  <a href="https://developer.android.com"><img src="https://img.shields.io/badge/Android-8.0%2B-3DDC97" alt="Android 8.0+"></a>
  <a href="docs/PRIVACY.md"><img src="https://img.shields.io/badge/telemetry-none-D71921" alt="No telemetry"></a>
</p>

W-Lan//Mask is an open-source VPN app for Android 8.0+ that works without root. It
terminates traffic on-device, re-segments the TLS ClientHello, resolves DNS over encrypted
transports, and blocks ads at the DNS layer.

> **Latest 1.4.1 — urgent blocking fix:** the default blocklist no longer blocks essential
> CDNs/infrastructure such as Google Fonts, jsDelivr, cdnjs, unpkg, Shopify and Amazon images;
> path-scoped rules are no longer widened to whole domains. Details in the [release notes](CHANGELOG.md).

## Why W-Lan//Mask?

- **Serverless DPI evasion** — SNI, RECORD, FIXED and RANDOM splitting; TLS 1.3 record split; ECH detection; traffic masking.
- **Encrypted DNS + ad blocking** — DoT first, DoH fallback; 255 curated base rules + PARANOID overlay; essential CDNs are protected and blocked lookups never leave the device.
- **QUIC / WebRTC / torrent** — One protected UDP socket per flow; SOCKS5 UDP ASSOCIATE; 1 MiB socket buffers and TCP batching.
- **Real diagnostics** — Filtered live terminal, live traffic graph, ISP / IP / ASN / speed, in-tunnel TEST, sampled packet trace; COPY / SHARE / GitHub issue from the LOG screen.
- **Privacy and control** — PIN lock, device info, DNS-only safe mode and a quick-settings tile.
- **Mono-Grid UI** — Pure black, dot-matrix typography, one red accent, animated connect ring. Extras: hold for 5 s to reveal the pirate easter egg; **PLAY WITH ME**.

## Screenshots

| Home | Live terminal | Settings |
|:---:|:---:|:---:|
| ![Home](docs/screenshots/home.png) | ![Live terminal](docs/screenshots/terminal.png) | ![Settings](docs/screenshots/settings.png) |

| Error report (LOG) | Self test | PLAY WITH ME |
|:---:|:---:|:---:|
| ![Error report](docs/screenshots/error-report.png) | ![Self test](docs/screenshots/self-test.png) | ![PLAY WITH ME](docs/screenshots/game.png) |

<details>
<summary>More screenshots</summary>

| Advanced settings | Easter egg | PIN setup |
|:---:|:---:|:---:|
| ![Advanced settings](docs/screenshots/settings-advanced.png) | ![Easter egg](docs/screenshots/easter-egg.png) | ![PIN setup](docs/screenshots/pin-setup.png) |

</details>

## Download

- [Latest APK](https://github.com/Edipcm-hash/wlan-mask/releases/latest) (`WLanMask-1.4.1.apk`)
- Android 8.0+ (API 26+)

```bash
adb install -r WLanMask-1.4.1.apk
```

Grant the VPN prompt on first launch, then tap the **Connect** ring. Enable the PIN lock in
Settings.

<details>
<summary>Build from source</summary>

```bash
export ANDROID_HOME=$HOME/Android/Sdk
./gradlew assembleDebug          # app/build/outputs/apk/debug/
./gradlew assembleRelease        # signed build (needs keystore.properties)
./gradlew testDebugUnitTest      # 192 unit tests
```

</details>

## Testing and privacy

- **192 unit tests, 0 failures.** Verified on a Pixel 10 Pro XL / Android 17 over WiFi and Vodafone TR LTE. Details: [docs/TEST-REPORT.md](docs/TEST-REPORT.md)
- **No telemetry, no ads, no third-party SDKs.** DNS is encrypted; no browsing history is stored. Details: [docs/PRIVACY.md](docs/PRIVACY.md)
- **Something wrong?** LOG → GITHUB. Logs and troubleshooting: [docs/DEBUGGING.md](docs/DEBUGGING.md) · Architecture: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)

## License

[GPL-3.0-or-later](LICENSE) © 2026 Edip




