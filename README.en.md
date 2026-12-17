# W-Lan//Mask

**Open source · completely free · on-device DPI evasion, ad blocking and privacy tunnel**

[![Build](https://github.com/Edipcm-hash/wlan-mask/actions/workflows/android.yml/badge.svg)](https://github.com/Edipcm-hash/wlan-mask/actions/workflows/android.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC97)](https://developer.android.com)
[![Tests](https://img.shields.io/badge/tests-182%20passing-3DDC97)](#testing)
[![No telemetry](https://img.shields.io/badge/telemetry-none-D71921)](#privacy)

Android 8.0+ · no root · no telemetry · GPL-3.0-or-later

W-Lan//Mask is an Android VPN app that defeats deep packet inspection (DPI) and SNI-based
filtering **without a server**. It terminates traffic in userspace, re-segments the TLS
ClientHello, resolves DNS over encrypted transports, and blocks ads and trackers on-device.

**Nothing OS aesthetic:** pure black, dot-matrix typography, a single red accent, no noise.

> Download: [latest APK](https://github.com/Edipcm-hash/wlan-mask/releases/latest) ·
> Türkçe: [README.md](README.md)

---

## Features

| Area | What it does |
|---|---|
| **SNI splitting** | Breaks the TLS ClientHello into tiny TCP segments at the hostname. |
| **4 strategies** | `SNI`, `RECORD`, `FIXED`, `RANDOM`, plus fragment delay and extra SNI masking. |
| **Encrypted DNS** | DoT first, DoH fallback, TTL cache, AAAA filtering, IPv6→IPv4 mapping. |
| **Aggressive ad blocking** | 300+ bundled rules, plus PARANOID mode for mobile telemetry/attribution SDKs. On-device, at the DNS layer. |
| **Torrent optimization** | 1 MiB socket buffers, TCP batching, keep-alive, tuned windows for bulk flows. |
| **UDP / QUIC / WebRTC** | One UDP socket per flow in direct mode; **SOCKS5 UDP ASSOCIATE** carries QUIC, WebRTC and DHT through your proxy. |
| **ECH awareness** | Detects the Encrypted Client Hello extension, reports it per connection in the terminal, and injects an outer ECH when you supply an ECHConfigList. |
| **TLS 1.3 record split** | Encrypted records after the ClientHello are re-framed into separate TCP segments. |
| **Traffic masking** | Segment sizes and inter-segment delays are randomised (LIGHT / AGGRESSIVE). |
| **Live terminal** | Every packet-path event, colour-coded, auto-scrolling `>_ TERMINAL`. |
| **Network info** | ISP, public IP, location, ASN, live up/down speed. |
| **PIN lock** | 4–8 digits, stored as PBKDF2-HMAC-SHA256; asked on app launch. |
| **Device info** | Brand + model, Android version, ABI. |
| **Easter egg** | Hold the connect ring for **5 s** → ASCII pirate head with crossed swords + `STAY SAFE`. |
| **PLAY WITH ME** | Tap the target colour among the balls; it speeds up every round. |
| **Quick settings tile** | One-tap toggle from the notification shade. |
| **Error report (LOG)** | Device, kernel switches, network/VPN state, DNS log, packet trace and an in-tunnel self test on one screen; COPY / SHARE / GitHub issue. |
| **DNS-only safe mode** | If a device says PROTECTED but nothing loads: only DNS goes through the tunnel, internet keeps using the normal network. |
| **Turkish + English** | Follows the system language. |

---

## Screenshots

| Home | Settings |
|---|---|
| ![home](docs/screenshots/home.png) | ![settings](docs/screenshots/settings.png) |

| Advanced settings | Live terminal |
|---|---|
| ![advanced](docs/screenshots/settings-advanced.png) | ![terminal](docs/screenshots/terminal.png) |

| Easter egg | PLAY WITH ME |
|---|---|
| ![easter egg](docs/screenshots/easter-egg.png) | ![game](docs/screenshots/game.png) |

![PIN](docs/screenshots/pin-setup.png)

---

## Install

```bash
adb install -r WLanMask-1.3.0.apk
```

Grant the VPN prompt on first launch, then tap the **Connect** ring. Enable the PIN lock in
Settings.

### Build from source

```bash
export ANDROID_HOME=$HOME/Android/Sdk
./gradlew assembleDebug          # app/build/outputs/apk/debug/
./gradlew assembleRelease        # signed build (needs keystore.properties)
./gradlew testDebugUnitTest      # 182 unit tests
```

---

## How it works

```
┌─────────────┐  IP packets  ┌────────────────────────────────────────────┐
│     Apps    │ ───────────▶ │ MaskVpnService (VpnService + tun)          │
└─────────────┘              │        │                                   │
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

Details: [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md)

---

## Ad blocking

- `app/src/main/resources/blocklist/src/base.txt` — 300+ ad/tracker domains.
- `aggressive.txt` — loaded in PARANOID mode: mobile telemetry, attribution SDKs, C2 domains.
- A rule blocks the domain **and every subdomain**.
- Blocked lookups never leave the device: the client gets an instant `NXDOMAIN`.
- Add your own exceptions in the `ALLOWLIST` field.

## Torrent

- 1 MiB receive/send buffers, TCP batching (`TCP_NODELAY` off), keep-alive.
- The tunnel carries TCP flows with a sliding window.
- For DHT/UDP trackers use SOCKS5 UDP ASSOCIATE or direct UDP.

## UDP / QUIC / WebRTC

- Direct mode: one protected `DatagramSocket` per flow — QUIC, WebRTC, games, DHT.
- SOCKS5: RFC 1928 §7 UDP ASSOCIATE; hostnames are resolved by the proxy, no local DNS leak.
- HTTP CONNECT cannot carry UDP; QUIC falls back to TCP (the app states this explicitly).

## ECH and TLS 1.3

- The ECH extension (`0xFE0D`) is detected and reported in the terminal; a valid ECHConfigList
  can be used to inject an outer ECH extension.
- Encrypted TLS 1.3 records after the ClientHello are split into separate TCP segments.
- Traffic masking randomises segment size and timing.

---

## Connected but no internet?

> **1.3.0** fixes the TCP direction bug and the early tun-fd close; the symptom is gone on a
> Pixel 10 Pro XL over both WiFi and Vodafone TR mobile data. If you still see it, send the
> report below.

Android 15 / some OEM kernels may not deliver userspace tunnel replies. Symptom: the home
screen says `PROTECTED` and the key icon appears, but no site loads.

1. Tap **LOG** on the home screen (a "CONNECTED, NO TRAFFIC" banner appears after 20 s).
2. **GITHUB** opens a pre-filled issue with device, kernel switches, network/VPN state, DNS
   log and the last 120 packets. **COPY** or **SHARE** also send it.
3. Need internet right now? **Settings → COMPATIBILITY → DNS-ONLY SAFE MODE**: only DNS goes
   through the tunnel, internet keeps using the normal network; ad blocking and encrypted DNS
   keep working.

## Testing

182 unit tests + a 195-item device checklist.

```bash
./gradlew testDebugUnitTest
```

Report: [`docs/TEST-REPORT.md`](docs/TEST-REPORT.md)

---

## Privacy

No telemetry, no ads, no third-party SDKs. DNS is encrypted. No browsing history is stored.
Details: [`docs/PRIVACY.md`](docs/PRIVACY.md)

## Known limits

- HTTP CONNECT profiles cannot carry UDP.
- No IPv6 egress; flows are mapped to IPv4.
- Some kernels with `accept_local=0` drop locally-sourced replies
  (see [`docs/DEBUGGING.md`](docs/DEBUGGING.md)).
- Splitting defeats stateless SNI filters; against TLS-terminating middleboxes use your own
  SOCKS5 proxy.

## Contributing

Issues and PRs are welcome. Collect logs with the steps in `docs/DEBUGGING.md`.

## License

[GPL-3.0-or-later](LICENSE) © 2026 Edip




