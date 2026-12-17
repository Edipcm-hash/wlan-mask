# Hata Ayıklama

## Önce hata raporu

**Ana ekran → LOG** ekranı cihaz/kernel bilgisini, VPN ve ağ durumunu, son 120 paketin
izini, DNS günlüğünü ve tünel içi testi tek raporda toplar:

- **COPY** — raporu panoya kopyalar.
- **SHARE** — rapor dosyasını paylaşır.
- **GITHUB** — raporu önceden doldurulmuş bir issue açar.

20 saniye boyunca veri akmazsa ana ekranda "CONNECTED, NO TRAFFIC" uyarısı çıkar.

## Günlükler

Sürüm derlemesi ayrıntılı günlükleri logcat'e yazmaz; uygulama içi **LIVE** / **LOG**
ekranlarını kullanın. Hata ayıklama için debug APK derleyin (`./gradlew assembleDebug`):

```bash
adb logcat | grep WLM/                 # macOS / Linux / Git Bash
adb logcat | Select-String 'WLM/'      # Windows PowerShell
```

## Kendi kendine test

**Ana ekran → TEST** veya:

```bash
adb shell am broadcast \
  -a io.wlanmask.app.RUN_TEST \
  -n io.wlanmask.app/.diagnostics.TestBroadcastReceiver
```

Uygulama artık VPN'in içindedir; TEST kendi soketleriyle tünelden geçerek sırayla
TCP/TLS (1.1.1.1:443), DNS ve SNI yolunu doğrular. Sonuçlar uygulama içi logda ve
`Tcp/TLS`, `DNS`, `SNI split` satırlarında görünür.

## Sık karşılaşılan durumlar

### Bağlandı ama internet yok

1.3.0'da bu belirtinin iki kök nedeni düzeltildi:

- Sentezlenen TCP segmentlerinde (SYN-ACK/ACK/RST/FIN) kaynak/hedef IP sırası tersti.
- `tun` fd'sinin kopyası GC ile kapanınca okuyucu ölüyor, VPN bağlı kalıp trafiği yutuyordu.

Hâlâ görürseniz **LOG → GITHUB** raporunu gönderin. Hızlı çözüm için
**Ayarlar → COMPATIBILITY → DNS-ONLY SAFE MODE**: yalnızca DNS tünele girer, internet
normal ağdan akar; reklam engelleme ve şifreli DNS çalışmaya devam eder.

Bazı emülatör/özel ROM çekirdekleri `accept_local=0` ile yerel kaynaklı paketleri düşürür:

```bash
adb shell cat /proc/sys/net/ipv4/conf/tun0/accept_local
adb shell cat /proc/sys/net/ipv4/conf/all/accept_local
```

Uygulama `tun` adresini `10.7.0.5`, DNS köprüsünü `10.7.0.2` yapar; kaynak ve hedef
ayrıştığı için bu ayar normalde sorun olmaz. Root varsa geçici olarak:

```bash
adb root
adb shell 'echo 1 > /proc/sys/net/ipv4/conf/all/accept_local'
adb shell 'echo 1 > /proc/sys/net/ipv4/conf/tun0/accept_local'
```

### DNS çözülmüyor

- Özel DoH URL'sinin `https://` ile başladığını ve cihazdan erişilebilir olduğunu kontrol edin.
- Kurumsal ağ 443/853 portlarını engelliyor olabilir; "DoH başarısız olursa ağ DNS'ine düş"
  seçeneğini açın (gizlilikten ödün verir).
- Android "Özel DNS" ayarı Otomatik ise sistem 853 portunu yoklar; W-Lan//Mask bu yoklamayı
  gerçek bir DoT sunucusuna yönlendirir. Sorun sürerse özel DNS'i kapatın.

### Bazı siteler açılmıyor

- **QUIC/HTTP3:** UDP engeli açıksa tarayıcı TCP'ye düşer; bazı siteler UDP gerektirebilir.
- **SNI bölme yetmiyor:** Filtre TLS'i sonlandırıyorsa (kurumsal proxy) bölme işe yaramaz;
  SOCKS5 profili kullanın.

### Uygulama arka planda duruyor

Android pil optimizasyonu VPN servisini sonlandırabilir. Ayarlar → Uygulamalar →
**W-Lan//Mask** → Pil → **Kısıtlanmamış** seçin.

### Aynı anda başka VPN

Android tek VPN'e izin verir. Başka bir VPN açıldığında W-Lan//Mask `onRevoke()` alır ve
durur; kill switch açıksa trafik bloke kalır.

## Performans ipuçları

| Durum | Öneri |
|---|---|
| Yüksek gecikme | Parçalar arası gecikmeyi 0 ms yapın; `SNI` stratejisinde kalın. |
| Yavaş indirme | `RANDOM` yerine `SNI` veya `RECORD` kullanın (daha az segment). |
| Sık kopma | UDP engelini açın; DNS yedeğini açın. |
| Pil tüketimi | "Açılışta başlat" kapalıysa gereksiz yeniden bağlanma olmaz. |

## Günlükten teşhis

| Günlük satırı | Anlamı |
|---|---|
| `Core: userspace stack started` | Yığın ayakta. |
| `Tcp: connected … via Direct` | Gerçek soket kuruldu. |
| `Split: ClientHello -> N fragments` | DPI bölme uygulandı. |
| `Dns: DoT channel established` | Şifreli DNS hazır. |
| `Core: IPv6 … mapped to …` | IPv6 akışı IPv4'e eşlendi. |
| `Tcp: retransmit limit` | Karşı taraf yanıt vermiyor; bağlantı kapatıldı. |
