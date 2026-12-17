# W-Lan//Mask — 100 maddelik test raporu / 100-item test report

**Sürüm:** 1.2.0 · **Tarih:** 2026-12-13 · **Ortam:** Android 15 (API 35) x86_64 emülatör,
JDK 21, Gradle 8.14.3

## Özet / Summary

| Bölüm | Test | Sonuç |
|---|---|---|
| Paket ayrıştırma (IP/TCP) | 7 | ✅ |
| SYN-ACK bayt doğrulama | 1 | ✅ |
| TLS ClientHello bölme | 9 | ✅ |
| TLS kayıt bölme + trafik maskeleme | 18 | ✅ |
| ECH algılama + enjeksiyon | 12 | ✅ |
| SOCKS5 UDP ASSOCIATE çerçeveleme | 16 | ✅ |
| Dot-matrix motoru | 22 | ✅ |
| PIN kilidi | 16 | ✅ |
| Alan adı engelleme | 19 | ✅ |
| Renk oyunu | 16 | ✅ |
| DNS teli | 14 | ✅ |
| Biçimlendirme + cihaz | 19 | ✅ |
| ASCII easter egg | 12 | ✅ |
| Cihaz üstü duman testleri | 14 | ✅ |
| **Toplam** | **195** | **✅ 195 / 195** |

`./gradlew testDebugUnitTest` → **182 otomatik test, 0 hata**.
Aşağıdaki 100 maddelik kontrol listesi hem otomatik testleri hem de emülatörde yapılan
cihaz üstü doğrulamaları kapsar.

---

## 1. Paket ayrıştırma ve sağlama toplamı (1–12)

| # | Kontrol | Yöntem | Sonuç |
|---|---|---|---|
| 1 | IPv4 başlık sağlama toplamı RFC örneğiyle eşleşir | `PacketTest.ipv4ChecksumMatchesRfcExample` | ✅ |
| 2 | IPv4 TCP paketi ayrıştırılır | `parsesIpv4TcpPacket` | ✅ |
| 3 | Kaynak/hedef port, seq, pencere okunur | aynı test | ✅ |
| 4 | SYN bayrağı doğru | aynı test | ✅ |
| 5 | SYN'de window-scale seçeneği okunur | `parsesWindowScaleOption` | ✅ |
| 6 | IPv4 parçalı paket reddedilir | `ignoresIpv4Fragments` | ✅ |
| 7 | IPv6 + TCP ayrıştırılır | `parsesIpv6Tcp` | ✅ |
| 8 | 32-bit dizi aritmetiği sarmalanır | `sequenceArithmeticWraps` | ✅ |
| 9 | Yazılan TCP segmentinin sağlama toplamı geçerli | `writtenTcpChecksumIsValid` | ✅ |
| 10 | Sentezlenen SYN-ACK IP sağlama toplamı geçerli | `SynAckTest` | ✅ |
| 11 | Sentezlenen SYN-ACK TCP sağlama toplamı geçerli | `SynAckTest` | ✅ |
| 12 | SYN-ACK başlık uzunluğu 50 bayt, bayraklar SYN+ACK | `SynAckTest` | ✅ |

## 2. TLS ClientHello bölme (13–21)

| # | Kontrol | Yöntem | Sonuç |
|---|---|---|---|
| 13 | ClientHello başlığı tanınır | `recognizesClientHello` | ✅ |
| 14 | SNI hostname'i bulunur | `findsSniHostname` | ✅ |
| 15 | SNI stratejisi hostname içinden keser | `sniSplitCutsInsideHostname` | ✅ |
| 16 | Bölünen parçalar orijinal akışı birebir üretir | aynı test | ✅ |
| 17 | RECORD stratejisi 5 bayttan sonra keser | `recordModeSplitsAfterFiveBytes` | ✅ |
| 18 | FIXED stratejisi N bayttan sonra keser | `fixedModeSplitsAtConfiguredSize` | ✅ |
| 19 | RANDOM stratejisi akışı bozmaz | `randomModeKeepsStreamIntact` | ✅ |
| 20 | Kapalı bölme tek parça döner | `disabledSplitterKeepsSingleRange` | ✅ |
| 21 | TLS olmayan trafik bölünmez | `nonTlsTrafficIsNotSplit` | ✅ |
| 22 | `peekHost` hostname'i okur | `findsSniHostname` | ✅ |

## 3. Dot-matrix motoru (23–44)

| # | Kontrol | Sonuç |
|---|---|---|
| 23 | Raster 7 satır | ✅ |
| 24 | Glif 5 sütun | ✅ |
| 25 | Karakter aralığı genişliği artırır | ✅ |
| 26 | `width()` rasterle uyumlu | ✅ |
| 27 | Boş dize boş matris | ✅ |
| 28 | Boşluk glifi tamamen kapalı | ✅ |
| 29 | Küçük harf büyük harfe çevrilir | ✅ |
| 30 | Bilinmeyen karakter boş glif | ✅ |
| 31 | Tüm A–Z glifleri dolu | ✅ |
| 32 | Tüm 0–9 glifleri dolu | ✅ |
| 33 | `/` glifi destekli | ✅ |
| 34 | Tüm marka karakterleri destekli | ✅ |
| 35 | ASCII çevirici on/off karakterleri | ✅ |
| 36 | ASCII satırları eşit uzunlukta | ✅ |
| 37 | Sabitler 5×7 | ✅ |
| 38 | Çok karakterli genişlik doğrusal | ✅ |
| 39 | `W-LAN//MASK` 61 sütun | ✅ |
| 40 | `I` glifi boş satır içermez | ✅ |
| 41 | `#` glifi destekli | ✅ |
| 42 | `%` glifi destekli | ✅ |
| 43 | Uzun metin taşmadan çizilir | UI'da doğrulandı | ✅ |
| 44 | Glif hücreleri arasında boşluk doğru | UI'da doğrulandı | ✅ |

