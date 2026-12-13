# Mimari

Aegis Tunnel üç katmandan oluşur: **Android kabuğu**, **kullanıcı alanı ağ yığını** ve
**DPI/DNS politikaları**. Hiçbir katman root, native kütüphane veya harici daemon gerektirmez.

## 1. Android kabuğu

| Sınıf | Sorumluluk |
|---|---|
| `ui.MainActivity` | Compose girişi, VPN izni akışı, kendini test etme |
| `ui.MainViewModel` | Ayar deposu, tünel durumu, DNS günlüğü |
| `vpn.AegisVpnService` | `VpnService.Builder` ile `tun` kurulumu, bildirim, yaşam döngüsü |
| `qs.QuickToggleService` | Hızlı ayar kutucuğu |
| `vpn.BootReceiver` | Açılışta otomatik başlatma |
| `data.SettingsRepository` | DataStore üzerinde sürüm toleranslı ayar kodlaması |

`tun` yapılandırması (`AegisVpnService`):

```
addAddress("10.7.0.5", 32)      // istemci kaynak adresi
addRoute("0.0.0.0", 0)          // tüm IPv4 trafiği
addRoute("10.7.0.0", 24)        // DNS köprüsü yanıtları
addDnsServer("10.7.0.2")        // sanal çözümleyici
addDisallowedApplication(self)  // kendi DoH/DoT trafiğimiz tünele girmesin
```

`10.7.0.5` bilinçli olarak `10.7.0.2`'den farklıdır: Linux yerel kaynaklı paketleri
(`accept_local=0`) düşürebilir; kaynak ve hedef adresi ayırmak bu tuzağı hafifletir.

## 2. Kullanıcı alanı ağ yığını (`core`, `net`)

```
TunnelCore.readLoop()
   └─ Ip.parse()                  IPv4/IPv6 başlık ayrıştırma, uzantı başlıkları
       ├─ Tcp.parse() ─▶ TcpRelay  akış başına gerçek soket + sentetik TCP
       └─ UDP:53    ─▶ DnsResolver ─▶ DoT/DoH
```

### TcpRelay

- **El sıkışma**: istemci SYN → gerçek soket bağlanır → SYN-ACK sentezlenir.
- **Giden veri**: istemci yükü doğrudan sokete yazılır. Yalnızca **ilk** yük
  `ClientHelloSplitter.plan()` üzerinden yeniden segmentlenir.
- **Gelen veri**: soketten okunan baytlar `mss` boyutunda segmentlere bölünüp `tun`'a yazılır;
  istemci ACK'leri `inflight` penceresini serbest bırakır (dur-ve-bekle değil, kayan pencere).
- **Yeniden iletim**: 1.2 s'de ACK gelmeyen segmentler `Outstanding` listesinden tekrar gönderilir;
  5 denemede vazgeçilir.
- **Yaşam döngüsü**: FIN/RST, 180 s boşta kalma ve 5 dk akış zaman aşımı.

### Belirteçler ve bayt düzeni

| Yardımcı | Not |
|---|---|
| `Ip.checksum` | RFC 1071, pseudo-header dahil |
| `Tcp.lt/le/gt/ge` | RFC 1982 unsigned 32-bit karşılaştırma |
| `Ip.parse` | IPv4 parçalı paketleri reddeder; IPv6 uzantı başlıklarını atlar |

## 3. DPI ve DNS politikaları (`dpi`, `dns`)

### ClientHelloSplitter

Gerçek bir TLS ClientHello üzerinde:

1. Kayıt başlığı (5 bayt) ve el sıkışma başlığı (4 bayt) doğrulanır.
2. `server_name` uzantısı yürünür, hostname aralığı bulunur.
3. Kesim noktaları stratejiye göre seçilir (`SNI`, `RECORD`, `FIXED`, `RANDOM`).
4. Bayt akışı **değiştirilmez**; yalnızca segment sınırları değişir.
5. Parçalar arasında isteğe bağlı gecikme uygulanır (`fragmentDelayMs`).

`plan()` saf bir fonksiyondur ve birim testlerle korunur (`ClientHelloSplitterTest`).

### DnsResolver

- **DoT**: `one.one.one.one:853`, TLS + SNI, 6 s zaman aşımı. İki başarısızlıktan sonra 60 s
  devre dışı bırakılır.
- **DoH**: RFC 8484 `application/dns-message`, OkHttp, 10 s.
- **Yedek**: yalnızca kullanıcı izin verdiyse ve proxy profili yoksa düz UDP (1.1.1.1, 8.8.8.8, 9.9.9.9).
- **Önbellek**: TTL'e saygılı, 1024 kayıt.
- **AAAA filtresi**: IPv4 yanıtı varken AAAA kayıtları çıkarılır (çift yığın kara deliğini önler).
- **DomainTable**: çözülen IP → hostname eşlemesi; SOCKS5'te uzaktan DNS ve
  IPv6→IPv4 eşlemede kullanılır.

## 4. İş parçacıkları

| Havuz | Amaç |
|---|---|
| `aegis-tun` | Tek okuyucu; paket ayrıştırma |
| `aegis-connect` (8) | Soket bağlantı kurulumu, IPv6 çözümü |
| `aegis-tcp-read` | Akış başına gelen veri döngüsü |
| `aegis-drain` | Akış başına giden yazma döngüsü |
| `aegis-sched` | 1 s'lik yeniden iletim/zaman aşımı tikleri, parça gecikmeleri |
| `aegis-dns` (4) | DoT/DoH çözümleme |

Eşzamanlılık `TcpRelay` içindeki tek bir monitör (`lock`) ile korunur; `tun` yazımı ayrı bir
kilit altında atomiktir.

## 5. Test stratejisi

- `PacketTest` — IP/TCP ayrıştırma, sağlama toplamı, dizi aritmetiği.
- `SynAckTest` — sentetik SYN-ACK'in bayt düzeyinde doğrulanması.
- `ClientHelloSplitterTest` — gerçek ClientHello üretimi, SNI bulma, tüm stratejiler,
  bayt akışının korunması.
- Cihaz üstü: `diagnostics.TunnelSelfTest` (DNS, TCP/TLS, SNI) ve `RUN_TEST` yayını.

