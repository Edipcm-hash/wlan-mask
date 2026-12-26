# Mimari

W-Lan//Mask üç katmandan oluşur: **Android kabuğu**, **kullanıcı alanı ağ yığını** ve
**DPI/DNS politikaları**. Hiçbir katman root, native kütüphane veya harici daemon gerektirmez.

## 1. Android kabuğu

| Sınıf | Sorumluluk |
|---|---|
| `ui.MainActivity` | Compose girişi, VPN izni akışı, kendini test etme |
| `ui.MainViewModel` | Ayar deposu, tünel durumu, DNS günlüğü |
| `vpn.MaskVpnService` | `VpnService.Builder` ile `tun` kurulumu, bildirim, yaşam döngüsü |
| `qs.QuickToggleService` | Hızlı ayar kutucuğu |
| `vpn.BootReceiver` | Açılışta otomatik başlatma |
| `data.SettingsRepository` | DataStore üzerinde sürüm toleranslı ayar kodlaması |

`tun` yapılandırması (`MaskVpnService`):

```
addAddress("10.7.0.5", 32)      // istemci kaynak adresi
addRoute("0.0.0.0", 0)          // tüm IPv4 trafiği (DNS-only modda 10.7.0.2/32)
addRoute("10.7.0.5", 32)        // tun adresi
addRoute("10.7.0.2", 32)        // DNS köprüsü
addRoute("10.7.0.0", 24)        // DNS yanıtları için /24
addDnsServer("10.7.0.2")        // sanal çözümleyici
// Uygulama VPN dışında bırakılmaz. DoT, UDP ve üst akış TCP soketleri protect() edilir;
// DoH istemcisi sabit önyükleme IP'leriyle tünelin kendi TCP yığını üzerinden çalışır.
```

`10.7.0.5` bilinçli olarak `10.7.0.2`'den farklıdır: Linux yerel kaynaklı paketleri
(`accept_local=0`) düşürebilir; kaynak ve hedef adresi ayırmak bu tuzağı hafifletir.

Tünelin `tun` tanımlayıcısı yalnızca VpnService'e aittir; `TunnelCore` onu ödünç kullanır
ve durdurma sırasında kapatmaz. Okuyucu beklenmedik biçimde ölürse servis VPN'i kendisi
kapatır; böylece "PROTECTED ama trafik yok" durumu kalmaz.

## 2. Kullanıcı alanı ağ yığını (`core`, `net`)

```
TunnelCore.readLoop()
   └─ Ip.parse()                  IPv4/IPv6 başlık ayrıştırma, uzantı başlıkları
       ├─ Tcp.parse() ─▶ TcpRelay  akış başına gerçek soket + sentetik TCP
       ├─ UDP:53    ─▶ DnsResolver ─▶ DoT/DoH
       └─ UDP       ─▶ UdpForwarder ─▶ doğrudan soket / SOCKS5 UDP ASSOCIATE
```

### TcpRelay

- **El sıkışma**: istemci SYN → gerçek soket bağlanır → SYN-ACK sentezlenir.
- **Yön**: istemciye giden tüm segmentler (SYN-ACK, ACK, RST, FIN, yeniden iletim)
  `sunucu → istemci` IP/port sırasıyla üretilir; `TcpRelayDirectionTest` bunu korur.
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
| `Ip.pseudoHeaderSum` | IPv4 ve IPv6 için adresin tamamını kapsar |
| `Tcp.lt/le/gt/ge` | RFC 1982 unsigned 32-bit karşılaştırma |
| `Ip.parse` | IPv4 parçalı paketleri reddeder; IPv6 uzantı başlıklarını atlar |

## 3. DPI, DNS ve trafik politikaları (`dpi`, `dns`, `net`)

### ClientHelloSplitter

Gerçek bir TLS ClientHello üzerinde:

1. Kayıt başlığı (5 bayt) ve el sıkışma başlığı (4 bayt) doğrulanır.
2. `server_name` uzantısı yürünür, hostname aralığı bulunur.
3. Kesim noktaları stratejiye göre seçilir (`SNI`, `RECORD`, `FIXED`, `RANDOM`).
4. Bayt akışı **değiştirilmez**; yalnızca segment sınırları değişir.
5. Parçalar arasında isteğe bağlı gecikme uygulanır (`fragmentDelayMs`).

`plan()` saf bir fonksiyondur ve birim testlerle korunur (`ClientHelloSplitterTest`).
Sonraki şifreli TLS 1.3 kayıtları `TlsRecordSplitter` ile ayrı segmentlere bölünür;
`trafficMasking` segment boyutu ve zamanlamayı rastgeleleştirir. ECH (`0xFE0D`) algılanır
ve terminalde bağlantı başına raporlanır; uygulama kendisi ECH enjekte etmez.

### DnsResolver

- **DoT**: sağlayıcı IP'sine bağlanır, SNI + sertifika ana makine doğrulaması yapar, 6 s
  zaman aşımı; iki başarısızlıktan sonra 60 s devre dışı bırakılır.