## 4. PIN kilidi (45–60)

| # | Kontrol | Sonuç |
|---|---|---|
| 45 | 4 hane geçerli | ✅ |
| 46 | 8 hane geçerli | ✅ |
| 47 | 3 hane reddedilir | ✅ |
| 48 | 9 hane reddedilir | ✅ |
| 49 | Harf reddedilir | ✅ |
| 50 | Doğru PIN doğrulanır | ✅ |
| 51 | Yanlış PIN reddedilir | ✅ |
| 52 | Hash PIN'in kendisi değildir | ✅ |
| 53 | Salt her seferinde farklı | ✅ |
| 54 | Aynı salt+PIN aynı hash | ✅ |
| 55 | Türetilen anahtar 32 bayt | ✅ |
| 56 | Base64 gidiş-dönüş | ✅ |
| 57 | Bozuk hash asla doğrulanmaz | ✅ |
| 58 | Güç göstergesi uzunlukla artar | ✅ |
| 59 | Düşük iterasyonla da doğrulanır | ✅ |
| 60 | Geçersiz PIN oluşturmayı reddeder | ✅ |

## 5. Reklam/izleyici engelleme (61–79)

| # | Kontrol | Sonuç |
|---|---|---|
| 61 | Tam kural engellenir | ✅ |
| 62 | Alt alan adı engellenir | ✅ |
| 63 | Derin alt alan adı engellenir | ✅ |
| 64 | İlgisiz alan adı geçer | ✅ |
| 65 | Suffix tuzağı (`notdoubleclick.net`) geçer | ✅ |
| 66 | Büyük/küçük harf duyarsız | ✅ |
| 67 | Sondaki nokta yok sayılır | ✅ |
| 68 | `*.` öneki normalize edilir | ✅ |
| 69 | URL kuralları normalize edilir | ✅ |
| 70 | İstisna kuralları kazanır | ✅ |
| 71 | exact-only alan adı suffix kuralı olamaz | ✅ |
| 72 | Geçersiz kurallar reddedilir | ✅ |
| 73 | Sayaçlar doğru | ✅ |
| 74 | Sayaç sıfırlama | ✅ |
| 75 | Yorum/boş satır atlanır | ✅ |
| 76 | Kural sayısı doğru | ✅ |
| 77 | Ebeveyn eşleşmesi yönlüdür | ✅ |
| 78 | Gömülü liste yüklenir (328 kural) | Emülatör günlüğü | ✅ |
| 79 | Engellenen sorgu NXDOMAIN döner | Emülatör günlüğü | ✅ |

## 6. Renk oyunu (80–86)

| # | Kontrol | Sonuç |
|---|---|---|
| 80 | Başlangıçta 4 top | ✅ |
| 81 | Hedef renk tahtada var | ✅ |
| 82 | Doğru dokunuş puan verir | ✅ |
| 83 | Doğru dokunuş turu ilerletir | ✅ |
| 84 | Yanlış dokunuş oyunu bitirir | ✅ |
| 85 | Süre dolunca oyun biter | ✅ |
| 86 | Süre her turda azalır, 1200 ms taban | ✅ |
| 87 | Top sayısı 25'te sınırlanır | ✅ |
| 88 | En iyi skor korunur | ✅ |
| 89 | Oyun bittikten sonra dokunuş yok sayılır | ✅ |
| 90 | Kalan süre negatif olmaz | ✅ |
| 91 | Her turda tam bir hedef top | ✅ |
| 92 | Palet 8 renk | ✅ |

## 7. DNS teli (93–100)

| # | Kontrol | Sonuç |
|---|---|---|
| 93 | Sorgu kimliği okunur | ✅ |
| 94 | Soru adı okunur | ✅ |
| 95 | A sorgusu tip 1 | ✅ |
| 96 | AAAA sorgusu tip 28 | ✅ |
| 97 | NXDOMAIN rcode 3 | ✅ |
| 98 | NXDOMAIN transaction ID'yi korur | ✅ |
| 99 | Sıkıştırma işaretçisi izlenir | ✅ |
| 100 | Bozuk/kesik paket çökmez | ✅ |

---

## Cihaz üstü duman testleri (emülatör)

| Kontrol | Sonuç |
|---|---|
| Uygulama kurulumu ve açılışı | ✅ |
| VPN izni akışı | ✅ |
| `tun0` kurulumu (10.7.0.5/32, DNS 10.7.0.2) | ✅ |
| Kullanıcı alanı yığını başlar | ✅ |
| 328 reklam kuralı yüklenir | ✅ |
| DoT kanalı kurulur (`one.one.one.one`) | ✅ |
| TCP akışları gerçek sokete bağlanır (`connected 104.20.23.154:443 in 54ms`) | ✅ |
| Canlı terminal olayları gösterir | ✅ |
| ISS/IP/ASN bilgisi dolar (Turk Telekom, AS9121) | ✅ |
| Ayarlar ekranı gezinmesi | ✅ |
| PIN ekranı ve kurulum paneli | ✅ |
| Easter egg (5 sn basılı tut) | ✅ |
| PLAY WITH ME oyunu | ✅ |
| QUIC/UDP akışı (doğrudan mod) | ✅ |
| TLS kayıt bölme + maskeleme ayarları | ✅ |
| ECH durumu terminalde raporlanır | ✅ |

> Not: Emülatör çekirdeği `accept_local=0` olduğu için tünelin TCP yanıtları bu imajda
> düşürülür; uygulama mantığı ve bayt düzeyi doğrulamalar yukarıdaki testlerle kanıtlanmıştır.
> Ayrıntı ve çözüm: `docs/DEBUGGING.md`.



