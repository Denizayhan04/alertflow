# OWASP Top 10 (2021) kontrol listesi (SEC-8)

Pilot öncesi gözden geçirme. Kaynak kodun 08.12.2026 durumuna göre hazırlandı. "Açık" maddeler pilot öncesi veya sunucu kurulunca kapatılmalıdır.

Durum: ✅ karşılandı · ⚠️ kısmen / sunucuya bağlı · ❌ açık

## A01 Erişim denetimi hataları

| Kontrol | Karşılık | Durum |
|---|---|---|
| Rol bazlı yetki her uç noktada sunucuda denetlenir | `SecurityConfig` + servis katmanında rol kontrolleri; yetki matrisi PRD 8 (BR-1); yetkisiz istek 403 ve `ACCESS_DENIED` denetim kaydı | ✅ |
| Rol değişikliği hemen uygulanır | Her istekte kullanıcı ve roller veritabanından okunur (`AuthIntegrationTest.roleChangeAppliesImmediately`) | ✅ |
| Olay raporunu yalnızca üstlenen veya Supervisor düzenler | `ReportService` yetki kontrolü, S18 testi | ✅ |
| Herkese açık uçlar yalnızca gerekeni döner | Durum sayfası iç not ve kişi adı göstermez (BR-10); `/api/v1/public/**` | ✅ |
| Tek kullanımlık bağlantılar (üstlenme, etkinleştirme, parola sıfırlama, abonelik) | HMAC imzalı veya rastgele 32 bayt, veritabanında yalnızca SHA-256 özeti, süreli, tek kullanımlık | ✅ |

## A02 Kriptografik hatalar

| Kontrol | Karşılık | Durum |
|---|---|---|
| Parolalar | BCrypt, cost 12 | ✅ |
| Webhook anahtarları | 256 bit rastgele; yalnızca SHA-256 özeti saklanır, bir kez gösterilir | ✅ |
| Aktarımda şifreleme | Nginx: TLS 1.2/1.3, HSTS, Let's Encrypt (`deploy/nginx/alertflow.conf`) | ⚠️ yapılandırma hazır, sunucu yok |
| Çerezler | `HttpOnly`, `SameSite=Strict`; prod'da `Secure` (`application-prod.yml`) | ✅ |
| Yedeklerin şifrelenmesi | Sunucu dışı şifreli kopya (SEC-11, TBD-3) yapılmadı | ❌ |

## A03 Enjeksiyon

| Kontrol | Karşılık | Durum |
|---|---|---|
| SQL | JPA/JPQL ve parametreli `JdbcTemplate`; dinamik geçmiş sorgusu (`IncidentHistoryQueries`) yalnızca sabit metin birleştirir, değerler `?` ile gider | ✅ |
| E-posta ve HTML çıktısı | Thymeleaf `th:text` kaçışlı; React JSX kaçışlı, `dangerouslySetInnerHTML` yok | ✅ |
| PDF | Kullanıcı metni PDFBox'a düz metin olarak yazılır | ✅ |
| Telegram | Mesajlar düz metin; parse mode kullanılmaz | ✅ |

## A04 Güvensiz tasarım

| Kontrol | Karşılık | Durum |
|---|---|---|
| Kullanıcı numaralandırma | Parola sıfırlama ve abonelik her durumda aynı yanıtı verir (FR-4.1.5, FR-4.10.4) | ✅ |
| Yarış durumları | Kapatılmamış olayda parmak izi tekil indeks; yükseltme adımında satır kilidi (FR-4.4.6) | ✅ |
| İstek sınırları | Giriş IP başına dakikada 10, webhook servis başına dakikada 60, abonelik IP başına saatte 5 | ✅ |

## A05 Güvenlik yapılandırma hataları

