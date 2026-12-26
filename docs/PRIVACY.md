# Gizlilik Politikası

**Son güncelleme:** 2026-12-27 · **Sürüm:** 1.4.3

## Kısa özet

W-Lan//Mask hiçbir kişisel veri toplamaz, saklamaz veya iletmez. Uygulamanın sunucusu yoktur;
tüm işlem cihazınızda gerçekleşir.

## 1. Toplanan veriler

**Hiçbiri.** Uygulama şunları içermez:

- Telemetri veya çökme raporlama
- Reklam SDK'ları
- Üçüncü taraf analitik
- Kullanıcı hesabı veya kimlik doğrulama
- Uzaktan yapılandırma

## 2. Cihazda işlenen veriler

| Veri | Amaç | Saklama |
|---|---|---|
| Tünel ayarları (profil, DNS sağlayıcısı, anahtarlar) | Tercihlerinizi hatırlamak | Uygulama özel DataStore'unda, siz silene kadar |
| DNS sorgu günlüğü | Uygulama içi tanılama listesi | Yalnızca bellekte; uygulama kapanınca silinir |
| Trafik sayaçları | Durum ekranı | Yalnızca bellekte |
| Hata ayıklama günlükleri | Sorun giderme | Yalnızca bellekte (en fazla 400 satır) |
| Hata raporu | Sorun giderme | Yalnızca siz COPY/SHARE/GITHUB yaptığınızda oluşturulur; cihazda kalır |

Proxy parolası cihazda saklanır (DataStore) ancak hiçbir yere gönderilmez; yalnızca sizin
belirttiğiniz proxy sunucusuna kimlik doğrulama için kullanılır.

## 3. Ağ üzerinden giden veriler

| Trafik | Hedef | Şifreleme |
|---|---|---|
| DNS sorguları | Seçtiğiniz DoT/DoH sağlayıcısı | TLS (DoT) veya HTTPS (DoH) |
| TCP akışları | Doğrudan modda hedef sunucu; proxy modunda sizin proxy'niz | Uygulama protokolüne bağlı (HTTPS uçtan uca) |
| UDP akışları (QUIC/WebRTC) | Doğrudan modda hedef sunucu; SOCKS5'te sizin proxy'niz | Uygulama protokolüne bağlı |
| ISS/IP bilgisi | `ipapi.co`, `ipinfo.io`, `ip-api.com` | HTTPS (ip-api.com HTTP) |
| Yedek düz DNS | Yalnızca siz açtıysanız 1.1.1.1 / 8.8.8.8 / 9.9.9.9 | Yok — varsayılan kapalı |

Uygulama, yapılandırdığınız hedefler (DNS sağlayıcısı, proxy) ve bilgi paneli için yapılan
ISS/IP sorgusu dışında bir sunucuya bağlanmaz. Bu sorgu yalnızca genel IP/ISS bilgisini
döndürür; hesap, kimlik veya kullanım geçmişi gönderilmez.

## 4. İzinler

| İzin | Neden |
|---|---|
| `INTERNET` | Tünel trafiği ve DNS |
| `FOREGROUND_SERVICE` / `..._SPECIAL_USE` | Tünel çalışırken kalıcı bildirim |
| `POST_NOTIFICATIONS` | Durum bildirimi (Android 13+) |
| `ACCESS_NETWORK_STATE` | Ağ değişimini algılama |
| `QUERY_ALL_PACKAGES` | Uygulama bazlı yönlendirme listesi için |

`BIND_VPN_SERVICE`, Android'in VPN izin modeli gereğidir; kullanıcı onayı olmadan etkinleşmez.

## 5. Çocukların gizliliği

Uygulama hiçbir veri toplamadığı için 13 yaş altı kullanıcılardan da veri toplamaz.

## 6. Değişiklikler

Bu politika değişirse sürüm numarası ve tarih güncellenir; değişiklikler depo geçmişinde
izlenebilir.

## 7. İletişim

Sorular için depoda issue açabilirsiniz: `github.com/Edipcm-hash/wlan-mask`





