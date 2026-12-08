# AlertFlow PRD (Ürün Gereksinimleri Belgesi)

Sürüm 1.0 · 7 Aralık 2026
Kaynaklar: AlertFlow İsterler Raporu (IEEE 830), AlertFlow Fizibilite Raporu, BMT-315 Proje Öneri Formu

Bu belge, Claude Code'un AlertFlow sürüm 1.0'ı uçtan uca kodlaması için yazıldı. İster kimlikleri (FR-4.x.y, UI-n, IF-n, PERF-n, SEC-n, QA-n, BR-n, OR-n) İsterler Raporu ile birebir aynıdır. Testlerde, PR açıklamalarında ve commit mesajlarında bu kimlikler kullanılır.

## 0. Claude Code için okuma sırası

1. Bölüm 1-3: ürün, kapsam, teknoloji yığını.
2. Bölüm 4-6: mimari, veri modeli, durum makineleri ve hesaplamalar.
3. Uygulayacağın fazın özellikleri (Bölüm 7), API (Bölüm 9), arayüz (Bölüm 10).
4. Bölüm 13'teki kabul senaryoları. Her faz bu senaryolarla kapanır.
5. Bölüm 15'teki çalışma kuralları. Faz 0'da bu bölümden depo köküne `CLAUDE.md` oluştur.

Çelişki olursa öncelik sırası: bu PRD > İsterler Raporu > kendi varsayımın. PRD'de cevabı olmayan ve sonradan değiştirmesi pahalı bir karar çıkarsa dur ve sor. PRD'yi sessizce değiştirme.

## 1. Ürün özeti

AlertFlow, Prometheus Alertmanager ve Zabbix gibi izleme araçlarından webhook ile gelen alarmı olaya dönüştüren web tabanlı bir olay yönetimi ve nöbet bildirim sistemidir. Sistem:

- nöbet takviminden o anki nöbetçiyi bulur, Telegram ve e-posta ile bildirir,
- tanımlı sürede üstlenilmeyen olayı yükseltme kuralına göre bir üst kademeye iletir,
- herkese açık durum sayfasını günceller ve abonelere e-posta gönderir,
- olay kapanınca zaman çizelgesi otomatik dolu bir olay raporu (postmortem) taslağı üretir.

Hedef kitle 5-50 kişilik yazılım ekipleri, hosting firmaları ve ajanslardır. Opsgenie ve Grafana OnCall'un yerine kullanılabilecek, kendi sunucuna kurulan, Türkçe ve basit bir alternatiftir. AlertFlow bir izleme aracı değildir: alarmı üretmez, alarmdan sonrasını yönetir.

Tek kurulum tek şirkete hizmet verir (multi-tenant değil). Arayüz yalnızca Türkçedir.

### 1.1 Aktörler

| Aktör | Tür | Sistemdeki karşılığı |
|---|---|---|
| Sistem Yöneticisi | İnsan, rol `SYSTEM_ADMIN` | Kullanıcı, ekip, servis, nöbet takvimi ve yükseltme kuralı yönetir; olay geçmişini görür. Yalnızca bu role sahip kullanıcı olay üstlenemez (BR-2). |
| Nöbetçi Mühendis | İnsan, rol `ON_CALL_ENGINEER` | Kendi ekibinin servislerindeki olayları üstlenir, günceller, kapatır, rapor yazar. |
| Üst Seviye Yetkili | İnsan, rol `SUPERVISOR` | Kendisine yükseltilen veya herhangi bir olayı üstlenebilir, güncelleyebilir, kapatabilir; olay geçmişini görür. |
| Müşteri | İnsan, hesabı yok | Durum sayfasını görür, e-posta ile durum bildirimlerine abone olur. |
| Harici İzleme Sistemi | Dış sistem | Webhook ile alarm gönderir (Alertmanager veya genel JSON). |
| E-posta Sunucusu | Dış sistem | SMTP (pilotta Brevo). |
| Telegram | Dış sistem | Bot API (bildirim, "Üstlen" düğmesi, hesap bağlama). |

Bir kullanıcıya birden fazla rol atanabilir; yetkileri rollerinin birleşimidir.

### 1.2 Use-case'ler (13)

| No | Use-case | Birincil aktör | İkincil aktör | PRD bölümü | Öncelik | Faz |
|---|---|---|---|---|---|---|
| UC-1 | Alarm İlet | Harici İzleme Sistemi | E-posta Sunucusu, Telegram | 7.2, 7.3 | Yüksek | 1 |
| UC-2 | Olayı Üstlen | Nöbetçi Mühendis, Üst Seviye Yetkili | Telegram | 7.4 | Yüksek | 1 |
| UC-3 | Olay Durumunu Güncelle | Nöbetçi Mühendis, Üst Seviye Yetkili | E-posta Sunucusu | 7.5 | Yüksek | 1 |
| UC-4 | Olayı Kapat | Nöbetçi Mühendis, Üst Seviye Yetkili | E-posta Sunucusu | 7.6 | Yüksek | 1 |
| UC-5 | Olay Raporu Oluştur | Nöbetçi Mühendis, Üst Seviye Yetkili | - | 7.7 | Orta | 2 |
| UC-6 | Olay Geçmişini Görüntüle | Üst Seviye Yetkili, Sistem Yöneticisi | - | 7.8 | Orta | 2 |
| UC-7 | Durum Sayfasını Görüntüle | Müşteri | - | 7.9 | Yüksek | 1 |
| UC-8 | Durum Bildirimlerine Abone Ol | Müşteri | E-posta Sunucusu | 7.10 | Orta | 2 |
| UC-9 | Nöbet Takvimini Yönet | Sistem Yöneticisi | - | 7.11 | Yüksek | 1 |
| UC-10 | Yükseltme Kuralı Tanımla | Sistem Yöneticisi | - | 7.12 | Yüksek | 1 |
| UC-11 | İzlenen Servisi Tanımla | Sistem Yöneticisi | - | 7.13 | Yüksek | 1 |
| UC-12 | Kullanıcıları Yönet | Sistem Yöneticisi | E-posta Sunucusu | 7.14 | Yüksek | 1 |
| UC-13 | Ekipleri Yönet | Sistem Yöneticisi | - | 7.15 | Orta | 1 (temel), 2 |

Nöbetçinin belirlenmesi, bildirimin gönderilmesi ve süre dolunca yükseltme use-case değildir; Alarm İlet ile Olayı Üstlen arasındaki sistem içi adımlardır (Bölüm 6.4, 7.3). Giriş ve Telegram bağlama tüm kullanıcı use-case'lerinin ön koşuludur (Bölüm 7.1).

Not: Olay Geçmişini Görüntüle raporda "Düşük" önceliklidir. Fizibilitedeki başarı ölçütü 13 use-case'in hepsinin çalışmasını istediği için burada "Orta" yapıldı.

## 2. Kapsam

### 2.1 Sürüm 1.0'da olanlar

- Alertmanager (sürüm "4") ve genel JSON webhook ile alarm alma, tekilleştirme, olay açma.
- Haftalık rotasyon ve nöbet takası ile nöbetçi hesabı.
- Telegram ve e-posta bildirimi, 1-5 kademeli otomatik yükseltme, kalıcı (yeniden başlatmaya dayanıklı) zamanlayıcı.
- Olayı Telegram düğmesi, e-posta bağlantısı veya panelden üstlenme.
- Aşama ve etki güncelleme, kamuya açık mesaj, kapatma.
- Herkese açık durum sayfası ve çift onaylı e-posta aboneliği.
- Olay raporu taslağı, yayımlama, PDF.
- Olay geçmişi, ekip bazında MTTA/MTTR, kişi bazında nöbet yükü.
- Kullanıcı, rol, ekip, servis, yükseltme kuralı ve nöbet takvimi yönetimi.
- KVKK aydınlatma metinleri, saklama süreleri, denetim izi.
- Tek Docker Compose dosyasıyla kurulum, HTTPS.

### 2.2 Kapsam dışı (bunları ekleme)

- SMS ve sesli arama, telefon numarası toplama (SEC-14).
- Mobil uygulama (mobil tarayıcı desteklenir).
- Sunucu izleme, metrik toplama.
- Multi-tenant SaaS, ödeme, faturalama.
- Slack, Microsoft Teams, Jira entegrasyonları.
- Yapay zekâ ile alarm gruplama veya kök neden önerisi.
- LDAP/SSO, yüksek erişilebilirlik, cluster.
- Türkçe dışında dil (ama metinler anahtarlı kaynak dosyada tutulur, OR-10).
- Ek C kararları: kaynak alarm çözülünce otomatik kapatma yok (TBD-4), olayı başka kişiye devretme yok (TBD-5), planlı bakımda susturma yok (TBD-6), haftalık dışı rotasyon yok (TBD-7).

### 2.3 Takvim

Dönem haftaları: H1 = 21 Eylül 2026. Bu belgenin tarihi (7 Aralık) H12'nin ilk günüdür.

| Tarih | Hafta | Hedef |
|---|---|---|
| 7-9 Aralık | H12 | Faz 0: iskelet, CI, kimlik doğrulama |
| 9-16 Aralık | H12-H13 | Faz 1: temel akış ve yönetim ekranları, sunucuya ilk kurulum |
| 16-20 Aralık | H13 | Faz 2: rapor, geçmiş, abonelik, parola sıfırlama |
| 20 Aralık | H13 sonu | K4 kilometre taşı: "Yüksek" öncelikli her şey sunucuda çalışır |
| 21-27 Aralık | H14 | Pilot Aşama 1 (ekip içi rotasyon), Faz 3 |
| 28 Aralık-3 Ocak | H15 | Pilot Aşama 2, dönem sonu sunumu |

## 3. Teknoloji yığını