- **DoH**: RFC 8484 `application/dns-message`, OkHttp, 10 s. Sağlayıcı adları sabit
  önyükleme IP'leriyle çözülür; özel DoH adı alttaki ağ üzerinden çözülür. DoH bağlantısı
  tünelin TCP yığınından geçer (sabit IP olduğu için DNS döngüsü oluşmaz).
- **Yedek**: yalnızca kullanıcı izin verdiyse ve proxy profili yoksa düz UDP (1.1.1.1, 8.8.8.8, 9.9.9.9).
- **Önbellek**: TTL'e saygılı, 1024 kayıt.
- **AAAA filtresi**: IPv4 yanıtı varken AAAA kayıtları çıkarılır (çift yığın kara deliğini önler).
- **DomainTable**: çözülen IP → hostname eşlemesi; SOCKS5'te uzaktan DNS ve
  IPv6→IPv4 eşlemede kullanılır.
- **Reklam engelleme**: `DomainBlockList` gömülü `base.txt` (255 kural; zorunlu CDN/altyapı host'ları hariç) ve PARANOID modunda
  `aggressive.txt`; alan adı ve alt alan adları `NXDOMAIN` ile engellenir, sorgu dışarı çıkmaz.

### UDP, QUIC, WebRTC ve torrent

- Doğrudan profil: akış başına korumalı `DatagramSocket` (`UdpForwarder`).
- SOCKS5: RFC 1928 §7 **UDP ASSOCIATE**; hedef adı proxy çözer, yerel DNS sızıntısı olmaz.
- HTTP CONNECT: UDP taşınamaz; QUIC TCP'ye düşer.
- Torrent: 1 MiB soket tamponları, TCP batching (`TCP_NODELAY` kapalı) ve keep-alive.

## 4. İş parçacıkları

| Havuz | Amaç |
|---|---|
| `mask-tun` | Tek okuyucu; paket ayrıştırma |
| `mask-connect` (8) | Soket bağlantı kurulumu, IPv6 çözümü |
| `mask-tcp-read` | Akış başına gelen veri döngüsü |
| `mask-drain` | Akış başına giden yazma döngüsü |
| `mask-sched` | 1 s'lik yeniden iletim/zaman aşımı tikleri, parça gecikmeleri |
| `mask-dns` (4) | DoT/DoH çözümleme |
| `mask-udp-rx`, `mask-udp-ctl` | UDP akışları ve SOCKS5 UDP kontrolü |

Eşzamanlılık `TcpRelay` içindeki tek bir monitör (`lock`) ile korunur; `tun` yazımı ayrı bir
kilit altında atomiktir.

## 5. Test stratejisi

- `PacketTest` — IP/TCP ayrıştırma, sağlama toplamı, dizi aritmetiği, IPv6 pseudo-header.
- `SynAckTest` — sentetik SYN-ACK'in bayt düzeyinde doğrulanması.
- `TcpRelayDirectionTest` — SYN-ACK/ACK/FIN yönü, istemci verisinin yankılanmaması.
- `ClientHelloSplitterTest`, `TlsRecordSplitterTest`, `TlsEchTest`, `Socks5UdpRelayTest`.
- Cihaz üstü: `diagnostics.TunnelSelfTest` (DNS, TCP/TLS, SNI) ve `RUN_TEST` yayını.

## 6. Performans notları (1.4.0)

- **Paket izi örnekleme:** SYN/FIN/RST el sıkışmaları ve DNS her zaman kaydedilir; diğer
  TCP/UDP paketleri 1:16 örneklenir. Yüksek hızlı akışta her paket için adres biçimleme
  ve kilit maliyeti ortadan kalkar (`PacketTrace.acceptBulk`).
- **Arka planda UI yoklaması duraklar:** `MainViewModel.setUiVisible(false)` iken istatistik,
  günlük ve ağ bilgisi döngüsü ağır iş yapmaz; uygulama öne gelince 400 ms'lik canlı akış
  yeniden başlar. Hız geçmişi bağlantı kesilince sıfırlanır.
- **Bildirim tekilleştirme:** `MaskVpnService.notifyState` metin değişmedikçe bildirimi
  yeniden çizmez; boşta duran bildirim şeridi gereksiz uyanmaz.
- **Sınırlı DNS önbelleği:** TTL önbelleği en fazla 1024 kayıt tutar; süresi dolanlar
  temizlenir, taşma durumunda en eski kayıtlar çıkarılır.
- **Arayüz maliyeti:** `ConnectRing` animasyonu yalnızca bağlı/bağlanıyor durumunda çalışır;
  trafik grafiği 50 örneklik (≈20 sn) sabit pencere kullanır; terminal en fazla 400 satırı
  filtreli `LazyColumn` ile çizer.
- **DNS önbelleği işlem kimliği:** Önbellek isabetlerinde yanıtın transaction ID'si gelen
  sorguya yazılır (`DnsWire.withId`).

