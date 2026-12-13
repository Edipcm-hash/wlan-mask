# Hata Ayıklama ve Bilinen Sorunlar

## Günlük toplama

```bash
adb logcat -c
adb logcat -s Aegis:D Aegis:I Aegis:W Aegis:E AndroidRuntime:E
```

Sürüm derlemesinde ayrıntılı günlükler kapalıdır; hata ayıklama için `debug` APK kullanın.

## Cihaz üstü kendini test

Uygulamada **Bağlantı testi → Test et** veya:

```bash
adb shell am broadcast -a io.aegis.tunnel.RUN_TEST \
  -n io.aegis.tunnel/.diagnostics.TestBroadcastReceiver
```

Test, VPN ağına bağlanıp sırayla TCP/TLS (1.1.1.1:443), DNS ve SNI yolunu doğrular.

## Sık karşılaşılan durumlar

### 1. Tünel kuruluyor ama hiçbir uygulama internete çıkamıyor

**Belirti:** `adb shell dumpsys connectivity` VPN ağını `CONNECTED` gösterir; `tun0` üzerinde
giden SYN paketleri görülür, ancak istemci ACK göndermez.

**Neden:** Linux, kaynak ve hedef adresi *yerel* olan paketleri `accept_local=0` iken düşürür.
Bazı emülatör çekirdekleri ve özel ROM'lar bu ayarla gelir.

**Kontrol:**

```bash
adb shell cat /proc/sys/net/ipv4/conf/tun0/accept_local
adb shell cat /proc/sys/net/ipv4/conf/all/accept_local
```

**Çözüm (root):**

```bash
adb root
adb shell 'echo 1 > /proc/sys/net/ipv4/conf/all/accept_local'
adb shell 'echo 1 > /proc/sys/net/ipv4/conf/tun0/accept_local'
```

**Kalıcı çözüm:** Uygulama `tun` adresini `10.7.0.5`, DNS köprüsünü `10.7.0.2` yapar; böylece
kaynak ve hedef ayrışır. Yine de sorun sürüyorsa cihaz çekirdeği bu korumayı zorluyor olabilir;
o cihazda tünelin çalışması için root ile sysctl veya özel bir çekirdek gerekir.

### 2. DNS çözülmüyor

- **Özel/yerel DNS:** Özel DoH URL'sinin `https://` ile başladığından ve cihazdan erişilebilir
  olduğundan emin olun.
- **Kurumsal ağ:** DoH/DoT portları (443/853) engellenmiş olabilir. "DoH başarısız olursa ağ
  DNS'ine düş" seçeneğini açın (gizlilikten ödün verir).
- **Özel DNS (Private DNS):** Android'in "Özel DNS" ayarı `Otomatik` ise sistem 853 portunu
  yoklar; Aegis bu yoklamayı gerçek bir DoT sunucusuna yönlendirir. Sorun sürerse özel DNS'i
  kapatın.

### 3. Bazı siteler açılmıyor, diğerleri açılıyor

- **QUIC/HTTP3:** UDP engeli açıksa tarayıcı TCP'ye düşer; kapalıysa bazı siteler UDP
  gerektirebilir. "DNS dışındaki UDP trafiğini engelle" seçeneğini deneyin.
- **SNI bölme yetmiyor:** Filtre TLS'i sonlandırıyorsa (kurumsal proxy) bölme işe yaramaz;
  SOCKS5 profili kullanın.

### 4. Uygulama arka planda duruyor

Android pil optimizasyonu VPN servisini sonlandırabilir. Ayarlar → Uygulamalar → Aegis Tunnel →
Pil → **Kısıtlanmamış** seçin.

### 5. Aynı anda başka VPN

Android tek VPN'e izin verir. Başka bir VPN açıldığında Aegis `onRevoke()` alır ve durur;
kill switch açıksa trafik bloke kalır.

## Performans ipuçları

| Durum | Öneri |
|---|---|
| Yüksek gecikme | Parçalar arası gecikmeyi 0 ms yapın; `SNI` stratejisinde kalın. |
| Yavaş indirme | `RANDOM` yerine `SNI` veya `RECORD` kullanın (daha az segment). |
| Sık kopma | UDP engelini açın; DNS yedeğini açın. |
| Pil tüketimi | "Açılışta başlat" kapalıysa gereksiz yeniden bağlanma olmaz; ekran kapalıyken tünel açık kalır. |

## Günlükten teşhis

| Günlük satırı | Anlamı |
|---|---|
| `Core: userspace stack started` | Yığın ayakta. |
| `Tcp: connected … via Direct` | Gerçek soket kuruldu. |
| `Split: ClientHello -> N fragments` | DPI bölme uygulandı. |
| `Dns: DoT channel established` | Şifreli DNS hazır. |
| `Core: IPv6 … mapped to …` | IPv6 akışı IPv4'e eşlendi. |
| `Tcp: retransmit limit` | Karşı taraf yanıt vermiyor; bağlantı kapatıldı. |