| Katman | Seçim | Not |
|---|---|---|
| Backend dili | Java 21 (LTS) | |
| Backend çatı | Spring Boot 4.1.x | Spring Framework 7, Spring Security 7, Hibernate 7, Jackson 3. Projeyi start.spring.io ile üret. Boot 3 dönemi API'lerini kullanma. |
| Build | Maven, `./mvnw` wrapper ile | |
| Veri erişimi | Spring Data JPA | jsonb için `@JdbcTypeCode(SqlTypes.JSON)` |
| Veritabanı | PostgreSQL 18 | Uygulama tabloları ve Quartz `QRTZ_*` tabloları aynı veritabanında |
| Şema yönetimi | Flyway | `spring-boot-starter-flyway` ve `flyway-database-postgresql` (OR-2) |
| Zamanlayıcı | Quartz 2.5, `spring-boot-starter-quartz` | JDBC job store, bellek içi zamanlayıcı yasak (IF-2) |
| E-posta | Spring Mail + Thymeleaf şablonları | HTML + düz metin parçalı (IF-13) |
| Telegram | Bot API'ye doğrudan HTTP (Spring `RestClient`) | Long polling `getUpdates`, ek kütüphane yok |
| PDF | Apache PDFBox 3 + gömülü Noto Sans | TBD-2 kararı. Türkçe karakterler için font gömülür. |
| İstek sınırı | Bucket4j (bellek içi) | Tek sunucu olduğu için yeterli (IF-16) |
| Önbellek | Caffeine | Durum sayfası yanıtı, Telegram bağlama deneme sayacı |
| API belgesi | springdoc-openapi (Boot 4 ile uyumlu sürüm) | OpenAPI 3, Swagger UI (IF-8) |
| Backend test | JUnit Jupiter, Spring Boot Test, Testcontainers (PostgreSQL), AssertJ, JaCoCo, ArchUnit | |
| Frontend | React 19 + Vite, JavaScript (JSX) | Öneri formunda "JavaScript" yazdığı için TypeScript kullanılmıyor |
| Frontend kütüphaneleri | React Router, TanStack Query, lucide-react | Sade CSS (CSS değişkenleri). UI kiti zorunlu değil. |
| Frontend test | Vitest + React Testing Library | Kritik bileşenler ve yardımcılar için |
| Ters vekil | Nginx 1.28+ ve certbot (Let's Encrypt) | |
| Kurulum | Docker Compose v2 | Prod: nginx, app, db, certbot, backup. Dev: db, mailpit. |
| CI | GitHub Actions, Dependabot, secret scanning | QA-7, SEC-7 |

Kurallar:

- Bağımlılık sürümlerini mümkün olduğunca Spring Boot BOM'u yönetsin. BOM dışındakiler için güncel kararlı sürümü kontrol et, sürüm uydurma.
- GPL, AGPL ve LGPL lisanslı bağımlılık kullanma (OR-6). Her yeni bağımlılığın lisansını `THIRD-PARTY-NOTICES` dosyasına ekle.

## 4. Mimari

```
Harici İzleme Sistemi ──HTTPS webhook──▶ ┌─────────┐   /api/*    ┌──────────────────────┐      ┌───────────────┐
                                         │  Nginx  │───────────▶ │ Spring Boot app :8080│─────▶│ PostgreSQL 18 │
Tarayıcı (panel, /durum, /ustlen) ─HTTPS▶│  :443   │             │ (modüler monolit)    │      │ app + QRTZ_*  │
                                         │ React   │             └──────────┬───────────┘      └───────────────┘
                                         │ statik  │                        ├──▶ Telegram Bot API (sendMessage, getUpdates)
                                         └─────────┘                        └──▶ SMTP 587 STARTTLS (Brevo)
```

Tek sunucuda üç ana kapsayıcı: Nginx (HTTPS, React statik dosyaları, `/api` ters vekili), Spring Boot uygulaması, PostgreSQL. Telegram long polling ve Quartz zamanlayıcı uygulama içinde çalışır; uygulama tek örnek olarak çalışır.

### 4.1 Backend paketleri (QA-8)

```
com.alertflow
├── webhook       Alertmanager ve genel webhook alıcıları, anahtar doğrulama, istek sınırı
├── incident      Incident, Alert, TimelineEntry; tekilleştirme, üstlenme, güncelleme, kapatma, servis durumu
├── oncall        Rotation (sürümlü), ShiftSwap, nöbetçi hesabı, takvim, boşluk tespiti
├── escalation    EscalationPolicy, Quartz işleri, yükseltme durum makinesi
├── notification  Telegram istemcisi ve bot, e-posta gönderimi, şablonlar, Notification, AckToken
├── reporting     IncidentReport, PDF, olay geçmişi, nöbet yükü
├── statuspage    Herkese açık durum API'si, Subscriber
├── admin         User, Team, MonitoredService yönetimi
├── auth          Giriş, oturum, parola, etkinleştirme, Telegram bağlama kodu
└── common        Hata modeli, Clock, denetim izi, retention işi, ortak yardımcılar
```

Kurallar:

- Paketler arasında döngüsel bağımlılık olmayacak (ArchUnit testi, QA-8).
- Bir paket başka paketin repository'sine doğrudan erişmez; o paketin public servis arayüzünü kullanır.
- Döngü riski olan yerlerde Spring application event'i veya arayüz (dependency inversion) kullan. Örnek akış: `incident` olay açınca `IncidentOpenedEvent` yayımlar, `escalation` dinler; `incident` olay üstlenilince `IncidentAcknowledgedEvent` yayımlar, `escalation` işleri iptal eder, `notification` diğer alıcılara bilgi verir.
- Yükseltmeyi başlatan event dinleyicisi senkron çalışır ve olayın kaydedildiği transaction içinde Quartz işini zamanlar. Böylece olay kaydı ile yükseltme işi ya birlikte yazılır ya hiç yazılmaz (SEC-16).

### 4.2 Zaman

- Tüm zaman hesapları enjekte edilen `java.time.Clock` ile yapılır. `LocalDateTime.now()` ve parametresiz `Instant.now()` kullanılmaz.
- Veritabanında `timestamptz`, UTC (OR-1).
- API'de ISO 8601, Europe/Istanbul farkıyla: `2026-12-21T03:14:07+03:00` (IF-10).
- Arayüzde `dd.MM.yyyy HH:mm`, Europe/Istanbul (UI-11, OR-9).
- Hesaplamalarda `ZoneId.of("Europe/Istanbul")` kullan, sabit +03:00 yazma.

### 4.3 Test ve demo için zaman ölçeği

`alertflow.escalation.seconds-per-minute` özelliği (varsayılan `60`) yükseltme bekleme sürelerinin kaç saniyelik "dakika" ile hesaplanacağını belirler. Test profilinde `1` olur: 5 dakikalık bekleme 5 saniye sürer. Sunumda canlı demo için de kullanılır. Bu özellik yalnızca yükseltme ve son kademe tekrar bekleme sürelerini etkiler; token geçerlilik süreleri ve saklama süreleri gerçek zamanlıdır.

### 4.4 Dış arayüzler (İsterler Bölüm 3.2-3.3)

| No | Arayüz | PRD'deki karşılığı |
|---|---|---|
| IF-1 | PostgreSQL 18 (JDBC, Spring Data JPA): tüm uygulama verisi, ham alarm `jsonb` | Bölüm 5 |
| IF-2 | Quartz 2.5 JDBC iş deposu (`QRTZ_*`): yükseltme işleri, gece işleri | 6.5, 11.5 |
| IF-3 | Alertmanager webhook alıcısı, `POST /api/v1/webhooks/alertmanager`, `Authorization: Bearer <servis anahtarı>` | 7.2 |
| IF-4 | Genel webhook alıcısı, `POST /api/v1/webhooks/generic` | 7.2 |
| IF-5 | Telegram Bot API (HTTPS): giden `sendMessage` (satır içi "Üstlen" düğmesi), `editMessageText`, `editMessageReplyMarkup`, `answerCallbackQuery`; gelen `getUpdates` long polling (30 sn) ile `/start`, bağlama kodu, düğme tıklamaları | 7.1, 7.3, 7.4, 16 |
| IF-6 | E-posta Sunucusu (SMTP, Spring Mail): olay bildirimi, abonelik onayı, durum güncellemesi, hesap etkinleştirme, parola sıfırlama, yönetici uyarıları, hatırlatmalar | 7.3, 7.5, 7.10, 7.14 |
| IF-7 | İşletim sistemi ve Docker: gizli bilgiler ortam değişkenlerinden, günlükler stdout'a JSON satırları | 12.2 |
| IF-8 | React istemcisi ile REST API `/api/v1/...`, sözleşme OpenAPI 3 | 9 |
| IF-9 | Tüm dış trafik HTTPS (TLS 1.2/1.3), 80'den 301 yönlendirme, HSTS en az 1 yıl | 12.3 |
| IF-10 | UTF-8 JSON, ISO 8601 zaman damgası saat dilimi farkıyla | 4.2, 9 |
| IF-11 | Hata gövdesi `{"kod", "mesaj", "alanlar"}`, Türkçe mesaj | 7.17 |
| IF-12 | Oturum çerezi HttpOnly, Secure, SameSite=Strict; durum değiştiren isteklerde CSRF | 7.1, 9 |
| IF-13 | E-posta UTF-8, HTML + düz metin, SMTP 587 STARTTLS; konu `[AlertFlow][ÖNEM] Servis adı: olay özeti` | 7.3 |
| IF-14 | Telegram mesajında yalnızca olay numarası, servis, önem, özet, bağlantı ve "Üstlen" düğmesi | 7.3 |
| IF-15 | Bildirimlerde ham alarm gövdesi, IP adresi veya müşteri verisi yok | 7.3 |
| IF-16 | İstek sınırları: webhook anahtar başına 60/dk, abonelik formu IP başına 5/saat, giriş IP başına 10/dk | 7.2, 7.10, 11.2 |

Webhook yanıt kodları: kayıttan sonra 202, geçersiz anahtar 401, şemaya uymayan gövde 400, istek sınırı 429, kayıt başarısız 503.

## 5. Veri modeli

Kod, tablo ve sütun adları İngilizcedir. EA'daki alan sınıf diyagramıyla (İsterler Raporu, Şekil 7 ve Tablo 37) eşleşme:

| EA sınıfı | Kod sınıfı | Tablo |
|---|---|---|
| Kullanici | `User` | `app_user`, `user_role` |
| Rol (enum) | `Role` | `user_role.role` |
| Ekip | `Team` | `team`, `team_member` |
| Servis | `MonitoredService` | `monitored_service` |
| YukseltmeKurali | `EscalationPolicy` | `escalation_policy` |
| YukseltmeKademesi | `EscalationLevel` | `escalation_level`, `escalation_level_target` |
| Rotasyon | `RotationVersion` | `rotation_version`, `rotation_member` |
| NobetTakasi | `ShiftSwap` | `shift_swap` |
| Olay | `Incident` | `incident` |
| Alarm | `Alert` | `alert` |
| ZamanCizelgesiKaydi | `TimelineEntry` | `timeline_entry` |
| Bildirim | `Notification` | `notification` |
| OlayRaporu | `IncidentReport` | `incident_report` |
| Onlem | `ReportAction` | `report_action` |
| Abone | `Subscriber` | `subscriber`, `subscriber_service` |
| DenetimKaydi | `AuditLog` | `audit_log` |
| (diyagramda yok) | `AckToken`, `OneTimeToken`, `TelegramLinkCode` | `ack_token`, `one_time_token`, `telegram_link_code` |

`Service` adı Spring'in `@Service` anotasyonuyla karışmasın diye servis sınıfının adı `MonitoredService`'tir.

### 5.1 Şema taslağı

Aşağıdaki taslağı Flyway `V1__init.sql` olarak yaz. Quartz tabloları için Quartz dağıtımındaki `tables_postgres.sql` içeriğini `V2__quartz.sql` olarak ekle ve `spring.quartz.jdbc.initialize-schema=never` ayarla. Tüm yabancı anahtarlar kısıtla korunur (OR-3).

```sql
-- Kullanıcılar ve roller
create table app_user (
  id                 bigserial primary key,
  first_name         varchar(60)  not null,
  last_name          varchar(60)  not null,
  email              varchar(254) not null,       -- toLowerCase(Locale.ROOT) ile normalize
  password_hash      varchar(100),                -- BCrypt cost 12; etkinleştirme öncesi null
  status             varchar(20)  not null,       -- PENDING_ACTIVATION | ACTIVE | DEACTIVATED | ANONYMIZED
  telegram_chat_id   bigint,
  failed_login_count int          not null default 0,
  locked_until       timestamptz,
  kvkk_accepted_at   timestamptz,
  created_at         timestamptz  not null,
  deactivated_at     timestamptz
);
create unique index ux_app_user_email on app_user(email);

create table user_role (
  user_id bigint      not null references app_user(id),
  role    varchar(30) not null,                   -- SYSTEM_ADMIN | ON_CALL_ENGINEER | SUPERVISOR
  primary key (user_id, role)
);

-- Ekipler
create table team (
  id         bigserial primary key,
  name       varchar(50) not null unique,
  created_at timestamptz not null
);
create table team_member (
  team_id bigint not null references team(id),
  user_id bigint not null references app_user(id),
  primary key (team_id, user_id)
);

-- İzlenen servisler
create table monitored_service (
  id                  bigserial primary key,
  name                varchar(60)  not null unique,
  description         varchar(500),
  team_id             bigint       not null references team(id),
  integration_type    varchar(20)  not null,       -- ALERTMANAGER | GENERIC
  show_on_status_page boolean      not null,
  key_hash            char(64)     not null unique, -- webhook anahtarının SHA-256 hex özeti
  key_hint            varchar(12)  not null,        -- anahtarın ilk 7 karakteri, yalnızca gösterim
  active              boolean      not null default true,
  status              varchar(30)  not null default 'OPERATIONAL',
  created_at          timestamptz  not null
);

-- Yükseltme kuralı
create table escalation_policy (
  id                       bigserial primary key,
  service_id               bigint not null unique references monitored_service(id),
  final_level_repeat_count int    not null check (final_level_repeat_count between 0 and 5),
  updated_at               timestamptz not null
);
create table escalation_level (
  id           bigserial primary key,
  policy_id    bigint not null references escalation_policy(id) on delete cascade,
  position     int    not null check (position between 1 and 5),
  wait_minutes int    not null check (wait_minutes between 1 and 60),
  unique (policy_id, position)
);
create table escalation_level_target (               -- position 1 için satır olmaz: hedef her zaman ekip nöbetçisi
  level_id bigint not null references escalation_level(id) on delete cascade,
  user_id  bigint not null references app_user(id),
  primary key (level_id, user_id)
);

-- Nöbet: rotasyon sürümleri değiştirilmez, yeni sürüm eklenir (FR-4.11.9)
create table rotation_version (
  id             bigserial primary key,
  team_id        bigint   not null references team(id),
  handover_day   smallint not null check (handover_day between 1 and 7),  -- ISO: 1 = Pazartesi
  handover_time  time     not null,                                       -- Europe/Istanbul yerel saati
  start_date     date     not null,                                       -- handover_day ile aynı gün olmalı
  effective_from timestamptz not null,
  effective_to   timestamptz,                                             -- null = geçerli sürüm
  created_by     bigint references app_user(id)
);
create unique index ux_rotation_current on rotation_version(team_id) where effective_to is null;
create table rotation_member (
  rotation_version_id bigint not null references rotation_version(id),
  position            int    not null,
  user_id             bigint references app_user(id),   -- 1 yıl sonra anonimleştirmede null olabilir
  primary key (rotation_version_id, position)
);
create table shift_swap (
  id                  bigserial primary key,
  team_id             bigint      not null references team(id),
  starts_at           timestamptz not null,
  ends_at             timestamptz not null,
  replacement_user_id bigint      references app_user(id),
  created_by          bigint      references app_user(id),
  created_at          timestamptz not null,
  check (ends_at > starts_at)
);

-- Olaylar
create sequence incident_number_seq;
create table incident (
  id                  bigserial primary key,
  number              bigint       not null unique,     -- gösterim: "OLY-" || number (FR-4.2.8)
  service_id          bigint       not null references monitored_service(id),
  title               varchar(200) not null,
  severity            varchar(10)  not null,            -- CRITICAL | WARNING | INFO
  status              varchar(20)  not null,            -- TRIGGERED | ACKNOWLEDGED | INVESTIGATING | IDENTIFIED | MONITORING | RESOLVED
  impact              varchar(30),                      -- DEGRADED_PERFORMANCE | PARTIAL_OUTAGE | MAJOR_OUTAGE | null
  fingerprint         varchar(200) not null,
  source              varchar(20)  not null,            -- ALERTMANAGER | GENERIC
  alert_count         int          not null default 1,
  current_level       int,                              -- son bildirilen kademe
  escalation_stopped  boolean      not null default false,
  unanswered          boolean      not null default false,
  policy_snapshot     jsonb,                            -- FR-4.3.11
  opened_at           timestamptz  not null,
  acknowledged_at     timestamptz,
  acknowledged_by     bigint references app_user(id),
  resolved_at         timestamptz,
  resolved_by         bigint references app_user(id),
  resolution_note     varchar(2000),
  source_resolved_at  timestamptz,
  report_reminder_sent boolean     not null default false
);
-- Kapatılmamış olaylarda aynı servis + parmak izi tek olur. Eşzamanlı tekrar alarmlarında yarışı da çözer (FR-4.2.6, BR-6, OR-4).
create unique index ux_incident_open_fingerprint on incident(service_id, fingerprint) where status <> 'RESOLVED';
create index ix_incident_opened_at on incident(opened_at desc);
create index ix_incident_status on incident(status);

create table alert (
  id          bigserial primary key,
  service_id  bigint       not null references monitored_service(id),
  incident_id bigint       references incident(id),
  source      varchar(20)  not null,
  status      varchar(10)  not null,                    -- FIRING | RESOLVED
  severity    varchar(10)  not null,
  fingerprint varchar(200) not null,
  raw_body    jsonb        not null,                    -- FR-4.2.4, OR-3
  received_at timestamptz  not null
);
create index ix_alert_incident on alert(incident_id);
create index ix_alert_received_at on alert(received_at);

create table timeline_entry (
  id             bigserial primary key,
  incident_id    bigint       not null references incident(id),
  occurred_at    timestamptz  not null,
  type           varchar(40)  not null,                 -- Bölüm 6.6
  description    varchar(2000) not null,                -- iç metin; durum sayfasında gösterilmez
  actor_user_id  bigint references app_user(id),
  stage          varchar(20),
  public_message varchar(500)
);
create index ix_timeline_incident on timeline_entry(incident_id, occurred_at);

create table notification (
  id                  bigserial primary key,
  incident_id         bigint      not null references incident(id),
  user_id             bigint      not null references app_user(id),
  channel             varchar(10) not null,             -- TELEGRAM | EMAIL
  purpose             varchar(20) not null,             -- ESCALATION | ACK_INFO
  level               int         not null default 0,
  attempt             int         not null default 0,
  status              varchar(10) not null,             -- PENDING | SENT | FAILED
  error               varchar(500),
  telegram_message_id bigint,
  created_at          timestamptz not null,
  sent_at             timestamptz,
  unique (incident_id, user_id, channel, purpose, level, attempt)   -- FR-4.3.5, SEC-17
);

create table ack_token (
  id          uuid        primary key,
  incident_id bigint      not null references incident(id),
  user_id     bigint      not null references app_user(id),
  expires_at  timestamptz not null,
  used_at     timestamptz
);

-- Olay raporu
create table incident_report (
  id           bigserial primary key,
  incident_id  bigint      not null unique references incident(id),
  status       varchar(10) not null,                    -- DRAFT | PUBLISHED
  summary      text,
  root_cause   text,
  impact       text,
  created_by   bigint references app_user(id),
  created_at   timestamptz not null,
  updated_at   timestamptz not null,
  published_at timestamptz,
  published_by bigint references app_user(id)
);
create table report_action (
  id            bigserial primary key,
  report_id     bigint       not null references incident_report(id) on delete cascade,
  position      int          not null,
  description   varchar(500) not null,
  owner_user_id bigint references app_user(id),
  due_date      date
);

-- Durum sayfası aboneleri
create table subscriber (
  id                     bigserial primary key,
  email                  varchar(254) not null unique,
  all_services           boolean      not null,
  confirmed              boolean      not null default false,
  pending_selection      jsonb,                         -- zaten aboneyse yeni seçim onaya kadar burada (4.10-A2)
  confirm_token_hash     char(64),
  confirm_expires_at     timestamptz,
  unsubscribe_token_hash char(64) not null unique,
  kvkk_accepted_at       timestamptz not null,
  created_at             timestamptz not null,
  confirmed_at           timestamptz
);
create table subscriber_service (
  subscriber_id bigint not null references subscriber(id) on delete cascade,
  service_id    bigint not null references monitored_service(id),
  primary key (subscriber_id, service_id)
);

-- Tek kullanımlık bağlantılar ve Telegram bağlama
create table one_time_token (
  id         bigserial primary key,
  user_id    bigint      not null references app_user(id),
  purpose    varchar(20) not null,                      -- ACTIVATION | PASSWORD_RESET
  token_hash char(64)    not null unique,
  expires_at timestamptz not null,
  used_at    timestamptz,
  created_at timestamptz not null
);
create table telegram_link_code (
  user_id    bigint      primary key references app_user(id),
  code_hash  char(64)    not null,
  expires_at timestamptz not null
);

-- Denetim izi (SEC-9). Uygulama arayüzünden değiştirilemez, silinmez.
create table audit_log (
  id          bigserial primary key,
  occurred_at timestamptz not null,
  user_id     bigint references app_user(id),
  ip          varchar(45),
  action      varchar(50) not null,
  target_type varchar(30),
  target_id   varchar(50),
  details     jsonb
);
create index ix_audit_occurred_at on audit_log(occurred_at);
```

`policy_snapshot` biçimi:

```json
{
  "finalLevelRepeatCount": 3,
  "levels": [
    { "position": 1, "waitMinutes": 5, "target": "ON_CALL" },
    { "position": 2, "waitMinutes": 5, "targetUserIds": [4, 7] }
  ]
}
```

Denetim izi `action` değerleri en az şunları kapsar: `LOGIN_SUCCESS`, `LOGIN_FAILED`, `LOGOUT`, `ACCOUNT_LOCKED`, `ACCESS_DENIED`, `WEBHOOK_AUTH_FAILED`, `INCIDENT_ACKNOWLEDGED`, `INCIDENT_UPDATED`, `INCIDENT_RESOLVED`, `REPORT_PUBLISHED`, `USER_CREATED`, `USER_UPDATED`, `USER_DEACTIVATED`, `TEAM_CHANGED`, `SERVICE_CHANGED`, `SERVICE_KEY_ROTATED`, `POLICY_CHANGED`, `ROTATION_CHANGED`, `SWAP_CREATED`, `SWAP_DELETED`, `TELEGRAM_LINKED`, `TELEGRAM_UNLINKED`.

## 6. Durum makineleri ve hesaplamalar

### 6.1 Olay yaşam döngüsü (BR-3)

```
TRIGGERED ──acknowledge──▶ ACKNOWLEDGED ──update──▶ INVESTIGATING ⇄ IDENTIFIED ⇄ MONITORING
                                │                          │
                                └──────────close───────────┴──────▶ RESOLVED (geri açılmaz)
```

| Komut | İzin verilen başlangıç durumları | Sonuç | Kim yapabilir |
|---|---|---|---|
| acknowledge | TRIGGERED | ACKNOWLEDGED | FR-4.4.8 (Bölüm 7.4) |
| update | ACKNOWLEDGED, INVESTIGATING, IDENTIFIED, MONITORING | INVESTIGATING, IDENTIFIED veya MONITORING | Olayı üstlenen kişi veya SUPERVISOR |
| close | ACKNOWLEDGED, INVESTIGATING, IDENTIFIED, MONITORING | RESOLVED | Olayı üstlenen kişi veya SUPERVISOR |

`unanswered` ayrı bir bayraktır. Son kademede de üstlenilmeyen olay TRIGGERED kalır ve hâlâ üstlenilebilir; arayüzde "Yanıtsız" rozetiyle gösterilir.

### 6.2 Enum değerleri ve Türkçe etiketleri

| Enum | Değer | Arayüz etiketi |
|---|---|---|
| Severity | CRITICAL / WARNING / INFO | Kritik / Uyarı / Bilgi |
| IncidentStatus | TRIGGERED / ACKNOWLEDGED / INVESTIGATING / IDENTIFIED / MONITORING / RESOLVED | Tetiklendi / Üstlenildi / İnceleniyor / Neden Belirlendi / İzleniyor / Kapatıldı |
| Impact ve servis durumu | OPERATIONAL / DEGRADED_PERFORMANCE / PARTIAL_OUTAGE / MAJOR_OUTAGE | Çalışıyor / Performans Sorunu / Kısmi Kesinti / Büyük Kesinti |
| Role | SYSTEM_ADMIN / ON_CALL_ENGINEER / SUPERVISOR | Sistem Yöneticisi / Nöbetçi Mühendis / Üst Seviye Yetkili |
| UserStatus | PENDING_ACTIVATION / ACTIVE / DEACTIVATED / ANONYMIZED | Etkinleştirme bekliyor / Aktif / Kapatıldı / Silinmiş kullanıcı |
| ReportStatus | DRAFT / PUBLISHED | Taslak / Yayımlandı |

Büyük harfli önem etiketleri (Telegram ve e-posta konusu için) sabit metindir: `KRİTİK`, `UYARI`, `BİLGİ`. `toUpperCase()` ile üretme.

Durum sayfasında kamuya açık aşama adı: TRIGGERED ve ACKNOWLEDGED için "Sorun tespit edildi", diğerleri kendi etiketiyle.

### 6.3 Servis durumu (BR-9)

- Olay açılırken impact önem derecesinden atanır: CRITICAL → MAJOR_OUTAGE, WARNING → DEGRADED_PERFORMANCE, INFO → null.
- Impact, olay güncellemesinde değiştirilebilir (FR-4.5.6).
- Servis durumu = servisin RESOLVED olmayan olaylarının en ağır impact'i. Ağırlık sırası MAJOR_OUTAGE > PARTIAL_OUTAGE > DEGRADED_PERFORMANCE. Açık olay yoksa veya hepsinin impact'i null ise OPERATIONAL.
- Olay açılışı, impact değişikliği ve kapanışta yeniden hesapla, `monitored_service.status` alanına yaz.

### 6.4 Nöbetçi hesabı (FR-4.3.1, FR-4.11.x, BR-12)

```
onCall(team, t):
  swap = team'in starts_at <= t < ends_at olan takası
  if swap varsa ve replacement aktifse: return swap.replacement
  v = team'in effective_from <= t < coalesce(effective_to, ∞) olan rotation_version'ı
  if v yoksa veya üyesi yoksa: return null
  H0 = ZonedDateTime.of(v.start_date, v.handover_time, Europe/Istanbul)
  if t < H0: return null
  k = H0 ile t arasındaki tam hafta sayısı
  user = v.members[k mod n]
  return user aktifse user, değilse null
```

- Rotasyon düzenlemesi mevcut satırı değiştirmez: eski sürümün `effective_to = now`, yeni sürümün `effective_from = now` olur. Böylece geçmiş nöbet kayıtları değişmez (FR-4.11.9) ve nöbet yükü geçmişe dönük doğru hesaplanır.
- Başlangıç tarihinin haftanın günü devir günüyle aynı olmalı. Formda yalnızca o günler seçilebilir.
- Başlamış takas (starts_at < now) silinemez ve değiştirilemez. Gelecekteki takas silinebilir.
- Aynı ekipte zaman aralığı çakışan iki takas olamaz.
- 4 haftalık takvim (FR-4.11.5): now'dan itibaren 4 hafta için `[{startsAt, endsAt, userId, userName, source: ROTATION|SWAP}]` listesi.
- Boşluk tespiti (FR-4.11.6, 4.11-A4, 4.15-A1): aynı fonksiyonla önümüzdeki 4 haftayı tara, nöbetçisiz aralıkları birleştirip döndür. Kaydetmeden önce, değişiklik uygulanmış haliyle hesapla.
- Nöbet yükü (FR-4.8.5): seçilen aralıkta her kişi için toplam nöbet saati (sürümler ve takaslarla), aldığı yükseltme bildirimi sayısı (ESCALATION amaçlı, SENT durumlu; aynı olay, kademe ve deneme için kanal sayısından bağımsız 1 sayılır), bunların 00:00-07:00 (Europe/Istanbul) arasında olanların sayısı.

### 6.5 Yükseltme durum makinesi (FR-4.3.x, İsterler Ek B.3)

Her olay için Quartz işleri `incident-{id}` grubunda tutulur. İptal etmek bu gruptaki tüm işleri silmektir (FR-4.4.6, FR-4.6.7, FR-4.2.10). Job data yalnızca sayılardan oluşur: `incidentId`, `level`, `attempt`. Entity saklanmaz.

```
Olay açıldı (severity != INFO):                            # FR-4.2.11: INFO'da hiçbiri yapılmaz
  incident.policy_snapshot = servisin geçerli kuralının kopyası   # FR-4.3.11, BR-5
  schedule EscalationJob(incident, level=1, attempt=0) at now      # olay kaydıyla aynı transaction

EscalationJob(incident, level, attempt):
  if incident.status != TRIGGERED or incident.escalation_stopped: return
  L = snapshot'taki kademe sayısı
  recipients = level == 1 ? [onCall(service.team, now)] : snapshot.levels[level].targetUserIds (aktif olanlar)
  if recipients boşsa:
     timeline LEVEL_SKIPPED
     if level == 1: Sistem Yöneticilerine "Nöbet takviminde boşluk" e-postası   # FR-4.3.6
     else:          Sistem Yöneticilerine "Bildirilecek kimse yok: Kademe {level}" e-postası
     if level < L: EscalationJob(incident, level+1, 0) hemen çalıştır
     else:         markUnanswered(incident)
     return
  notify(recipients, incident, level, attempt)            # Bölüm 6.6
  incident.current_level = level
  if level > 1 and attempt == 0: timeline ESCALATED "Yükseltildi: Kademe {level}"   # FR-4.3.4
  wait = snapshot.levels[level].waitMinutes × secondsPerMinute
  if level < L:                                   schedule EscalationJob(incident, level+1, 0) at now+wait
  elif attempt < snapshot.finalLevelRepeatCount:  schedule EscalationJob(incident, L, attempt+1) at now+wait   # FR-4.3.7
  else:                                           schedule FinalizeUnansweredJob(incident) at now+wait

FinalizeUnansweredJob(incident):
  if incident.status == TRIGGERED and not escalation_stopped:
     markUnanswered(incident)

markUnanswered(incident):
  incident.unanswered = true; timeline MARKED_UNANSWERED; Sistem Yöneticilerine "Yanıtsız olay" e-postası
```

- Trigger'lar `withMisfireHandlingInstructionFireNow()` ile kurulur. Uygulama kapalıyken zamanı geçen işler açılıştan sonra en geç 30 saniye içinde çalışır (FR-4.3.10). Quartz `startup-delay` 0 kalsın.
- İşler idempotent olmalı. Aynı (olay, kademe, deneme) iki kez çalışsa bile `notification` tablosundaki unique kısıt ikinci gönderimi engeller (FR-4.3.5, SEC-17).
- Quartz ayarları: `spring.quartz.job-store-type=jdbc`, `org.quartz.jobStore.driverDelegateClass=org.quartz.impl.jdbcjobstore.PostgreSQLDelegate`, `isClustered=false`.
- Yükseltme bildirimi yalnızca kuralın o anki kademesindeki kişilere gider.

### 6.6 Bildirim gönderimi

- Her alıcı için: Telegram'ı bağlıysa Telegram mesajı, her durumda e-posta (FR-4.3.2). Telegram yapılandırılmamışsa (`TELEGRAM_BOT_TOKEN` boş) yalnızca e-posta.
- Önce `notification` satırları PENDING olarak yazılır, sonra gönderim yapılır ve satır SENT veya FAILED olur. Gönderim sırasında veritabanı transaction'ı açık tutulmaz.
- Telegram hatası: 10, 30 ve 60 saniye sonra en fazla 3 kez yeniden dene (FR-4.3.8). Yeniden denemeler kalıcı olsun diye tek seferlik Quartz işi (`TelegramRetryJob`) kullan. E-posta gönderimi bundan etkilenmez.
- SMTP hatası: 60 saniye sonra 1 kez yeniden dene, sonra FAILED.
- Her bildirimin alıcısı, kanalı, zamanı ve sonucu zaman çizelgesine yazılır (FR-4.3.9). Örnek: "Bildirim gönderildi: E. Kaya (Telegram, e-posta)", "Bildirim başarısız: E. Kaya (Telegram)".
- Bir alıcıya hiçbir kanaldan ulaşılamadıysa timeline `RECIPIENT_UNREACHABLE` (4.3-A4). Yükseltme sayacı normal işler.
- Her yükseltme bildirimi için alıcıya özel bir ack token üretilir (6.7). Aynı token hem Telegram düğmesinde hem e-posta bağlantısında kullanılır.

Zaman çizelgesi türleri (`timeline_entry.type`): `ALERT_RECEIVED`, `ALERT_REPEATED`, `ALERT_RESOLVED`, `NOTIFICATION_SENT`, `NOTIFICATION_FAILED`, `RECIPIENT_UNREACHABLE`, `LEVEL_SKIPPED`, `ESCALATED`, `ACKNOWLEDGED`, `STAGE_CHANGED`, `IMPACT_CHANGED`, `MARKED_UNANSWERED`, `RESOLVED`.

### 6.7 Üstlenme anahtarı (FR-4.4.3, SEC-6)

- `ack_token` satırı: rastgele UUID, olay, kullanıcı, `expires_at = now + 60 dk`, `used_at`.
- Dışarı verilen değer: `base64url(uuid'nin 16 baytı)` + `.` + `base64url(HMAC-SHA256(APP_SIGNING_SECRET, uuid|incidentId|userId|expiresEpochSeconds)'in ilk 16 baytı)`. Toplam 45 karakter.
- Telegram `callback_data` = `ack:` + token = 49 bayt. Telegram'ın sınırı 64 bayttır; daha uzun bir değer kullanma.
- Doğrulama sırası: biçim, imza (`MessageDigest.isEqual` ile sabit zamanlı), satır var mı, süre, `used_at` boş mu, olay durumu. Telegram'da ek olarak callback'i gönderen `from.id`, token sahibinin `telegram_chat_id` değeriyle aynı olmalı.
- Başarılı veya başarısız (olay zaten üstlenilmiş) her kullanımda `used_at` dolar. Tek kullanımlıktır.

### 6.8 Diğer tek kullanımlık değerler (BR-16)

| Değer | Geçerlilik | Biçim |
|---|---|---|
| Üstlenme anahtarı | 60 dk | 6.7 |
| Telegram bağlama kodu | 10 dk | 6 haneli sayı, `SecureRandom` |
| Parola sıfırlama bağlantısı | 30 dk | 32 bayt rastgele, base64url; veritabanında SHA-256 özeti |
| Abonelik onay bağlantısı | 24 saat | Aynı |
| Hesap etkinleştirme bağlantısı | 48 saat | Aynı |
| Abonelikten çıkma bağlantısı | Süresiz | Aynı |

## 7. Özellikler ve fonksiyonel isterler

Her özellikte akış özeti, isterler ve uygulama notları var. Uç noktaların tam listesi Bölüm 9'dadır. İster metinleri İsterler Raporu'ndan kısaltılmıştır; sayılar ve sınırlar aynıdır.

### 7.1 Ortak: giriş, yetkilendirme, Telegram bağlama (Yüksek, Faz 0-1)

İsterler:

- FR-4.1.1 Panel kullanıcısı e-posta ve parolayla doğrulanır.
- FR-4.1.2 Aynı hesaba 5 ardışık başarısız denemeden sonra hesap 15 dk kilitlenir.
- FR-4.1.3 30 dk işlem yapılmayan oturum sonlanır.
- FR-4.1.4 "Parolamı unuttum" isteğinde kayıtlı adrese 30 dk geçerli, tek kullanımlık sıfırlama bağlantısı gider.
- FR-4.1.5 Sıfırlama isteğine adres kayıtlı olsun olmasın aynı yanıt verilir.
- FR-4.1.6 Her API isteğinde rol yetkisi doğrulanır, yetkisiz istek 403 ile reddedilir.
- FR-4.1.7 Telegram bağlama için 10 dk geçerli 6 haneli kod üretilir.
- FR-4.1.8 Botta doğru kod girilince Telegram sohbet kimliği hesaba kaydedilir.
- FR-4.1.9 Paneldeki "Bağlantıyı Kaldır" veya botta `/ayril` sohbet kimliğini siler.
- FR-4.1.10 Telegram'ı bağlı olmayan kullanıcıya bildirim yalnızca e-postayla gider, panelde "Telegram bağlı değil" uyarısı görünür.

Uygulama notları:

- Giriş JSON ile `POST /api/v1/auth/login`. Spring Security oturumu, session fixation koruması açık. Hatalı girişte hangi alanın yanlış olduğu söylenmez: "E-posta veya parola hatalı." (4.1-A2).
- Kilitli hesapta doğru parola da reddedilir, mesaj: "Hesap geçici olarak kilitlendi. 15 dakika sonra tekrar deneyin." Başarılı girişte sayaç sıfırlanır.
- Oturum çerezi HttpOnly, Secure (prod), SameSite=Strict; CSRF koruması açık (IF-12). `server.servlet.session.timeout=30m`.
- Yetkisiz sayfa veya istek: 403, arayüzde "Bu sayfayı görüntüleme yetkiniz yok", denetim izine `ACCESS_DENIED` (4.1-A3).
- Kapatılmış (DEACTIVATED) kullanıcının açık oturumları geçersiz olur; her istekte kullanıcı durumu kontrol edilir.
- İlk kurulum: veritabanında hiç kullanıcı yoksa açılışta `INITIAL_ADMIN_EMAIL` ve `INITIAL_ADMIN_PASSWORD` ortam değişkenlerinden ACTIVE bir SYSTEM_ADMIN oluşturulur. Parola politikası (FR-4.14.3) burada da geçerlidir.

Telegram bağlama akışı:

1. "Hesabım" ekranında "Telegram'ı Bağla": sistem bot bağlantısını (`https://t.me/<bot_kullanıcı_adı>`) ve 10 dk geçerli 6 haneli kodu gösterir. Yeni kod eskisini geçersiz kılar.
2. Kullanıcı botu açar, `/start` yazar; bot "AlertFlow'a hoş geldiniz. Paneldeki 6 haneli bağlama kodunu gönderin." der.
3. Kullanıcı kodu gönderir; sistem sohbet kimliğini kaydeder, botta "Telegram bağlandı." yazar, panel bir sonraki yoklamada "Telegram bağlandı" gösterir.

- Hatalı veya süresi dolmuş kod: "Kod geçersiz veya süresi dolmuş. Panelden yeni kod alın." (4.1-A1). Bot hatalı kodun hangi kullanıcıya ait olduğunu bilemediği için deneme sayacı sohbet bazındadır: aynı sohbetten 5 hatalı denemeden sonra o sohbetten gelen kodlar 10 dk reddedilir.
- Bot komutları: `/start`, `/yardim` (bağlama adımları ve komutlar), `/ayril` (bağlantıyı kaldırır). Bot yalnızca özel sohbetlere yanıt verir.
- Bot yalnızca kendisini başlatan kullanıcılara ve yalnızca olay ve nöbet bildirimi gönderir (OR-7).

### 7.2 Alarm İlet: alarmı alma ve olay açma (UC-1, Yüksek, Faz 1)

İsterler:

- FR-4.2.1 Alertmanager biçimi (sürüm "4") `POST /api/v1/webhooks/alertmanager` adresinden kabul edilir.
- FR-4.2.2 Genel biçim (IF-4) `POST /api/v1/webhooks/generic` adresinden kabul edilir.
- FR-4.2.3 Bearer anahtarı, aktif bir servisin kayıtlı anahtar özetiyle eşleştirilerek doğrulanır.
- FR-4.2.4 Ham alarm gövdesi alınma zamanıyla kaydedilmeden 202 dönülmez.
- FR-4.2.5 Alertmanager'da her alarm `fingerprint`, genel biçimde `dedupKey` ile tekilleştirilir.
- FR-4.2.6 Aynı serviste aynı parmak izli kapatılmamış olay yoksa TRIGGERED durumunda yeni olay açılır.
- FR-4.2.7 Kapatılmamış olayla eşleşen tekrar alarmı o olaya eklenir, yeni bildirim gitmez.
- FR-4.2.8 Her olaya "OLY-" önekli, sıralı artan numara verilir.
- FR-4.2.9 Başlık Alertmanager'da `annotations.summary` (yoksa `labels.alertname`), genel biçimde `title` alanından alınır.
- FR-4.2.10 "resolved" alarm eşleşen olayın zaman çizelgesine eklenir; olay üstlenilmemişse bekleyen yükseltme işleri iptal edilir.
- FR-4.2.11 Önem derecesi INFO olan alarmda bildirim gönderilmez, yükseltme başlatılmaz.
- FR-4.2.12 Geçersiz anahtarlı istek 401 ile reddedilir, IP adresi ve zaman güvenlik günlüğüne yazılır.
- FR-4.2.13 (öneri, İsterler Raporu'na eklenmeli) Şemaya uymayan gövde, eksik veya hatalı alanları listeleyen 400 yanıtıyla reddedilir (4.2-A5).

Alertmanager isteği (IF-3) örneği:

```json
{
  "version": "4",
  "groupKey": "{}:{alertname=\"HighLatency\"}",
  "status": "firing",
  "receiver": "alertflow",
  "groupLabels": { "alertname": "HighLatency" },
  "commonLabels": { "alertname": "HighLatency", "severity": "critical" },
  "commonAnnotations": { "summary": "Yanıt süresi yüksek" },
  "externalURL": "http://alertmanager:9093",
  "alerts": [
    {
      "status": "firing",
      "labels": { "alertname": "HighLatency", "severity": "critical", "instance": "api-1:8080" },
      "annotations": { "summary": "Yanıt süresi yüksek", "description": "p95 > 2s, son 5 dakika" },
      "startsAt": "2026-12-21T00:14:00Z",
      "endsAt": "0001-01-01T00:00:00Z",
      "generatorURL": "http://prometheus:9090/graph?g0.expr=...",
      "fingerprint": "c4f1e2a9b7d3"
    }
  ]
}
```

Alan eşlemesi:

| Alan | Alertmanager | Genel biçim |
|---|---|---|
| Parmak izi | `alerts[].fingerprint` (zorunlu) | `dedupKey` (zorunlu, en fazla 200 karakter) |
| Başlık | `alerts[].annotations.summary`, yoksa `alerts[].labels.alertname`; 200 karaktere kırpılır | `title` (zorunlu, en fazla 200 karakter) |
| Önem | `alerts[].labels.severity`: `critical` → CRITICAL, `warning` → WARNING, `info` → INFO; yoksa veya başka bir değerse WARNING | `severity` (zorunlu): `critical`, `warning`, `info` |
| Durum | `alerts[].status`, yoksa üst `status`: `firing` / `resolved` | `status` (zorunlu): `firing` / `resolved` |
| Açıklama | `alerts[].annotations.description` | `description` (isteğe bağlı, en fazla 2000 karakter) |

Genel biçim örneği:

```json
{ "dedupKey": "disk-db1", "title": "Disk doluluk %90", "severity": "warning", "status": "firing", "description": "db1 /var %90" }
```

İşleme sırası (tek transaction):

1. `Authorization: Bearer <anahtar>` başlığını oku, SHA-256 özetini al, aktif servisi bul. Bulunamazsa veya servis pasifse 401; denetim izine `WEBHOOK_AUTH_FAILED` (IP, zaman) (FR-4.2.12, FR-4.13.4, FR-4.13.7). Webhook adresi ile servisin entegrasyon türü uyuşmasa da isteği kabul et.
2. İstek sınırı: anahtar başına dakikada 60 istek, aşılırsa 429 (IF-16).
3. Şema doğrulaması, hata varsa 400 ve IF-11 gövdesi (FR-4.2.13).
4. Alertmanager isteğindeki her `alerts[]` elemanını ayrı alarm olarak işle. `alert.raw_body` = o eleman + üst seviyeden `receiver`, `groupKey`, `externalURL`. Genel biçimde tüm gövde.
5. `firing` alarm:
   - Aynı servis ve parmak iziyle RESOLVED olmayan olay varsa: `alert_count + 1`, timeline `ALERT_REPEATED` "Tekrar alarm alındı (toplam N)", bildirim yok (FR-4.2.7, 4.2-A1).
   - Yoksa yeni olay: numara `incident_number_seq`'ten, durum TRIGGERED, impact önemden (6.3), timeline `ALERT_RECEIVED` "Alarm alındı (Alertmanager)". Servis durumunu yeniden hesapla (6.3). Önem INFO değilse yükseltmeyi başlat (6.5).
   - Eşzamanlı iki istek aynı olayı açmaya çalışırsa `ux_incident_open_fingerprint` ihlali olur. Bunu yakala ve tekrar alarmı olarak işle.
6. `resolved` alarm: eşleşen açık olay varsa timeline `ALERT_RESOLVED` "Kaynak alarm çözüldü", `source_resolved_at` dolar; olay TRIGGERED ise `escalation_stopped = true` ve olayın Quartz işleri silinir (FR-4.2.10, 4.2-A2). Olay açık kalır, kapatma kararı mühendistedir. Eşleşen olay yoksa alarm `incident_id` boş olarak saklanır.
7. Commit, ardından `202 Accepted` ve `{"receivedAlerts": n}`.
8. Veritabanına yazılamazsa 503 döner; Alertmanager isteği kendisi yeniden dener (4.2-A6).

PERF-1 ölçümü için JSON günlüğe `alert.received` (incidentId, zaman) ve `notification.sent` (incidentId, kanal, zaman) olaylarını yaz.

### 7.3 Otomatik yükseltme ve bildirim (sistem özelliği, Yüksek, Faz 1)

Durum makinesi Bölüm 6.5'te, gönderim kuralları 6.6'da.

İsterler:

- FR-4.3.1 Kritik veya Uyarı önemli olay açılınca servisin ekibinde o an nöbette olan kullanıcı takaslar dahil belirlenir.
- FR-4.3.2 Bildirilecek her kişiye Telegram bağlıysa Telegram, her durumda e-posta gider.
- FR-4.3.3 Her kademe için bir Quartz işi veritabanı tabanlı iş deposuna, kademenin bekleme süresi sonrasına zamanlanır.
- FR-4.3.4 İş tetiklendiğinde olay hâlâ TRIGGERED ise sonraki kademeye yükseltilir ve o kademenin kişileri bildirilir.
- FR-4.3.5 Aynı olay, kademe ve deneme numarası için bir kişiye birden fazla bildirim gitmez.
- FR-4.3.6 Nöbetçi yokken açılan olayda Kademe 1 atlanır, Sistem Yöneticilerine e-posta gider.
- FR-4.3.7 Son kademede üstlenilmeyen olay için kuraldaki tekrar sayısı kadar yeniden bildirim gider, sonra olay "Yanıtsız" işaretlenir.
- FR-4.3.8 Başarısız Telegram gönderimi 10, 30 ve 60 sn sonra en fazla 3 kez yeniden denenir.
- FR-4.3.9 Her bildirimin alıcısı, kanalı, zamanı ve sonucu zaman çizelgesine yazılır.
- FR-4.3.10 Yeniden başlatma sırasında zamanı geçen işler açılıştan sonra en fazla 30 sn içinde çalışır.
- FR-4.3.11 Olay açıldığı andaki yükseltme kuralının kopyası olayla saklanır, olay bu kopyaya göre yükseltilir.

Telegram mesajı (IF-14: bunlar dışında veri yok):

```
[KRİTİK] OLY-142
Sipariş API
Yanıt süresi yüksek
Açılış: 21.12.2026 03:14
Olayı görüntüle: https://<alan-adı>/olaylar/142
```

Altında tek bir satır içi düğme: "Üstlen" (`callback_data = ack:<token>`).

Olay e-postası:

- Konu (IF-13): `[AlertFlow][KRİTİK] Sipariş API: Yanıt süresi yüksek`
- Gövde: olay numarası, servis, önem, başlık, açılış zamanı, kademe; "Olayı Üstlen" düğmesi (`<APP_BASE_URL>/ustlen?t=<token>`) ve panel bağlantısı. Ham alarm gövdesi, IP adresi veya müşteri verisi yok (IF-15).
- UTF-8, HTML ve düz metin parçalı, SMTP 587 STARTTLS.

Sistem Yöneticilerine giden e-postalar (aktif SYSTEM_ADMIN'lerin hepsine):

- `[AlertFlow] Nöbet takviminde boşluk: OLY-142` (Gövde: Backend ekibinde şu an nöbetçi yok, Kademe 1 atlandı.)
- `[AlertFlow] Kademede bildirilecek kimse yok: OLY-142`
- `[AlertFlow] Yanıtsız olay: OLY-142`

### 7.4 Olayı Üstlen (UC-2, Yüksek, Faz 1)

Üç yol vardır ve hepsi aynı `acknowledge(incident, user, via)` servis metodunda birleşir:

1. Telegram'daki "Üstlen" düğmesi (tek dokunuş, FR-4.4.1).
2. E-postadaki bağlantı: `/ustlen?t=<token>` onay sayfasını açar. Sayfayı açmak olayı üstlenmez; e-posta istemcilerinin önizlemesi yanlışlıkla üstlenmesin diye kullanıcı sayfadaki "Olayı Üstlen" düğmesine basar (4.4-A1). GET isteği hiçbir durumu değiştirmez.
3. Panelde olay panosu veya olay detayındaki "Üstlen" düğmesi (4.4-A2).

İsterler:

- FR-4.4.1 Telegram bildiriminde tek dokunuşla üstlenmeyi sağlayan "Üstlen" satır içi düğmesi bulunur.
- FR-4.4.2 E-posta bildiriminde üstlenme onay sayfasını açan bağlantı bulunur.
- FR-4.4.3 Düğmedeki ve bağlantıdaki anahtar kişiye ve olaya bağlı, HMAC-SHA256 ile imzalı, 60 dk geçerli ve tek kullanımlıktır (6.7).
- FR-4.4.4 Olay yalnızca TRIGGERED durumundayken üstlenilebilir.
- FR-4.4.5 Eşzamanlı üstlenme isteklerinden yalnızca ilki kabul edilir, diğerlerine üstlenen kişi ve zaman bildirilir.
- FR-4.4.6 Olay üstlenilince bekleyen tüm yükseltme işleri iptal edilir.
- FR-4.4.7 Olay üstlenilince bu olay için bildirim almış diğer kişilere üstlenen kişiyi bildiren mesaj gider.
- FR-4.4.8 Olayı yalnızca o olay için bildirim almış kişiler, servisin ekibindeki Nöbetçi Mühendisler ve Üst Seviye Yetkililer üstlenebilir.
- FR-4.4.9 Üstlenme zamanı ve açılıştan üstlenmeye kadar geçen süre (MTTA için) kaydedilir.

Uygulama notları:

- Yarışı koşullu güncelleme çözer: `update incident set status='ACKNOWLEDGED', acknowledged_at=:now, acknowledged_by=:user where id=:id and status='TRIGGERED'`. Etkilenen satır 0 ise olayı yeniden oku ve duruma göre yanıt ver.
- Başarılı üstlenmede: Quartz grubunu sil, timeline `ACKNOWLEDGED` "Üstlendi: Ayşe Yılmaz (Telegram)", denetim izi, `IncidentAcknowledgedEvent`.
- Üstlenen kişiye Telegram'da: mesaj `editMessageText` ile "OLY-142 sizin tarafınızdan üstlenildi (03:16)." olur ve olay bağlantısı kalır; `answerCallbackQuery` her callback'e yanıt verir.
- Diğer alıcılara (FR-4.4.7): Telegram'ı bağlıysa Telegram, değilse e-posta: "OLY-142, Ayşe Yılmaz tarafından üstlenildi (03:16)." Gönderilmiş Telegram mesajlarındaki "Üstlen" düğmesi `editMessageReplyMarkup` ile kaldırılır.
- Yetki (FR-4.4.8): kullanıcı bu olay için ESCALATION bildirimi almışsa, ya da ON_CALL_ENGINEER rolüyle servisin ekibinin üyesiyse, ya da SUPERVISOR ise üstlenebilir. Yalnızca SYSTEM_ADMIN rolü olan kullanıcı üstlenemez (BR-2). Yetkisi yoksa arayüzde düğme görünmez, doğrudan API isteği 403 alır (4.4-A6).
- Mesajlar:
  - Zaten üstlenilmiş (4.4-A3): "OLY-142, Ayşe Y. tarafından üstlenildi (03:15)."
  - Anahtarın süresi dolmuş veya kullanılmış (4.4-A4): "Bağlantının süresi doldu. Olayı panelden üstlenebilirsiniz." ve giriş bağlantısı.
  - Olay kapatılmış (4.4-A5): "Bu olay kapatılmış."

### 7.5 Olay Durumunu Güncelle (UC-3, Yüksek, Faz 1)

Akış: olay detayında "Durumu Güncelle" → aşama, etki düzeyi, iç not, kamuya açık mesaj alanları → "Önizle" (mesajın durum sayfasındaki görünümü) → "Yayımla" → aşama ve not zaman çizelgesine yazılır, mesaj durum sayfasında yayımlanır, abonelere e-posta gider.

İsterler:

- FR-4.5.1 ACKNOWLEDGED, INVESTIGATING, IDENTIFIED veya MONITORING durumundaki olayın aşaması INVESTIGATING, IDENTIFIED veya MONITORING yapılabilir.
- FR-4.5.2 Güncellemeyi yalnızca olayı üstlenen kişi veya Üst Seviye Yetkili yapabilir.
- FR-4.5.3 Her güncellemede 1-2000 karakterlik iç not zorunludur.
- FR-4.5.4 En fazla 500 karakterlik isteğe bağlı kamuya açık mesaj, yayımlanmadan önce önizlenir.
- FR-4.5.5 Kamuya açık mesaj e-posta adresi veya 10 ve daha fazla ardışık rakam içeriyorsa önizlemede kişisel veri uyarısı gösterilir.
- FR-4.5.6 Etki düzeyi Performans Sorunu, Kısmi Kesinti veya Büyük Kesinti yapılabilir.
- FR-4.5.7 Her güncelleme yapan kişi ve zamanla zaman çizelgesine eklenir.
- FR-4.5.8 Kamuya açık mesaj yayımlanınca olayın servisine abone olan ve aboneliği onaylanmış kişilere e-posta gider.

Uygulama notları:

- Kişisel veri kontrolü hem istemcide hem sunucuda aynı kuralla yapılır: e-posta deseni veya `\d{10,}`. Uyarı varsa kullanıcı metni düzeltir ya da "Yine de yayımla" ile onaylar; sunucu bu durumda `personalDataConfirmed: true` bekler (4.5-A2).
- Kamuya açık mesaj boşsa yalnızca aşama ve iç not kaydedilir; durum sayfasında aşama adı görünür, abonelere e-posta gitmez (4.5-A1).
- Olay bu arada kapatıldıysa 409: "Olay bu arada kapatıldı." (4.5-A4).
- Impact değişince servis durumu yeniden hesaplanır (6.3) ve timeline `IMPACT_CHANGED` yazılır.
- Abone e-postası: konu `[AlertFlow Durum] Sipariş API: Neden Belirlendi`; gövdede kamuya açık mesaj, zaman, durum sayfası bağlantısı ve abonelikten çıkma bağlantısı (FR-4.10.5). İç not ve kullanıcı adı yok (BR-10).

### 7.6 Olayı Kapat (UC-4, Yüksek, Faz 1)

Akış: olay detayında "Olayı Kapat" → çözüm notu ve varsayılan metni dolu kapanış mesajı → "Kapat" → onay penceresi (UI-7) → olay kapanır → "Olay raporunu şimdi oluştur" bağlantısı görünür.

İsterler:

- FR-4.6.1 Olay yalnızca üstlenildikten sonra kapatılabilir.
- FR-4.6.2 Olayı yalnızca üstlenen kişi veya Üst Seviye Yetkili kapatabilir.
- FR-4.6.3 Kapatırken 10-2000 karakterlik çözüm notu zorunludur.
- FR-4.6.4 Açılıştan kapanışa geçen süre (MTTR için) kaydedilir.
- FR-4.6.5 Serviste başka açık olay yoksa servis durumu "Çalışıyor" olur.
- FR-4.6.6 Kapanış mesajı (varsayılan: "Sorun giderildi. Servis normal çalışıyor.") durum sayfasında yayımlanır ve abonelere gönderilir.
- FR-4.6.7 Olaya ait bekleyen tüm zamanlanmış işler iptal edilir.

Uygulama notları:

- TRIGGERED olayda "Olayı Kapat" düğmesi devre dışıdır ve yanında "Önce olayı üstlenin" yazar (4.6-A1).
- Serviste başka açık olay varsa servis durumu kalanların en ağır impact'ine göre belirlenir (4.6-A2).
- Kapatıldıktan sonra aynı parmak izli alarm gelirse yeni olay açılır (4.6-A3, BR-6). Kısmi unique index bunu kendiliğinden sağlar.
- Kapanış mesajı timeline'a `RESOLVED` kaydı olarak `public_message` alanıyla yazılır.

### 7.7 Olay Raporu Oluştur (UC-5, Orta, Faz 2)

Akış: kapatılmış olayda "Olay Raporu Oluştur" → sistem taslağı otomatik doldurur → kullanıcı özet, kök neden, etki ve önlemleri yazıp kaydeder → "Yayımla" → rapor salt okunur olur → "PDF İndir".

İsterler:

- FR-4.7.1 Rapor yalnızca RESOLVED olay için oluşturulabilir.
- FR-4.7.2 Taslağın zaman çizelgesi olay kayıtlarından (ilk alarm, bildirimler, yükseltmeler, üstlenme, aşama güncellemeleri, kapanış) otomatik dolar.
- FR-4.7.3 Üstlenme süresi ve çözüm süresi dakika cinsinden hesaplanıp gösterilir.
- FR-4.7.4 Yayımlarken özet, kök neden (20-4000 karakter), etki ve sorumlusu ile hedef tarihi olan en az bir önlem zorunludur.
- FR-4.7.5 Yayımlanmış rapor düzenlenemez.
- FR-4.7.6 Yayımlanmış rapor PDF olarak indirilebilir.
- FR-4.7.7 Kapanıştan 72 saat sonra hâlâ yayımlanmamış rapor için üstlenen kişiye bir kez hatırlatma e-postası gider. (Faz 3)

Uygulama notları:

- Otomatik alanlar: olay numarası, servis, ekip, önem, alarm sayısı, açılış, üstlenme ve kapanış zamanları, MTTA, MTTR, zaman çizelgesi.
- Taslak eksik alanlarla kaydedilebilir. Yayımlamada eksikler alan bazında döner, rapor yayımlanmaz, taslak korunur (4.7-A1).
- Yayımlanmış raporu değiştirme isteği 409 alır.
- Önlem sorumlusu aktif bir kullanıcıdır; hedef tarih bugün veya sonrası.
- Raporu üstlenen Nöbetçi Mühendis veya SUPERVISOR oluşturur ve yayımlar (BR-1). Diğer panel kullanıcıları yayımlanmış raporu görebilir.
- PDF: PDFBox, A4, gömülü Noto Sans (regular ve bold). Bölümler: başlık ("OLY-142 Olay Raporu"), özet bilgi tablosu, zaman çizelgesi, özet, kök neden, etki, önlemler tablosu, yayımlayan ve tarih. Dosya adı `OLY-142-olay-raporu.pdf`. Ç, ğ, ı, İ, ö, ş, ü doğru görünmeli (OR-8).
- Hatırlatma (FR-4.7.7): saatlik Quartz cron işi, `resolved_at < now - 72 saat`, rapor yok veya DRAFT, `report_reminder_sent = false` olan olaylar.

### 7.8 Olay Geçmişini Görüntüle (UC-6, Orta, Faz 2)

İsterler:

- FR-4.8.1 Varsayılan olarak son 30 günün olayları açılış zamanına göre yeniden eskiye listelenir.
- FR-4.8.2 Tarih aralığı (en fazla 1 yıl), servis, ekip, önem ve durum filtreleri vardır.
- FR-4.8.3 Satırda numara, servis, önem, açılış zamanı, üstlenme süresi, çözüm süresi ve rapor durumu görünür.
- FR-4.8.4 Filtrelenen olaylar için toplam olay sayısı, yükseltilen olay oranı, ekip bazında ortalama MTTA ve MTTR gösterilir.
- FR-4.8.5 Nöbet yükü sekmesinde kişi başına nöbet saati, alınan bildirim sayısı ve 00:00-07:00 arası bildirim sayısı gösterilir (6.4).
- FR-4.8.6 MTTA ve MTTR ortalamaları kişi bazında gösterilmez (BR-11).
- FR-4.8.7 Ekrana yalnızca Üst Seviye Yetkili ve Sistem Yöneticisi erişir.

Uygulama notları:

- "Yükseltilen olay" = zaman çizelgesinde en az bir `ESCALATED` kaydı olan olay.
- Bitiş başlangıçtan önceyse veya aralık 1 yıldan uzunsa 400 ve alan hatası; sorgu çalışmaz (4.8-A2).
- Sonuç boşsa "Seçilen ölçütlere uyan olay yok." (4.8-A1).
- Satıra tıklayınca olay detay sayfası salt okunur açılır; rapor varsa bağlantısı görünür.
- Sayfalama 25 satır (UI-12). PERF-7 için `ix_incident_opened_at` kullanılır; özet değerler tek SQL sorgusuyla (group by) hesaplanır.

### 7.9 Durum Sayfasını Görüntüle (UC-7, Yüksek, Faz 1)

İsterler:

- FR-4.9.1 Durum sayfası giriş gerektirmeden `/durum` adresindedir.
- FR-4.9.2 Yalnızca "durum sayfasında göster" işaretli servisler görünür.
- FR-4.9.3 Her servisin durumu "Çalışıyor", "Performans Sorunu", "Kısmi Kesinti" veya "Büyük Kesinti" metniyle gösterilir.
- FR-4.9.4 Süren olayların kamuya açık güncellemeleri zamanıyla yeniden eskiye gösterilir.
- FR-4.9.5 Son 30 günde kapatılan olaylar tarih, servis ve kamuya açık mesajlarıyla listelenir.
- FR-4.9.6 İç notlar, kullanıcı adları ve ham alarm verisi gösterilmez.
- FR-4.9.7 Sayfa 60 sn'de bir yeniden yüklenmeden güncellenir.
- FR-4.9.8 Abonelik formunu açan "Abone Ol" düğmesi vardır.

Uygulama notları:

- `GET /api/v1/public/status` yanıtı:

```json
{
  "overallStatus": "MAJOR_OUTAGE",
  "overallText": "1 serviste kesinti var",
  "services": [ { "name": "Sipariş API", "status": "MAJOR_OUTAGE" } ],
  "ongoing": [
    {
      "service": "Sipariş API",
      "stage": "Neden Belirlendi",
      "startedAt": "2026-12-21T03:14:00+03:00",
      "updates": [ { "at": "2026-12-21T03:25:00+03:00", "stage": "Neden Belirlendi", "message": "Veritabanı bağlantı havuzu doldu, düzeltme uygulanıyor." } ]
    }
  ],
  "recent": [ { "service": "Web sitesi", "startedAt": "...", "resolvedAt": "...", "messages": [ { "at": "...", "message": "..." } ] } ],
  "generatedAt": "2026-12-21T03:31:00+03:00"
}
```

- Yalnızca aktif ve `show_on_status_page = true` servisler (FR-4.9.2, FR-4.13.7). Süren olay listesinde bu servislerin impact'i null olmayan açık olayları yer alır. Olay başlığı da gösterilmez (iç bilgi olabilir); yalnızca servis adı, kamuya açık aşama adı (6.2), zamanlar ve kamuya açık mesajlar.
- Genel şerit: tüm servisler OPERATIONAL ise "Tüm servisler çalışıyor", değilse "{n} serviste kesinti var". Şeridin rengi en ağır servis durumuna göre.
- Sunucu tarafında yanıt 10 sn önbelleğe alınır (Caffeine). PERF-6 için yeterli.
- Arayüz: `/durum` ayrı bir lazy chunk olarak yüklenir, panel kodunu indirmez (PERF-3). 60 sn'de bir yoklar ve "Son güncelleme: 03:31" gösterir. İstek başarısız olursa son alınan veri kalır, üstte "Durum bilgisi şu an güncellenemiyor" uyarısı çıkar (4.9-A2). Son 30 günde olay yoksa "Son 30 günde olay yaşanmadı." (4.9-A1).
- 360 px genişlikte yatay kaydırma olmadan görünür (UI-14); WCAG 2.1 AA (QA-3).

### 7.10 Durum Bildirimlerine Abone Ol (UC-8, Orta, Faz 2)

Akış: durum sayfasında "Abone Ol" → e-posta, servis seçimi (tümü veya seçilenler), aydınlatma metni onay kutusu → gönder → "E-posta adresinize bir onay bağlantısı gönderdik." → e-postadaki bağlantı → "Aboneliğiniz onaylandı".

İsterler:

- FR-4.10.1 Formda e-posta, servis seçimi ve işaretlenmesi zorunlu aydınlatma metni onay kutusu vardır.
- FR-4.10.2 İstekten sonra adrese 24 saat geçerli, tek kullanımlık onay bağlantısı gider.
- FR-4.10.3 Onaylanmamış aboneliğe bildirim gitmez, 24 saatte onaylanmayan kayıt silinir.
- FR-4.10.4 Form, adres kayıtlı olsun olmasın aynı yanıtı verir.
- FR-4.10.5 Aboneye giden her e-postada tek tıklamayla çalışan abonelikten çıkma bağlantısı vardır.
- FR-4.10.6 Abonelikten çıkan kişinin e-posta adresi veritabanından silinir.
- FR-4.10.7 Aboneye yalnızca seçtiği servislerdeki olaylar için e-posta gider.

Uygulama notları:

- Geçersiz e-posta veya işaretlenmemiş onay kutusu: alan altında hata (4.10-A1).
- Adres zaten aboneyse aynı mesaj gösterilir; yeni seçim `pending_selection` alanında tutulur ve yeni onay bağlantısıyla uygulanır (4.10-A2).
- Süresi dolmuş onay bağlantısı: "Bağlantının süresi doldu, lütfen yeniden abone olun." (4.10-A3).
- Abonelikten çıkma: bağlantı `/durum/abonelik-iptal?t=` sayfasını açar, "Abonelikten çık" düğmesi kaydı siler (4.10-A4). Ayrıca e-postalara `List-Unsubscribe` ve `List-Unsubscribe-Post: List-Unsubscribe=One-Click` başlıkları eklenir; tek tıklamalı POST da kaydı siler.
- IP başına saatte 5 istek; aşılırsa 429 ve "Çok fazla deneme yapıldı, lütfen daha sonra tekrar deneyin." (4.10-A5, IF-16).
- Onaylanmamış kayıtların silinmesi saatlik temizlik işiyle yapılır.

### 7.11 Nöbet Takvimini Yönet (UC-9, Yüksek, Faz 1)

Akış (takas ekleme): "Nöbet Takvimi"nde ekip seçilir → önümüzdeki 4 hafta, şu anki nöbetçi ve takaslar görünür → "Takas Ekle": başlangıç, bitiş, yerine geçecek üye → kaydet → takvim güncellenir, iki üyeye e-posta gider.

İsterler:

- FR-4.11.1 Sistem Yöneticisi her ekip için sıralı üye listesi, devir günü, devir saati ve başlangıç tarihinden oluşan haftalık rotasyon tanımlar.
- FR-4.11.2 Rotasyona yalnızca ekibin ON_CALL_ENGINEER rolündeki aktif üyeleri eklenebilir.
- FR-4.11.3 Belirli bir tarih-saat aralığı için rotasyondaki nöbetçinin yerine başka bir ekip üyesini atayan takas tanımlanabilir.
- FR-4.11.4 O anki nöbetçi belirlenirken takas rotasyondan önceliklidir.
- FR-4.11.5 Ekibin önümüzdeki 4 haftalık takvimi nöbetçi adları ve takaslarla gösterilir.
- FR-4.11.6 Değişiklik önümüzdeki 4 haftada nöbetçisiz bir aralık oluşturuyorsa aralığı belirten uyarı gösterilir.
- FR-4.11.7 Takas kaydedilince takastan etkilenen iki üyeye e-posta gider.
- FR-4.11.8 Nöbet başlamadan 24 saat önce nöbetçiye Telegram (bağlıysa) ve e-posta ile hatırlatma gider. (Faz 3)
- FR-4.11.9 Geçmiş nöbet kayıtları değiştirilmeden 1 yıl saklanır (6.4, rotasyon sürümleme).

Uygulama notları:

- Rotasyon oluşturma (4.11-A1): üyeler sıraya konur (yukarı/aşağı düğmeleri; yalnızca sürükle-bırak olmasın, UI-10), devir günü ve saati (varsayılan Pazartesi 09:00, BR-12), başlangıç tarihi; kaydetmeden önce 4 haftalık önizleme.
- Takas doğrulaması: bitiş başlangıçtan sonra ve gelecekte olmalı, değilse "Takasın bitiş zamanı başlangıçtan sonra ve gelecekte olmalıdır." (4.11-A2). Çakışan takas: "Bu aralıkta başka bir takas var."
- Seçim listesinde yalnızca ekibin ON_CALL_ENGINEER rolündeki aktif üyeleri görünür (4.11-A3).
- Boşluk oluşursa API 409 ve boşluk listesini döner; arayüz "Bu değişiklikten sonra 12.01.2027 09:00 - 19.01.2027 09:00 aralığında nöbetçi yok" uyarısını gösterir; yönetici onaylarsa istek `confirmGaps: true` ile tekrar gönderilir (4.11-A4).
- Takas e-postası (FR-4.11.7): yerine geçen kişiye ve takas aralığında rotasyona göre nöbetçi olan kişiye (aralık birden fazla vardiyaya yayılıyorsa hepsine).
- Nöbet takvimini tüm panel rolleri görür, yalnızca SYSTEM_ADMIN düzenler (BR-1).
- Hatırlatma (FR-4.11.8): saatlik Quartz cron işi önümüzdeki 23-24 saat içinde başlayan vardiyaları bulur ve her vardiya için bir kez gönderir.

### 7.12 Yükseltme Kuralı Tanımla (UC-10, Yüksek, Faz 1)

Akış: servis detayında "Yükseltme Kuralı" sekmesi → mevcut kademeler (varsayılan: Kademe 1 ekip nöbetçisi 5 dk, Kademe 2 tüm Üst Seviye Yetkililer 5 dk) → kademe ekle, kişi seç, bekleme süresi ve son kademe tekrar sayısı → kaydet → "Değişiklik yalnızca bundan sonra açılacak olaylara uygulanır."

İsterler:

- FR-4.12.1 Her servis için 1-5 kademeli kural tanımlanır.
- FR-4.12.2 Kademe 1'in hedefi her zaman servisin ekibindeki o anki nöbetçidir.
- FR-4.12.3 Kademe 2-5 için yalnızca SUPERVISOR rolündeki aktif kullanıcılar seçilebilir.
- FR-4.12.4 Her kademe için 1-60 dk bekleme süresi kabul edilir, varsayılan 5 dk.
- FR-4.12.5 Son kademe için 0-5 arası (varsayılan 3) yeniden bildirim sayısı kabul edilir.
- FR-4.12.6 Yeni servise varsayılan kural otomatik atanır.
- FR-4.12.7 Kural değişikliği yalnızca değişiklikten sonra açılan olaylara uygulanır (FR-4.3.11).
- FR-4.12.8 Tek kademeli kural kaydedilmeden önce kullanıcı onayı alınır.

Uygulama notları:

- Hata mesajları (UI-4): "Bekleme süresi 1 ile 60 dakika arasında olmalıdır.", "Kademe sayısı 1 ile 5 arasında olmalıdır.", "Tekrar sayısı 0 ile 5 arasında olmalıdır." (4.12-A1), "Kademe {n} için en az bir kişi seçilmelidir." (4.12-A2).
- Tek kademe: "Nöbetçiye ulaşılamazsa olay kimseye yükseltilmeyecek." uyarısı; onaylanırsa istek `confirmSingleLevel: true` ile gelir (4.12-A3).
- Varsayılan kural (FR-4.12.6): Kademe 1 nöbetçi 5 dk; Kademe 2 o anda aktif tüm SUPERVISOR kullanıcıları, 5 dk; tekrar 3. Hiç SUPERVISOR yoksa yalnızca Kademe 1 oluşturulur ve servis sayfasında uyarı gösterilir.
- Kural her kaydedildiğinde kademeler baştan yazılır; açık olaylar `policy_snapshot` kullandığı için etkilenmez (BR-5).

### 7.13 İzlenen Servisi Tanımla (UC-11, Yüksek, Faz 1)

Akış: "Servisler" → "Yeni Servis" → ad, açıklama, ekip, entegrasyon türü (Alertmanager veya Genel), "durum sayfasında göster" → kaydet → varsayılan kural atanır → webhook adresi, anahtar (yalnızca bu kez tam olarak) ve örnek yapılandırma gösterilir.

İsterler:

- FR-4.13.1 Servis tanımında benzersiz ad (3-60 karakter), sorumlu ekip, entegrasyon türü ve durum sayfası görünürlüğü istenir.
- FR-4.13.2 Her servis için kriptografik olarak güvenli 256 bitlik rastgele webhook anahtarı üretilir.
- FR-4.13.3 Anahtar yalnızca üretildiği anda tam gösterilir, veritabanında yalnızca SHA-256 özeti saklanır.
- FR-4.13.4 Anahtar yenilenince eski anahtarla gelen istekler hemen reddedilir.
- FR-4.13.5 Entegrasyon türüne uygun webhook adresi ve örnek yapılandırma parçası gösterilir.
- FR-4.13.6 Olayı bulunan servis silinemez, pasifleştirilebilir.
- FR-4.13.7 Pasif servisin webhook istekleri reddedilir, servis durum sayfasında görünmez.

Uygulama notları:

- Anahtar: `SecureRandom` ile 32 bayt, `af_` + base64url (padding'siz). `key_hint` ilk 7 karakter ("af_Xy12"), listede `af_Xy12…` olarak görünür.
- Aynı ad: "Bu adla bir servis zaten tanımlı." (4.13-A1).
- Anahtarı yenileme onay penceresiyle yapılır (UI-7); yeni anahtar bir kez gösterilir (4.13-A2).
- Pasifleştirme: webhook 401, durum sayfasından kalkar, geçmiş olaylar korunur (4.13-A3). Tekrar aktifleştirilebilir.
- Olayı olan servisi silme: 409 ve "Servisi pasifleştirebilirsiniz." (4.13-A4).
- Ekip değiştirilebilir; yalnızca yeni olayları etkiler.
- Alertmanager örnek parçası:

```yaml
route:
  receiver: alertflow
receivers:
  - name: alertflow
    webhook_configs:
      - url: https://<alan-adı>/api/v1/webhooks/alertmanager
        send_resolved: true
        http_config:
          authorization:
            type: Bearer
            credentials: <servis-anahtarı>
```

- Genel biçim örneği:

```bash
curl -X POST https://<alan-adı>/api/v1/webhooks/generic \
  -H "Authorization: Bearer <servis-anahtarı>" -H "Content-Type: application/json" \
  -d '{"dedupKey":"disk-db1","title":"Disk doluluk %90","severity":"warning","status":"firing"}'
```

### 7.14 Kullanıcıları Yönet (UC-12, Yüksek, Faz 1)

Akış: "Kullanıcılar" → "Kullanıcı Ekle": ad, soyad, e-posta, en az bir rol → kaydet → "Etkinleştirme bekliyor", 48 saat geçerli etkinleştirme bağlantısı gider → kullanıcı bağlantıyı açar, aydınlatma metnini onaylar, parolasını belirler → giriş sayfasına yönlenir.

İsterler:

- FR-4.14.1 Sistem Yöneticisi ad, soyad, benzersiz e-posta ve en az bir rolle kullanıcı ekler.
- FR-4.14.2 Yeni kullanıcıya 48 saat geçerli, tek kullanımlık etkinleştirme bağlantısı gider.
- FR-4.14.3 Parola en az 10 karakter, en az bir harf ve bir rakam içerir.
- FR-4.14.4 Bir kullanıcıya birden fazla rol atanabilir.
- FR-4.14.5 Kapatılan hesap giriş yapamaz, gelecekteki rotasyon, takas ve yükseltme kuralı kayıtlarından çıkarılır.
- FR-4.14.6 Kapatılan hesabın kişisel verileri 30 gün sonra silinir, geçmiş olaylarda adı "silinmiş kullanıcı" olur. (Faz 3, retention işi)
- FR-4.14.7 Son aktif Sistem Yöneticisi hesabı ve kullanıcının kendi hesabı kapatılamaz.

Uygulama notları:

- Kayıtlı e-posta: "Bu e-posta adresiyle bir hesap var." (4.14-A1). E-postalar `toLowerCase(Locale.ROOT)` ile karşılaştırılır.
- Süresi dolan bağlantı için "Bağlantıyı Yeniden Gönder" (4.14-A2).
- Hesap kapatma (4.14-A3): önce `deactivation-impact` ile kullanıcının yer aldığı rotasyonlar, gelecekteki takaslar ve yükseltme kademeleri listelenir. Onaylanınca hesap DEACTIVATED olur, oturumları düşer, rotasyonlardan çıkarılır (yeni rotasyon sürümü), gelecekteki takasları silinir, kademe hedeflerinden çıkarılır. Bir kademe boşalacaksa listede "Sipariş API Kademe 2'de kimse kalmayacak" uyarısı çıkar.
- Son aktif SYSTEM_ADMIN veya kendi hesabı: 409 (4.14-A4, BR-13).
- Rol kaldırma da aynı temizliği yapar: ON_CALL_ENGINEER kaldırılan kullanıcı rotasyonlardan, SUPERVISOR kaldırılan kullanıcı kademe hedeflerinden çıkar; son aktif SYSTEM_ADMIN'in bu rolü kaldırılamaz.
- Etkinleştirme ekranında KVKK aydınlatma metni gösterilir ve onaylanmadan parola belirlenemez (SEC-12).
- Parola hata mesajı: "Parola en az 10 karakter olmalı ve en az bir harf ile bir rakam içermelidir."

### 7.15 Ekipleri Yönet (UC-13, Orta; temel CRUD Faz 1)

Akış: "Ekipler" → "Yeni Ekip" → ad (benzersiz) → üyeleri seç → kaydet → ekip detayında üyeler, servisler ve rotasyon durumu.

İsterler:

- FR-4.15.1 Benzersiz adla (2-50 karakter) ekip oluşturulur.
- FR-4.15.2 Aktif kullanıcılar ekibe eklenip çıkarılabilir.
- FR-4.15.3 Ekipten çıkarılan üye o ekibin rotasyonundan ve gelecekteki takaslarından çıkarılır.
- FR-4.15.4 En az bir servisin sorumlusu olan ekip silinemez.
- FR-4.15.5 Ekip detayında üyeler, sorumlu olduğu servisler ve o anki nöbetçi gösterilir.

Uygulama notları:

- Rotasyondaki üyeyi çıkarma: üyenin rotasyondan da çıkacağı ve oluşacak nöbetçisiz aralık gösterilir, onay istenir (4.15-A1; 409 + `confirmGaps`).
- Servisi olan ekibi silme: 409 ve "Önce servisleri başka ekibe taşıyın." (4.15-A2, BR-14).
- Bir kullanıcı birden fazla ekipte olabilir.

### 7.16 Hesabım (ortak)

- Ad, e-posta, roller, Telegram bağlantı durumu.
- Telegram'ı bağla / bağlantıyı kaldır (7.1).
- Parola değiştir: mevcut parola + yeni parola (FR-4.14.3).
- NM veya SUPERVISOR rolü olup Telegram'ı bağlı olmayan kullanıcıya panelin üstünde kalıcı "Telegram bağlı değil. Bildirimleri yalnızca e-postayla alırsınız." uyarısı ve "Hesabım"a bağlantı (FR-4.1.10).

### 7.17 Hata ve sınır durumları

| Durum | HTTP | `kod` | Davranış | İster |
|---|---|---|---|---|
| Doğrulama hatası (webhook dahil) | 400 | `DOGRULAMA_HATASI` | Alan bazında Türkçe mesaj | FR-4.2.13, UI-4, IF-11 |
| Oturum yok / hatalı giriş | 401 | `KIMLIK_DOGRULAMA_HATASI` | Genel mesaj | FR-4.1.1 |
| Geçersiz veya yenilenmiş servis anahtarı | 401 | `GECERSIZ_ANAHTAR` | Güvenlik günlüğü | FR-4.2.12, FR-4.13.4 |
| Hesap kilitli | 401 | `HESAP_KILITLI` | 15 dk | FR-4.1.2 |
| Rol yetkisi yok | 403 | `YETKISIZ` | Denetim izi | FR-4.1.6 |
| Kayıt yok | 404 | `BULUNAMADI` | | |
| Durum çakışması (zaten üstlenilmiş, kapatılmış, yayımlanmış rapor, boşluk onayı, son yönetici) | 409 | `DURUM_CATISMASI` | Açıklayıcı mesaj, gerekiyorsa `detay` alanında ek veri | FR-4.4.5, BR-13 |
| Bağlantının süresi dolmuş veya kullanılmış | 410 | `SURESI_DOLDU` | Yeniden deneme yolu | FR-4.4.3, FR-4.10.2, FR-4.14.2 |
| İstek sınırı | 429 | `ISTEK_SINIRI` | | IF-16 |
| Veritabanı erişilemiyor | 503 | `SERVIS_KULLANILAMIYOR` | İzleme sistemi yeniden dener | FR-4.2.4 |
| Beklenmeyen hata | 500 | `SUNUCU_HATASI` | "İşlem tamamlanamadı, lütfen tekrar deneyin." ve hata kimliği | UI-5 |

Hata gövdesi (IF-11):

```json
{
  "kod": "DOGRULAMA_HATASI",
  "mesaj": "Form alanlarında hata var.",
  "alanlar": { "waitMinutes": "Bekleme süresi 1 ile 60 dakika arasında olmalıdır." },
  "hataKimligi": null
}
```

500'de `hataKimligi` kısa rastgele bir değerdir (ör. `7f3a9c`), aynı değer yığın iziyle birlikte günlüğe yazılır. Yanıtta yığın izi, SQL hatası veya istisna sınıfı adı olmaz.

## 8. Yetki matrisi (BR-1)

| İşlem | SYSTEM_ADMIN | ON_CALL_ENGINEER | SUPERVISOR | Anonim |
|---|---|---|---|---|
| Olay panosu ve olay detayını görüntüleme | E | E | E | - |
| Olayı Üstlen | - | K: bildirim aldığı olay veya kendi ekibinin servisi | E | Geçerli üstlenme anahtarıyla |
| Olay Durumunu Güncelle, Olayı Kapat | - | K: üstlendiği olay | E | - |
| Olay Raporu Oluştur ve yayımla | - | K: üstlendiği olay | E | - |
| Yayımlanmış raporu görüntüleme, PDF | E | E | E | - |
| Olay Geçmişi, nöbet yükü | E | - | E | - |
| Nöbet takvimini görüntüleme | E | E | E | - |
| Nöbet Takvimini Yönet, Yükseltme Kuralı Tanımla, İzlenen Servisi Tanımla, Kullanıcıları Yönet, Ekipleri Yönet | E | - | - | - |
| Durum Sayfasını Görüntüle, Durum Bildirimlerine Abone Ol | E | E | E | E |

E: evet, K: kısıtlı, -: hayır. Çoklu rolde yetkiler birleşir.

Uygulama: URL düzeyinde Spring Security kuralları + servis katmanında alan kontrolleri (üstlenen kişi mi, ekip üyesi mi). Arayüzde düğmeyi gizlemek yetkilendirme sayılmaz (SEC-3).

### 8.1 İş kuralları (İsterler Bölüm 5.4)

- BR-1 Rol-işlem yetki matrisi yukarıdaki tablodur; çoklu rolde yetkiler birleşir.
- BR-2 Bir kullanıcıya birden çok rol atanabilir; yalnızca Sistem Yöneticisi rolü olan kullanıcı olay üstlenemez.
- BR-3 Olay yalnızca Tetiklendi → Üstlenildi → (İnceleniyor / Neden Belirlendi / İzleniyor) → Kapatıldı yönünde ilerler; kapatılan olay yeniden açılmaz (6.1).
- BR-4 Yükseltme kuralı 1-5 kademe; bekleme 1-60 dk (varsayılan 5); son kademe tekrar sayısı 0-5 (varsayılan 3); Kademe 1 her zaman ekip nöbetçisi (7.12).
- BR-5 Kural değişikliği açık olayları etkilemez; açık olaylar açıldıkları andaki kurala göre yükseltilir (`policy_snapshot`).
- BR-6 Aynı serviste aynı parmak izli alarm, kapatılmamış olay varsa ona eklenir; olay kapandıktan sonra gelen alarm yeni olay açar.
- BR-7 Olayı yalnızca üstlenen kişi veya Üst Seviye Yetkili, en az 10 karakterlik çözüm notuyla kapatır; Tetiklendi durumundaki olay kapatılamaz.
- BR-8 Olay raporu yalnızca kapatılmış olay için oluşturulur; yayımlanan rapor değiştirilemez.
- BR-9 Servis durumu olayların önem ve etkisine göre hesaplanır (6.3).
- BR-10 Durum sayfasına yalnızca olayı üstlenen kişi veya Üst Seviye Yetkili metin yazar; iç notlar ve kullanıcı adları yayımlanmaz.
- BR-11 MTTA ve MTTR ortalamaları yalnızca ekip düzeyinde; kişi düzeyinde yalnızca nöbet yükü.
- BR-12 Her ekibin bir haftalık rotasyonu vardır; devir varsayılan Pazartesi 09:00; takas rotasyondan önceliklidir.
- BR-13 Son aktif Sistem Yöneticisi hesabı kapatılamaz; kullanıcı kendi hesabını kapatamaz.
- BR-14 Servisi olan ekip silinemez; olayı olan servis silinemez, yalnızca pasifleştirilir.
- BR-15 Abonelik e-postadaki bağlantıyla onaylanmadan etkinleşmez; 24 saatte onaylanmayan abonelik silinir.
- BR-16 Geçerlilik süreleri: üstlenme bağlantısı 60 dk, Telegram bağlama kodu 10 dk, parola sıfırlama 30 dk, abonelik onayı 24 saat, hesap etkinleştirme 48 saat (6.8).

## 9. API

Genel kurallar:

- Taban yol `/api/v1`. İstek ve yanıtlar UTF-8 JSON (IF-10).
- Zamanlar ISO 8601, Europe/Istanbul farkıyla.
- Sayfalı listeler: `?page=0&size=25` → `{ "items": [...], "page": 0, "size": 25, "total": 132 }` (UI-12).
- Panel isteklerinde CSRF: `XSRF-TOKEN` çerezi, `X-XSRF-TOKEN` başlığı (IF-12). `/api/v1/webhooks/**` ve `/api/v1/public/**` CSRF dışında.
- OpenAPI: `/api/docs` (Swagger UI) ve `/api/docs/openapi.json`. Dev'de açık, prod'da yalnızca SYSTEM_ADMIN (IF-8).
- Sağlık: `/actuator/health` herkese açık, yalnızca durum döner (QA-4). Diğer actuator uçları kapalı.

| Metot | Yol | Yetki | İster |
|---|---|---|---|
| POST | `/webhooks/alertmanager` | Servis anahtarı | FR-4.2.1 |
| POST | `/webhooks/generic` | Servis anahtarı | FR-4.2.2 |
| POST | `/auth/login` | Anonim | FR-4.1.1 |
| POST | `/auth/logout` | Oturum | |
| GET | `/auth/me` | Oturum | UI-1, UI-2 |
| POST | `/public/password-reset/request` | Anonim | FR-4.1.4, FR-4.1.5 |
| POST | `/public/password-reset/confirm` | Token | FR-4.1.4 |
| GET | `/public/activation/{token}` | Token | FR-4.14.2 |
| POST | `/public/activation` | Token | FR-4.14.2, SEC-12 |
| POST | `/me/password` | Oturum | FR-4.14.3 |
| POST | `/me/telegram/link-code` | Oturum | FR-4.1.7 |
| DELETE | `/me/telegram` | Oturum | FR-4.1.9 |
| GET | `/incidents?filter=all\|triggered\|acknowledged&page=` | Panel | Olay panosu (yalnızca açık olaylar) |
| GET | `/incidents/{number}` | Panel | Olay detayı + timeline |
| POST | `/incidents/{number}/acknowledge` | NM(K), SUP | FR-4.4.x |
| POST | `/incidents/{number}/updates/preview` | NM(K), SUP | FR-4.5.4, FR-4.5.5 |
| POST | `/incidents/{number}/updates` | NM(K), SUP | FR-4.5.x |
| POST | `/incidents/{number}/close` | NM(K), SUP | FR-4.6.x |
| GET | `/public/ack/{token}` | Token | 4.4-A1 (salt bilgi) |
| POST | `/public/ack/{token}` | Token | FR-4.4.3 |
| POST | `/incidents/{number}/report` | NM(K), SUP | FR-4.7.1, FR-4.7.2 |
| GET | `/incidents/{number}/report` | Panel | |
| PUT | `/incidents/{number}/report` | NM(K), SUP | Taslak kaydet |
| POST | `/incidents/{number}/report/publish` | NM(K), SUP | FR-4.7.4, FR-4.7.5 |
| GET | `/incidents/{number}/report/pdf` | Panel | FR-4.7.6 |
| GET | `/history/incidents?from&to&serviceId&teamId&severity&status&page` | SA, SUP | FR-4.8.1-3 |
| GET | `/history/summary?from&to&...` | SA, SUP | FR-4.8.4 |
| GET | `/history/on-call-load?from&to` | SA, SUP | FR-4.8.5 |
| GET | `/teams/{id}/schedule?weeks=4` | Panel | FR-4.11.5 |
| GET | `/teams` | Panel | Takvim ekranındaki ekip seçimi |
| GET | `/public/status` | Anonim | FR-4.9.x |
| POST | `/public/subscriptions` | Anonim | FR-4.10.1, FR-4.10.4 |
| POST | `/public/subscriptions/confirm` | Token | FR-4.10.2 |
| GET | `/public/subscriptions/unsubscribe/{token}` | Token | 4.10-A4 |
| POST | `/public/subscriptions/unsubscribe/{token}` | Token | FR-4.10.5, FR-4.10.6 |
| GET, POST | `/admin/users` | SA | FR-4.14.1 |
| PATCH | `/admin/users/{id}` | SA | FR-4.14.4 |
| GET | `/admin/users/{id}/deactivation-impact` | SA | 4.14-A3 |
| POST | `/admin/users/{id}/deactivate` | SA | FR-4.14.5, FR-4.14.7 |
| POST | `/admin/users/{id}/resend-activation` | SA | 4.14-A2 |
| GET, POST | `/admin/teams` | SA | FR-4.15.1 |
| GET, PATCH, DELETE | `/admin/teams/{id}` | SA | FR-4.15.4, FR-4.15.5 |
| PUT | `/admin/teams/{id}/members` | SA | FR-4.15.2, FR-4.15.3 |
| GET, PUT | `/admin/teams/{id}/rotation` | SA | FR-4.11.1, FR-4.11.2 |
| POST | `/admin/teams/{id}/rotation/preview` | SA | 4.11-A1, FR-4.11.6 |
| POST | `/admin/teams/{id}/swaps` | SA | FR-4.11.3, FR-4.11.7 |
| DELETE | `/admin/teams/{id}/swaps/{swapId}` | SA | Yalnızca başlamamış takas |
| GET, POST | `/admin/services` | SA | FR-4.13.1, FR-4.13.2 |
| GET, PATCH, DELETE | `/admin/services/{id}` | SA | FR-4.13.6 |
| POST | `/admin/services/{id}/rotate-key` | SA | FR-4.13.4 |
| POST | `/admin/services/{id}/deactivate`, `/activate` | SA | FR-4.13.7 |
| GET, PUT | `/admin/services/{id}/escalation-policy` | SA | FR-4.12.x |

SA: SYSTEM_ADMIN, SUP: SUPERVISOR, NM(K): kısıtlı Nöbetçi Mühendis, Panel: giriş yapmış her kullanıcı. URL'lerde olay numarası (`142`) kullanılır, iç `id` dışarı verilmez.

## 10. Arayüz

### 10.1 Rotalar

| Rota | Ekran | Kim | Use-case |
|---|---|---|---|
| `/giris` | Giriş | Anonim | Ortak |
| `/parolami-unuttum`, `/parola-sifirla?t=` | Parola sıfırlama | Anonim | Ortak |
| `/etkinlestir?t=` | Hesap etkinleştirme (aydınlatma metni + parola) | Anonim | UC-12 |
| `/olaylar` | Olay panosu | Panel | UC-2 |
| `/olaylar/:number` | Olay detayı | Panel | UC-2, UC-3, UC-4 |
| `/olaylar/:number/rapor` | Olay raporu düzenleyici / görüntüleyici | Panel | UC-5 |
| `/gecmis` | Olay geçmişi (sekmeler: Olaylar, Nöbet Yükü) | SA, SUP | UC-6 |
| `/nobet` | Nöbet takvimi | Panel (düzenleme SA) | UC-9 |
| `/servisler`, `/servisler/:id` | Servisler (sekmeler: Genel, Yükseltme Kuralı, Entegrasyon) | SA | UC-10, UC-11 |
| `/kullanicilar` | Kullanıcılar | SA | UC-12 |
| `/ekipler`, `/ekipler/:id` | Ekipler | SA | UC-13 |
| `/hesabim` | Hesabım | Panel | Ortak |
| `/durum` | Durum sayfası | Anonim | UC-7 |
| `/durum/abone` | Abonelik formu | Anonim | UC-8 |
| `/durum/abonelik-onay?t=`, `/durum/abonelik-iptal?t=` | Abonelik onayı / iptali | Anonim | UC-8 |
| `/ustlen?t=` | Üstlenme onay sayfası | Anonim (token) | UC-2 |

Giriş yapmış kullanıcı `/` adresinde `/olaylar`a yönlenir.

### 10.2 Panel düzeni

- Üst çubuk: "AlertFlow", kullanıcının adı, rolleri ve "Çıkış" (UI-2).
- Sol menü yalnızca kullanıcının rollerinin erişebildiği ekranları gösterir (UI-1). Sıra: Olaylar, Nöbet Takvimi, Olay Geçmişi, Servisler, Ekipler, Kullanıcılar, Hesabım. Her ana ekran menüden en fazla 2 tıklamada (UI-3).
- Olay panosu (İsterler Şekil 5a): başlık "Açık olaylar (3)"; filtre Tümü / Tetiklendi / Üstlenildi; sütunlar No, Servis, Başlık, Önem, Durum, Açılış ve son sütunda üstlenen kişi ya da "Üstlen" düğmesi. Yanıtsız olaylarda "Yanıtsız" rozeti. 15 sn'de bir yoklama (UI-13). Boşsa "Açık olay yok." (UI-15).
- Olay detayı (Şekil 5b): başlık "OLY-142 · Sipariş API: Yanıt süresi yüksek"; önem, durum ve alarm sayısı rozetleri; sağ üstte duruma göre "Üstlen", "Durumu Güncelle", "Kapat" düğmeleri. Solda zaman çizelgesi (saat + metin), sağda olay bilgileri (Servis, Ekip, Kademe "2 / 2", Açılış, Kaynak, Üstlenen, üstlenme ve çözüm süresi) ve son kamuya açık mesaj ("Henüz yayımlanmadı"). Kapanıştan sonra "Olay Raporu Oluştur" veya "Olay Raporunu Görüntüle".
- "Durumu Güncelle" penceresi: aşama, etki düzeyi, iç not (karakter sayacı), kamuya açık mesaj (karakter sayacı), "Önizle" → durum sayfası kartı görünümü ve varsa kişisel veri uyarısı → "Yayımla".
- "Olayı Kapat" penceresi: çözüm notu, kapanış mesajı (varsayılan metin dolu), onay.
- Rapor düzenleyici: otomatik bölümler salt okunur; özet, kök neden, etki metin alanları; önlemler tablosu (açıklama, sorumlu, hedef tarih, satır ekle/sil); "Kaydet", "Yayımla", yayımlandıktan sonra "PDF İndir".
- Nöbet takvimi: ekip seçici, "Şu an nöbette: E. Kaya" kartı, 4 haftalık tablo (tarih aralığı, nöbetçi, takas işareti), SA için "Takas Ekle" ve "Rotasyonu Düzenle".
- Servis detayı: Genel (ad, açıklama, ekip, tür, durum sayfası, aktif/pasif), Yükseltme Kuralı (kademe kartları, kişi seçimi, bekleme süresi, tekrar sayısı), Entegrasyon (webhook adresi, anahtar ipucu, "Anahtarı Yenile", örnek yapılandırma ve kopyala düğmesi).
- Kullanıcılar: ad soyad, e-posta, roller, durum, Telegram bağlı mı; ekle/düzenle formu; "Hesabı Kapat" etki listesiyle.
- Ekipler: ad, üye sayısı, servis sayısı, şu anki nöbetçi; detayda üyeler, servisler, rotasyon özeti.

### 10.3 Herkese açık sayfalar (mobil öncelikli, 360 px)

- Durum sayfası (Şekil 6c): genel durum şeridi, servis listesi (ad + durum metni, simge ve renk), süren olaylar ve güncellemeleri, son 30 günün olayları, "Abone Ol" düğmesi, "Son güncelleme" ve "60 sn'de bir yenilenir" notu.
- Üstlenme onay sayfası (Şekil 6b): olay numarası, servis, başlık, önem ve durum rozetleri, büyük "Olayı Üstlen" düğmesi, "Bağlantı 60 dk geçerli ve tek kullanımlıktır." notu; süre dolmuşsa 7.4'teki mesaj ve giriş bağlantısı.
- Giriş, parola sıfırlama, etkinleştirme, abonelik formları sade tek sütun.

### 10.4 Ortak arayüz kuralları

- UI-1 Sol menü yalnızca rolün erişebildiği ekranları gösterir.
- UI-2 Üst çubukta ad, roller ve çıkış düğmesi.
- UI-3 Her ana ekrana menüden en fazla 2 tıklama.
- UI-4 Form hataları alanın altında, Türkçe, nedeni ve izin verilen değeri söyleyen cümleyle.
- UI-5 Yığın izi, SQL hatası veya ham HTTP kodu gösterilmez; sunucu hatasında "İşlem tamamlanamadı, lütfen tekrar deneyin" ve hata kimliği.
- UI-6 Başarılı kayıttan sonra 5 sn görünen onay bildirimi.
- UI-7 Geri alınamayan işlemler (olayı kapatma, hesap kapatma, ekip silme, anahtar yenileme) onay penceresiyle doğrulanır.
- UI-8 Olay ve servis durumları renkle birlikte metin ve simgeyle gösterilir.
- UI-9 Metin-arka plan kontrastı en az 4.5:1.
- UI-10 Her işlem yalnızca klavyeyle yapılabilir, odaklanan öğe görünür çerçeveyle belirtilir.
- UI-11 Tarih ve saat `dd.MM.yyyy HH:mm`, Europe/Istanbul.
- UI-12 25 satırdan uzun listeler 25'erli sayfalanır.
- UI-13 Olay panosu en fazla 15 sn'de bir sayfa yenilenmeden güncellenir.
- UI-14 Durum sayfası ve üstlenme onay sayfası 360 px'de yatay kaydırma gerektirmez.
- UI-15 Boş listede durumu anlatan mesaj gösterilir.

### 10.5 Görsel dil

- Sade, açık tema, tablo ağırlıklı yönetim paneli. Abartılı gradyan, gölge ve animasyon yok.
- Önem ve durum renkleri (her zaman metin + simgeyle):
  - Kritik, Büyük Kesinti: kırmızı, ▲
  - Kısmi Kesinti: turuncu, ◆
  - Uyarı, Performans Sorunu: sarı-amber, ■
  - Çalışıyor: yeşil, ●
  - Bilgi: gri-mavi, ⓘ
- Renkli metinlerde kontrastı 4.5:1 tutmak için koyu tonlar kullan; açık tonlar yalnızca arka plan için.
- Formlarda her alanın yanında kısa "?" açıklaması (alanın anlamı ve izin verilen aralık) olabilir (Faz 3).

### 10.6 Frontend kuralları

- Tüm arayüz metinleri `src/i18n/tr.json` içinde anahtarlarla tutulur, bileşenlerde `t('incident.ack')` gibi kullanılır (OR-10). Basit kendi `t()` yardımcın yeterli.
- Tarih ve sayı biçimleme tek bir yardımcı dosyada: `Intl.DateTimeFormat('tr-TR', { timeZone: 'Europe/Istanbul', ... })`, `Intl.NumberFormat('tr-TR')` (OR-9).
- API istemcisi tek dosyada: CSRF başlığı, IF-11 hata gövdesini çözüp alan hatalarını forma dağıtma, 401'de girişe yönlendirme, 5xx'te UI-5 mesajı.
- Rol tabanlı rota koruması (`<RequireRole roles={[...]}/>`).
- `/durum`, `/ustlen` ve diğer herkese açık sayfalar lazy yüklenir ve panelden bağımsız küçük paket olur.
- Vite dev sunucusunda `/api` isteklerini `http://localhost:8080`'e proxy'le.

## 11. Fonksiyonel olmayan isterler

### 11.1 Performans

Hepsi tek Hetzner CX23 (2 vCPU, 4 GB RAM) sunucusunda ölçülür.

| No | İster | Nasıl sağlanır | Faz |
|---|---|---|---|
| PERF-1 | 50 test alarmının en az %95'inde webhook alınmasından ilk bildirimin Telegram'a veya SMTP sunucusuna teslimine kadar 10 sn'den az | İlk yükseltme işi `now` ile zamanlanır; `alert.received` ve `notification.sent` günlükleri | 1 |
| PERF-2 | 20 yükseltme senaryosunun 20'sinde sonraki kademenin bildirimi kuraldaki süreden en fazla 30 sn sapmayla doğru kişiye gider | Quartz JDBC, misfire eşiği 10 sn, entegrasyon testi | 1 |
| PERF-3 | Durum sayfası masaüstü profilde LCP < 2 sn (Lighthouse, 3 ölçüm ortalaması) | Ayrı lazy chunk, gzip, statik dosya önbellek başlıkları | 2 |
| PERF-4 | Saniyede 10 webhook isteği 60 sn boyunca (600 istek) kayıpsız kaydedilir, %95'i 500 ms içinde yanıtlanır | İndeksler, kısa transaction; k6 betiği | 3 |
| PERF-5 | Panel API'si 20 eşzamanlı kullanıcıda isteklerin %95'ine 1 sn içinde yanıt verir | k6 betiği | 3 |
| PERF-6 | Durum sayfası 200 eşzamanlı ziyaretçide isteklerin %99'u hatasız, %95'i 2 sn içinde | 10 sn önbellek; k6 betiği | 3 |
| PERF-7 | 10.000 olay, 100.000 alarm, 100 kullanıcı, 50 servisle 1 yıllık geçmiş sorgusu 3 sn'den kısa | İndeksler; test verisi üreten betik | 3 |
| PERF-8 | Normal yükte uygulama + veritabanı kapsayıcılarının toplam belleği 3 GB'ı aşmaz | JVM `-Xmx768m`, PostgreSQL `shared_buffers=256MB`, compose `mem_limit` | 2 |

### 11.2 Güvenlik ve emniyet

| No | İster | Uygulama |
|---|---|---|
| SEC-1 | Parolalar en az 12 maliyet faktörlü BCrypt ile saklanır; düz metin parola hiçbir yerde (günlük dahil) tutulmaz | `BCryptPasswordEncoder(12)`; istek gövdesi günlüğe yazılmaz |
| SEC-2 | Parola politikası, hesap kilitleme ve oturum zaman aşımı Spring Security ile uygulanır | 7.1, 7.14 |
| SEC-3 | Her REST uç noktası yetki matrisine göre sunucu tarafında yetkilendirilir | Bölüm 8 |
| SEC-4 | Tüm trafik TLS 1.2/1.3; Let's Encrypt sertifikası bitmeden en az 30 gün önce otomatik yenilenir | certbot `renew` (varsayılan 30 gün kala), Nginx reload |
| SEC-5 | Servis anahtarları 256 bit rastgele, yalnızca SHA-256 özetleri saklanır | 7.13 |
| SEC-6 | Üstlenme anahtarları HMAC-SHA256 imzalı, 60 dk geçerli, tek kullanımlık | 6.7 |
| SEC-7 | Bot token, SMTP anahtarı, imza anahtarı, veritabanı parolası Git'te yok, ortam değişkeninden okunur; secret scanning ve Dependabot açık | `.env` git'e girmez, `.env.example` var; `.github/dependabot.yml` |
| SEC-8 | Pilot öncesi OWASP Top 10 gözden geçirmesi; parametreli sorgular; sunucu tarafı girdi doğrulaması | JPA/parametreli sorgu, Bean Validation; `docs/owasp-kontrol.md` kontrol listesi |
| SEC-9 | Olay işlemleri, yönetim değişiklikleri ve giriş denemeleri kullanıcı, zaman, IP ve işlem türüyle kaydedilir; arayüzden değiştirilemez | `audit_log`, yalnızca ekleme |
| SEC-10 | IF-16 istek sınırları uygulanır | Bucket4j |
| SEC-11 | Her gün 03:00'te `pg_dump` tam yedek; son 7 günlük ve son 4 haftalık yedek saklanır; haftalık yedek AES-256 ile şifrelenip sunucu dışına kopyalanır; RPO 24 saat, RTO 2 saat; geri yükleme pilot öncesi bir kez denenir | `backup` kapsayıcısı (Faz 2: günlük yedek ve döndürme; Faz 3: şifreli sunucu dışı kopya, TBD-3) |
| SEC-12 | Hesap etkinleştirme ve abonelik formunda aydınlatma metni gösterilir, onaylanmadan işlem tamamlanmaz | Metin `backend/src/main/resources/kvkk/` altında; taslak metni ekip gözden geçirecek |
| SEC-13 | Her gece 02:00'de saklama süresi dolan kayıtlar silinir veya anonimleştirilir | `RetentionJob`, Bölüm 11.5 |
| SEC-14 | Telefon numarası toplanmaz; bildirimler IF-14 ve IF-15 dışında veri içermez | |
| SEC-15 | SMTP sunucusu ortam değişkeniyle değiştirilebilir; Telegram bağlantısı isteğe bağlıdır | `SMTP_*` değişkenleri |
| SEC-16 | Alarm kaydedilmeden başarılı yanıt dönmez; yükseltme işleri yeniden başlatmada kaybolmaz | 7.2, 6.5 |
| SEC-17 | Bildirim yalnızca o anki kademedeki kişilere gider, aynı kademe ve deneme için bir kişiye birden fazla gönderilmez | 6.5, unique kısıt |

Ek güvenlik başlıkları (Nginx): `Strict-Transport-Security: max-age=31536000`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: strict-origin-when-cross-origin`, `X-Frame-Options: DENY`, temel bir `Content-Security-Policy` (`default-src 'self'`).

### 11.3 Kalite

| No | İster | Kodun sağlaması gereken |
|---|---|---|
| QA-1 | Pilot sonundaki SUS anketinin ortalaması en az 70 | Pilot ölçümü; tutarlı, sade arayüz |
| QA-2 | 15 dk tanıtımdan sonra yeni Nöbetçi Mühendis Telegram bağlamayı 3 dk, olayı üstlenmeyi 1 dk içinde yardımsız tamamlar | Bağlama akışı 3 adım, net metinler |
| QA-3 | Durum sayfası WCAG 2.1 AA; Lighthouse erişilebilirlik puanı en az 90, axe'ta kritik hata yok | Semantik HTML, etiketler, kontrast, odak |
| QA-4 | Pilot süresince erişilebilirlik en az %99 (H14-H15'te 7 günde en fazla 100 dk kesinti) | `/actuator/health`, compose `restart: unless-stopped`, Docker healthcheck |
| QA-5 | 20 yükseltme senaryosunun her birinde bekleme sırasında yeniden başlatmada yükseltme kaybolmaz, çift bildirim olmaz | 6.5; entegrasyon testi (S5) |
| QA-6 | Backend satır kapsamı en az %60 | JaCoCo raporu CI'da |
| QA-7 | PR'lar CI başarılı olmadan ve en az bir üye onaylamadan ana dala birleşmez | GitHub Actions + dal koruma kuralı |
| QA-8 | Backend modülleri ayrı paketlerde, paketler arasında döngü yok | ArchUnit testi (4.1) |
| QA-9 | Docker 28 kurulu temiz Ubuntu 24.04'te README adımlarıyla 30 dk içinde kurulum | README, `.env.example`, tek komut |
| QA-10 | Ortama özgü ayarlar (alan adı, SMTP, bot token, saklama süreleri) kod değişmeden ortam değişkeniyle değişir | Bölüm 12.2 |

### 11.4 Diğer isterler

- OR-1 PostgreSQL 18, UTF-8; zaman damgaları `timestamptz`, UTC.
- OR-2 Şema değişiklikleri Flyway sürümlü betikleriyle, açılışta otomatik uygulanır.
- OR-3 Ham alarm gövdesi `jsonb`; ilişkiler yabancı anahtarla korunur.
- OR-4 Olay tablosunda (servis, parmak izi, durum) ve (açılış zamanı) için dizin.
- OR-5 KVKK'ya uyum (SEC-12 - SEC-15); kurulum kılavuzu sistemi kuran şirketin veri sorumlusu olduğunu belirtir.
- OR-6 Açık kaynak bileşenlerin lisans ve NOTICE metinleri `THIRD-PARTY-NOTICES` dosyasında; GPL yok.
- OR-7 Telegram botu yalnızca kendisini başlatan kullanıcılara, yalnızca olay ve nöbet bildirimi gönderir.
- OR-8 Arayüz, e-posta, Telegram ve PDF metinleri Türkçe; Türkçe karakterler doğru görünür.
- OR-9 Tarih, saat, sayı Türkiye biçiminde (`dd.MM.yyyy`, 24 saat, `1.234,5`), Europe/Istanbul.
- OR-10 Arayüz metinleri koda gömülmez, anahtarlı kaynak dosyalarında tutulur.

### 11.5 Saklama süreleri (İsterler Tablo 31)

`RetentionJob` her gece 02:00'de (Europe/Istanbul) çalışır. Süreler ortam değişkeniyle değiştirilebilir (QA-10).

| Veri | Süre | Süre dolunca |
|---|---|---|
| Kullanıcı adı, soyadı, e-postası | Hesap açık olduğu sürece | Kapatılınca 30 gün sonra: ad "Silinmiş", soyad "kullanıcı", e-posta `deleted-{id}@invalid`, parola ve Telegram kimliği null, durum ANONYMIZED. Geçmiş olaylarda "silinmiş kullanıcı" görünür. |
| Telegram sohbet kimliği | Bağlantı kaldırılana kadar | Silinir |
| Nöbet takvimi kayıtları | 1 yıl | `effective_to` 1 yıldan eski sürümlerin `rotation_member.user_id` ve eski takasların `replacement_user_id` alanı null olur |
| Olay işlem kayıtları ve denetim izi | 2 yıl (`RETENTION_AUDIT_DAYS=730`) | Silinir |
| Abone e-postası | İptal edilene kadar; onaylanmayan 24 saat | Silinir |
| Oturum kayıtları (giriş denetim kayıtları, IP) | 90 gün | Silinir |

## 12. Kurulum ve ortamlar

### 12.1 Depo yapısı

```
alertflow/
├── CLAUDE.md
├── README.md                     kurulum kılavuzu (Docker Compose, env, HTTPS, yedekten dönüş)
├── THIRD-PARTY-NOTICES
├── .env.example
├── .github/
│   ├── workflows/ci.yml
│   └── dependabot.yml
├── backend/                      Spring Boot, Maven
│   ├── src/main/java/com/alertflow/...
│   ├── src/main/resources/
│   │   ├── db/migration/         Flyway
│   │   ├── templates/mail/       Thymeleaf e-posta şablonları
│   │   ├── kvkk/                 aydınlatma metinleri
│   │   └── fonts/                Noto Sans
│   └── Dockerfile
├── frontend/                     React + Vite
│   ├── src/{api,auth,components,i18n,pages,utils}/
│   └── Dockerfile                build + nginx imajı
├── deploy/
│   ├── docker-compose.yml        prod
│   ├── docker-compose.dev.yml    dev: postgres + mailpit
│   ├── nginx/alertflow.conf
│   └── backup/                   pg_dump betiği
├── scripts/
│   ├── test-alarm.sh             test alarmı gönderir
│   └── k6/                       yük testleri (Faz 3)
└── docs/
    ├── PRD.md                    bu belge
    ├── entegrasyon.md            Alertmanager ve genel webhook kılavuzu, örnek alertmanager.yml
    └── owasp-kontrol.md
```

### 12.2 Ortam değişkenleri

| Değişken | Örnek | Açıklama |
|---|---|---|
| `APP_BASE_URL` | `https://alertflow.duckdns.org` | Bağlantılarda kullanılır |
| `DOMAIN`, `LETSENCRYPT_EMAIL` | | certbot |
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD` | | PostgreSQL |
| `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD` | `smtp-relay.brevo.com`, `587` | SEC-15 |
| `MAIL_FROM` | `AlertFlow <bildirim@...>` | |
| `TELEGRAM_BOT_TOKEN`, `TELEGRAM_BOT_USERNAME` | | Boşsa Telegram kapalı |
| `APP_SIGNING_SECRET` | 32+ bayt rastgele | HMAC anahtarı |
| `INITIAL_ADMIN_EMAIL`, `INITIAL_ADMIN_PASSWORD` | | İlk açılışta yönetici |
| `ESCALATION_SECONDS_PER_MINUTE` | `60` | Demo/test için 4.3 |
| `RETENTION_DEACTIVATED_USER_DAYS`, `RETENTION_AUDIT_DAYS`, `RETENTION_LOGIN_DAYS`, `RETENTION_ROTATION_DAYS` | `30`, `730`, `90`, `365` | 11.5 |
| `SPRING_PROFILES_ACTIVE` | `prod` / `dev` | |

Günlükler standart çıktıya JSON satırları olarak yazılır: `logging.structured.format.console=logstash` (IF-7).

### 12.3 Docker Compose

Prod (`deploy/docker-compose.yml`):

- `nginx`: frontend imajı (build edilmiş statik dosyalar + Nginx), 80 ve 443 portları, certbot sertifika birimi.
- `app`: backend imajı (`eclipse-temurin:21-jre` tabanlı, çok aşamalı build), yalnızca iç ağda 8080, healthcheck `/actuator/health`.
- `db`: `postgres:18`, kalıcı birim, yalnızca iç ağ.
- `certbot`: webroot ile sertifika alır, 12 saatte bir `renew` dener.
- `backup`: her gün 03:00'te `pg_dump`, 7 günlük + 4 haftalık döndürme, ayrı birime.
- Tümü `restart: unless-stopped`, bellek sınırlarıyla (PERF-8).

Dev (`deploy/docker-compose.dev.yml`): `postgres:18` ve Mailpit (SMTP 1025, arayüz 8025). Backend `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev`, frontend `npm run dev`.

Nginx: 80'den 301 ile HTTPS'e (IF-9), TLS 1.2 ve 1.3, HSTS en az 1 yıl, gzip, SPA için `try_files $uri /index.html`, `/api/` ve `/actuator/health` için `proxy_pass http://app:8080`, `client_max_body_size 1m`, `X-Forwarded-For` başlığı (uygulama istek sınırı ve denetim izi için gerçek IP'yi buradan alır; `server.forward-headers-strategy=native`).

### 12.4 CI (GitHub Actions)

- Backend: `./mvnw -B verify` (Testcontainers, JaCoCo raporu, %60 altında başarısız, QA-6).
- Frontend: `npm ci`, `npm run lint`, `npm test`, `npm run build`.
- Ana dala doğrudan push kapalı, PR + yeşil CI + 1 onay (QA-7).
- Dependabot (Maven, npm, GitHub Actions, Docker) haftalık; secret scanning açık (SEC-7).

### 12.5 Demo verisi ve test araçları

- `dev` profilinde ilk açılışta örnek veri: 5 kurgusal kullanıcı (ör. Ayşe Yılmaz, Emre Kaya), 2 ekip (Backend, Altyapı), 3 servis (Sipariş API, Web sitesi, Ödeme servisi), rotasyonlar ve varsayılan kurallar. Prod'da örnek veri yüklenmez.
- `scripts/test-alarm.sh <base_url> <anahtar> [critical|warning|info] [firing|resolved] [fingerprint]`: Alertmanager biçiminde test alarmı gönderir.
- `scripts/k6/`: PERF-4, PERF-5, PERF-6 betikleri (Faz 3).
- `scripts/seed-history.sql` veya benzeri: PERF-7 için 10.000 olaylık test verisi (Faz 3).

## 13. Kabul senaryoları

Bu senaryolar Testcontainers ile entegrasyon testi olarak yazılır (test profilinde `seconds-per-minute=1`, Telegram ve SMTP için sahte (fake) istemciler). Test adlarında senaryo ve ister kimliği geçer.

| No | Senaryo | Beklenen | İsterler |
|---|---|---|---|
| S1 | Backend ekibinin nöbetçisi Emre; Sipariş API'ye `critical` firing alarm gelir | 202; OLY-1 TRIGGERED; servis Büyük Kesinti; Emre'ye Telegram + e-posta 10 sn içinde; timeline'da alarm ve bildirim kayıtları | FR-4.2.1-9, FR-4.3.1-2, FR-4.3.9, PERF-1, BR-9 |
| S2 | Aynı fingerprint ile ikinci firing alarm | Yeni olay yok; alert_count 2; yeni bildirim yok | FR-4.2.5, FR-4.2.7 |
| S3 | Kimse üstlenmez (Kademe 1 bekleme 5 "dk") | Süre dolunca Kademe 2 kişileri bildirilir; sapma ≤ 30 sn; timeline ESCALATED | FR-4.3.3-4, PERF-2 |
| S4 | Kademe 2 de üstlenmez, tekrar sayısı 2 | Son kademeye 2 kez yeniden bildirim, sonra `unanswered = true`, yöneticilere e-posta; olay hâlâ üstlenilebilir | FR-4.3.7 |
| S5 | Kademe 1 beklemesi sürerken uygulama durdurulup başlatılır | Kademe 2 bildirimi açılıştan sonra ≤ 30 sn içinde gider; çift bildirim yok | FR-4.3.10, QA-5, SEC-16 |
| S6 | Telegram callback ile üstlenme | ACKNOWLEDGED; Quartz işleri silinmiş; Telegram mesajı güncellendi; diğer alıcılara bilgi gitti; MTTA hesaplanabilir | FR-4.4.1, FR-4.4.3, FR-4.4.6, FR-4.4.7, FR-4.4.9 |
| S7 | İki kullanıcı aynı anda üstlenir | Biri başarılı, diğeri 409 ve "…tarafından üstlenildi (…)" | FR-4.4.5 |
| S8 | E-posta bağlantısını açmak (GET) | Olay durumu değişmez; POST ile üstlenilir; süresi dolmuş token 410 | 4.4-A1, FR-4.4.3 |
| S9 | Yetkisiz kullanıcı (başka ekibin NM'si, yalnızca SA rolü olan) üstlenmeye çalışır | 403, denetim izi | FR-4.4.8, BR-2, FR-4.1.6 |
| S10 | Güncelleme: aşama Neden Belirlendi, impact Kısmi Kesinti, kamuya açık mesaj | Timeline; servis Kısmi Kesinti; `/public/status` mesajı gösterir, iç not yok; onaylı abonelere e-posta | FR-4.5.1-8, FR-4.9.4, FR-4.9.6 |
| S11 | Kapatma | RESOLVED; servis Çalışıyor; kapanış mesajı yayımlanır; aynı fingerprint ile yeni alarm yeni olay açar | FR-4.6.1-7, BR-6 |
| S12 | `resolved` alarm, olay henüz üstlenilmemiş | Timeline "Kaynak alarm çözüldü"; yükseltme durur; olay açık | FR-4.2.10 |
| S13 | `info` alarm | Olay açılır, bildirim ve yükseltme yok, servis durumu değişmez | FR-4.2.11, BR-9 |
| S14 | Geçersiz anahtar / pasif servis / bozuk gövde / dakikada 61. istek | 401 + güvenlik günlüğü / 401 / 400 + alanlar / 429 | FR-4.2.12, FR-4.13.7, FR-4.2.13, IF-16 |
| S15 | Takvimde boşluk varken olay açılır | Kademe 1 atlanır, Kademe 2 bildirilir, yöneticilere "Nöbet takviminde boşluk" | FR-4.3.6 |
| S16 | Takas tanımlı aralıkta olay açılır | Takastaki kişi bildirilir | FR-4.11.3, FR-4.11.4 |
| S17 | Kural açık olay varken değiştirilir | Açık olay eski kopyaya göre, yeni olay yeni kurala göre yükseltilir | FR-4.3.11, FR-4.12.7 |
| S18 | Rapor: taslak, eksik alanla yayımlama, tam yayımlama, düzenleme denemesi, PDF | 400 alan listesi; PUBLISHED; 409; PDF'te Türkçe karakterler | FR-4.7.1-6 |
| S19 | Abonelik: istek, onaysız olayda e-posta yok, onay, sadece seçilen servis, çıkış | Akış doğru; çıkışta kayıt silinir | FR-4.10.1-7 |
| S20 | 5 hatalı giriş | Hesap 15 dk kilitli | FR-4.1.2 |
| S21 | Son aktif SA'yı kapatma, kendi hesabını kapatma | 409 | FR-4.14.7, BR-13 |
| S22 | Ekip silme (servisi var) / servis silme (olayı var) | 409 | FR-4.15.4, FR-4.13.6, BR-14 |

## 14. Fazlar

| Faz | Kapsam | Bitti sayılması için |
|---|---|---|
| 0 | Depo yapısı, `CLAUDE.md`, Maven ve Vite projeleri, dev compose, Flyway V1 (tüm tablolar) ve V2 (Quartz), hata modeli (IF-11), Clock, denetim izi altyapısı, giriş/çıkış/oturum/CSRF/kilitleme, ilk yönetici, frontend iskeleti (router, panel düzeni, rol menüsü, giriş sayfası, i18n, API istemcisi), CI | Dev ortamında giriş çalışıyor, CI yeşil |
| 1 | Kullanıcı (etkinleştirme e-postası dahil), ekip, servis, yükseltme kuralı, rotasyon ve takas yönetimi; webhook; olay yaşam döngüsü; yükseltme; Telegram botu ve bağlama; e-postalar; üç yoldan üstlenme; güncelleme ve kapatma; durum sayfası (aboneliksiz); prod compose ve sunucuya ilk kurulum | S1-S17, S20-S22 geçiyor; sunucuda HTTPS ile çalışıyor |
| 2 | Olay raporu ve PDF; olay geçmişi ve nöbet yükü; abonelik; parola sıfırlama; günlük yedek | S18-S19 geçiyor; K4 (20 Aralık) |
| 3 | Retention işi; FR-4.11.8 ve FR-4.7.7 hatırlatmaları; şifreli sunucu dışı yedek; ArchUnit; JaCoCo %60; k6 betikleri ve PERF-7 verisi; Lighthouse ve axe düzeltmeleri; form "?" yardımları; `THIRD-PARTY-NOTICES`; `docs/entegrasyon.md`; OWASP kontrol listesi | Pilot sırasında tamamlanır |

Süre daralırsa Faz 3'teki şu isterler "Düşük" sayılır ve sürüm 1.0'dan sonraya kalabilir: PERF-4 - PERF-8 ölçümleri, QA-8, QA-9 denemesi, SEC-11'in sunucu dışı şifreli kopya kısmı, FR-4.11.8, FR-4.7.7. OR-10 için basit `tr.json` yaklaşımı baştan kullanıldığı için ek iş çıkarmaz. İsterler Raporu'ndaki öncelikler de buna göre güncellenmeli.

### 14.1 İş paketleri ve paketler

Fizibilite raporundaki iş paketleri ile kod paketlerinin eşleşmesi. Ekip üyeleri kendi paketlerinde ayrı dallarda paralel Claude Code oturumları açabilir.

| İş paketi | Sorumlu | Kod |
|---|---|---|
| İP5 Altyapı | Veli | `deploy/`, CI, `common`, `auth`, Faz 0 |
| İP6 Alarm ve yükseltme | Veli | `webhook`, `incident`, `escalation`, `notification` |
| İP7 Nöbet ve yönetim | Mintesnot | `oncall`, `admin` |
| İP8 Frontend | Emine Selin | `frontend/` |
| İP9 Olay raporu | Mintesnot | `reporting`, `statuspage` aboneliği |
| İP10 Test | Anes | Bölüm 13 senaryoları, kabul test listesi, k6, Lighthouse/axe |

## 15. Claude Code çalışma kuralları (Faz 0'da CLAUDE.md'ye kopyala)

- Bu PRD tek gerçek kaynaktır: `docs/PRD.md`. Her faza başlamadan önce ilgili bölümleri oku, plan modunda bir plan çıkar ve onay al.
- Küçük, test edilebilir adımlarla ilerle. Her özellik için önce entegrasyon testinin iskeletini yaz, sonra kodu.
- Test adlarında ister kimliği geçsin: `@DisplayName("FR-4.2.7 tekrar alarm mevcut olaya eklenir, bildirim gitmez")`.
- Commit mesajları Conventional Commits biçiminde, ister kimliğiyle: `feat(incident): tekrar alarmı tekilleştir (FR-4.2.5, FR-4.2.7)`.
- Her iş ayrı dalda, PR ile birleşir (QA-7). Ana dala doğrudan commit atma.
- Kapsam dışı (2.2) hiçbir şeyi ekleme. Gerekli görürsen önce sor.
- Kod, sınıf, tablo, sütun, API alan adları İngilizce; arayüz, e-posta, Telegram ve PDF metinleri Türkçe ve `tr.json` / şablonlardan gelir. Hata gövdesi alanları IF-11'e göre Türkçe: `kod`, `mesaj`, `alanlar`, `hataKimligi`.
- Spring Boot 4 / Spring Security 7 / Jackson 3 API'lerini kullan. Boot 3'e ait örnekleri doğrulamadan kopyalama; deprecated API kullanma.
- Zaman için her yerde enjekte edilen `Clock`.
- Gizli bilgi koda, teste veya commit'e girmez. Yeni ortam değişkeni eklersen `.env.example` ve README'yi güncelle.
- Yeni bağımlılık eklerken lisansını kontrol et (GPL/AGPL/LGPL yok) ve `THIRD-PARTY-NOTICES`'e ekle.
- Komutlar: backend `cd backend && ./mvnw verify`; frontend `cd frontend && npm run lint && npm test && npm run build`; dev ortamı `docker compose -f deploy/docker-compose.dev.yml up -d`.
- Bir fazı bitirince Bölüm 13'teki ilgili senaryoların sonucunu ve kalan işleri kısa bir listeyle raporla.
- PRD ile kod arasında çelişki görürsen PRD'yi sessizce değiştirme; dur ve sor.

## 16. Bilinen tuzaklar

- **Locale:** E-posta normalizasyonunda `toLowerCase(Locale.ROOT)` kullan. Türkçe locale'de `"I".toLowerCase()` `ı` olur ve e-posta eşleşmesini bozar. Türkçe büyük harf gereken etiketleri sabit metin olarak tut (`KRİTİK`).
- **Türkçe ekler:** Dinamik metinlerde sayı ve saatlere ek getirme ("03:15'te", "Kademe 3'e"); ek sayıya göre değişir ve kolayca yanlış çıkar. Cümleyi eksiz kur: "OLY-142 üstlenildi (03:15)", "Yükseltildi: Kademe 3".
- **Telegram `callback_data` en fazla 64 bayt.** Token biçimi 6.7'deki gibi.
- **Telegram long polling:** başlangıçta `deleteWebhook` çağır (webhook tanımlıysa `getUpdates` 409 döner). `getUpdates` için `timeout=30`, `allowed_updates=["message","callback_query"]`, `offset = son update_id + 1`. Her `callback_query`'ye `answerCallbackQuery` ile yanıt ver. Polling tek iş parçacığında, uygulama kapanırken düzgün dursun.
- **Quartz:** tabloları Flyway oluşturur (`initialize-schema=never`). Job data'da entity değil sayılar. Misfire: fire now. İşler idempotent. Trigger'ları olay grubuna koy ki toplu iptal tek çağrı olsun.
- **Transaction sınırları:** olay kaydı ve ilk yükseltme işinin zamanlanması aynı transaction'da; dış çağrılar (Telegram, SMTP) transaction dışında.
- **Tekilleştirme yarışı:** kısmi unique index ihlalini yakalayıp tekrar alarmı olarak işle; aynı transaction'ı yeniden kullanma, yeni transaction aç.
- **Üstlenme yarışı:** koşullu `UPDATE ... WHERE status='TRIGGERED'`, etkilenen satır sayısına bak.
- **E-posta önizlemesi:** GET istekleri durum değiştirmez (üstlenme, abonelik onayı ve çıkış sayfaları butonla POST yapar).
- **Spring Boot 4:** Flyway için `spring-boot-starter-flyway` gerekir, yalnızca `flyway-core` eklemek otomatik yapılandırmayı açmaz; PostgreSQL için `flyway-database-postgresql` de eklenmeli. Starter adlarını start.spring.io'dan doğrula.
- **Jackson ve zaman:** `OffsetDateTime` alanlarını Europe/Istanbul farkıyla yaz; `WRITE_DATES_AS_TIMESTAMPS` kapalı.
- **Gerçek IP:** Nginx arkasında istek sınırı ve denetim izi için `X-Forwarded-For` kullan; `server.forward-headers-strategy=native`.
- **PDF fontu:** PDFBox'un standart 14 fontu Türkçe karakterleri göstermez; Noto Sans TTF'yi `PDType0Font.load` ile göm.
- **Brevo kotası:** günde 300 e-posta. Testlerde gerçek SMTP kullanma; dev'de Mailpit.
- **Oturum çerezi:** dev'de HTTP olduğu için `Secure` bayrağı yalnızca prod profilinde açık.

## 17. İsterler Raporu'ndan farklar ve PRD kararları

Ekip bu maddeleri İsterler Raporu'na ve gerekiyorsa EA modellerine işlemeli.

| No | Konu | Karar |
|---|---|---|
| D1 | Kod adları | İngilizce; EA sınıflarıyla eşleşme Bölüm 5'te. Türkçe ad istenirse Faz 0'dan önce değiştirilmeli. |
| D2 | Olay etkisi | `Incident.impact` alanı eklendi (FR-4.5.6 ve BR-9 için gerekli). Sınıf diyagramına eklenmeli. |
| D3 | Rotasyon | Sürümlü tutuluyor (`RotationVersion`), FR-4.11.9 ve FR-4.8.5 için. |
| D4 | Yükseltme durdurma | `Incident.escalationStopped` bayrağı (FR-4.2.10 sonrası yarışan işler için). |
| D5 | Webhook 400 | FR-4.2.13 eklenmesi önerilir; Tablo 27'deki satır buna bağlanmalı. |
| D6 | Telegram aktörü | Olayı Üstlen'de Telegram ikincil aktör; use-case diyagramı ve Tablo 5 güncellenmeli. |
| D7 | Olay Geçmişini Görüntüle | Öncelik Orta (raporda Düşük). |
| D8 | Önem eşlemesi | Alertmanager'da `severity` yoksa veya tanınmıyorsa Uyarı. |
| D9 | Kamuya açık aşama adı | TRIGGERED ve ACKNOWLEDGED için "Sorun tespit edildi". Olay başlığı durum sayfasında gösterilmez. |
| D10 | Telegram bağlama denemeleri | 5 hatalı deneme sohbet bazında sayılır, sonra 10 dk ret (4.1-A1 uyarlaması). |
| D11 | Varsayılan kural | SUPERVISOR yoksa yalnızca Kademe 1 ve uyarı. |
| D12 | SMTP yeniden deneme | 60 sn sonra 1 kez. |
| D13 | Zaman ölçeği | `ESCALATION_SECONDS_PER_MINUTE` test ve demo için. |
| D14 | PDF | Apache PDFBox + Noto Sans (TBD-2 kapandı). |
| D15 | Frontend araçları | Vite, React Router, TanStack Query. Raporlarda Vite yazmaya gerek yok; fizibilitedeki gibi "React 19" yeterli. |
| D16 | Abonelikten çıkma | Sayfa + düğme (4.10-A4) ve e-posta istemcileri için `List-Unsubscribe-Post` tek tıklama (FR-4.10.5). |
| D17 | İlk yönetici | Ortam değişkenlerinden oluşturulur. |