| Kontrol | Karşılık | Durum |
|---|---|---|
| Güvenlik başlıkları | Nginx: CSP, X-Frame-Options DENY, nosniff, Referrer-Policy | ⚠️ yapılandırma hazır, sunucu yok |
| Hata ayrıntısı | `include-stacktrace: never`; hata gövdesinde yalnızca `kod`, `mesaj`, `alanlar`, `hataKimligi` (IF-11) | ✅ |
| Actuator | Yalnızca `health` açık | ✅ |
| API belgesi | Swagger yalnızca dev'de herkese açık (`docs-public`) | ✅ |
| Prod açılış kontrolü | `ProdStartupCheck`: `APP_SIGNING_SECRET` yoksa veya 32 bayttan kısaysa uygulama prod'da açılmaz (SEC-6) | ✅ |
| CSRF | Çerez tabanlı CSRF jetonu; yalnızca webhook ve herkese açık uçlar muaf | ✅ |

## A06 Savunmasız ve güncel olmayan bileşenler

| Kontrol | Karşılık | Durum |
|---|---|---|
| Güncel sürümler | Spring Boot 4.1.x, Java 21, React 19, PostgreSQL 18 | ✅ |
| Otomatik bağımlılık taraması | `npm audit` elle 0 açık verdi; Maven tarafında otomatik tarama (Dependabot veya OWASP Dependency-Check) yok | ❌ önerilir: GitHub Dependabot'u açın |
| Lisans uyumu | `THIRD-PARTY-NOTICES`, GPL/AGPL/LGPL kütüphane yok (OR-6) | ✅ |

## A07 Kimlik doğrulama hataları

| Kontrol | Karşılık | Durum |
|---|---|---|
| Parola politikası | En az 10 karakter, harf ve rakam (FR-4.14.3) | ✅ |
| Kaba kuvvet | 5 hatalı denemede hesap 15 dk kilitlenir; IP bazlı istek sınırı | ✅ |
| Oturum | Sunucu tarafı oturum, 30 dk hareketsizlikte biter; girişte oturum kimliği yenilenir | ✅ |
| Parola sıfırlama | 30 dk geçerli, tek kullanımlık, yeni bağlantı eskileri geçersiz kılar | ✅ |

## A08 Yazılım ve veri bütünlüğü hataları

| Kontrol | Karşılık | Durum |
|---|---|---|
| Seriyileştirme | Jackson varsayılan tip bilgisi kapalı; Quartz iş verisi yalnızca sayı ve metin | ✅ |
| CI | GitHub Actions'ta test ve derleme; dağıtım elle | ✅ |
| İmzalı bağlantılar | Üstlenme ve abonelikten çıkma bağlantıları `APP_SIGNING_SECRET` ile HMAC imzalı | ✅ |

## A09 Güvenlik günlüğü ve izleme hataları

| Kontrol | Karşılık | Durum |
|---|---|---|
| Denetim izi | Giriş, hatalı giriş, kilitleme, yetkisiz erişim, geçersiz webhook anahtarı ve tüm yönetim işlemleri `audit_log`'a (PRD 5.1) | ✅ |
| Gizli bilgi günlüğe girmez | Parola, anahtar ve jeton loglanmaz; Telegram token'ı loglanmaz | ✅ |
| Saklama | 90 gün giriş, 730 gün denetim kaydı (retention işi) | ✅ |
| Uyarı | Denetim kayıtları için otomatik uyarı yok; kayıtlar elle incelenir | ⚠️ kapsam dışı (PRD 2.2) |

## A10 Sunucu taraflı istek sahteciliği (SSRF)

| Kontrol | Karşılık | Durum |
|---|---|---|
| Dışa giden istekler | Yalnızca sabit Telegram API adresi ve yapılandırılmış SMTP sunucusu; kullanıcının verdiği URL'ye istek atılmaz | ✅ |

## Açık maddeler

1. Sunucu kurulunca HTTPS, HSTS ve güvenlik başlıklarının gerçekten döndüğü doğrulanmalı (ör. `curl -I`).
2. Sunucu dışı şifreli yedek (SEC-11, TBD-3) yapılmadı.
3. Maven bağımlılıkları için otomatik güvenlik taraması yok (Dependabot önerilir).
