# Ölçümler (Faz 3)

Bu ölçümler **geliştirici makinesinde** (macOS, yerel PostgreSQL 18 kapsayıcısı, dev profili) alındı. Pilot sunucusunun donanımı ve ağı farklı olacağı için asıl kabul ölçümü sunucu kurulduktan sonra aynı betiklerle tekrarlanmalıdır.

## Durum sayfası: Lighthouse (PERF-3, QA-3)

- Araç: Lighthouse 13.7.0, masaüstü profili (`--preset=desktop`), headless Chrome.
- Sayfa: `npm run build` + `vite preview` ile servis edilen `/durum`, gerçek dev backend'e bağlı.
- Tarih: 08.12.2026, 3 ölçüm.

| Ölçüm | Performans | Erişilebilirlik | En iyi uygulamalar | LCP |
|---|---|---|---|---|
| 1 | 100 | 100 | 100 | 0,6 sn |
| 2 | 100 | 100 | 100 | 0,5 sn |
| 3 | 100 | 100 | 100 | 0,5 sn |

- **PERF-3** (LCP < 2 sn, 3 ölçüm ortalaması): ortalama 0,54 sn, **geçti**.
- **QA-3** (erişilebilirlik en az 90): 100, **geçti**.
- Düzeltilen: eksik favicon tarayıcı konsoluna 404 hatası yazdırıyordu; `frontend/public/favicon.svg` eklendi.
- `vite preview` gzip yapmaz; prod'da Nginx gzip ve önbellek başlıkları ekler, sonuç daha iyi olmalıdır.

Tekrarlamak için:

```bash
cd frontend && npm run build && ALERTFLOW_API_URL=http://localhost:8081 npx vite preview --port 4173
npx lighthouse@13.7.0 http://localhost:4173/durum --preset=desktop --only-categories=performance,accessibility,best-practices
```

## axe (QA-3)

`frontend/src/pages/public/a11y.test.jsx`, `npm test` içinde çalışır. Durum sayfası, üstlenme sayfası ve abonelik formunda axe-core 4.14.1 ile kritik veya ciddi ihlal yoktur. jsdom renk hesaplamadığı için kontrast denetimi Lighthouse'ta yapılır.

## Yük ve sorgu ölçümleri (PERF-4 - PERF-7)

Ortam: geliştirici makinesi. Ölçüm için ayrı, geçici bir `alertflow_perf` veritabanı açıldı ve backend ikinci bir örnek olarak `8090` portunda (`dev` profili, `-Xmx768m`, Telegram kapalı) bu veritabanıyla çalıştırıldı. Böylece dev verisine dokunulmadı. Ölçümden sonra veritabanı silindi. Araç: k6 2.4.0. Tarih: 08.12.2026.

Veri: `scripts/seed-history.sql` ile 100 kullanıcı, 10 ekip, 50 servis, son 1 yıla yayılmış 10.000 olay ve 100.000 alarm.

| İster | Senaryo | Sonuç | Hedef | Durum |
|---|---|---|---|---|
| PERF-4 | Saniyede 10 webhook, 60 sn (601 istek, 50 servis anahtarına dağıtılmış) | 0 hata; 601 alarmın hepsi kaydedildi (100.000 → 100.601); p95 27,6 ms | kayıpsız, p95 < 500 ms | geçti |
| PERF-5 | 20 eşzamanlı panel kullanıcısı, 60 sn (olay listesi, geçmiş, özet) | 3.542 istek; p95 51,7 ms | p95 < 1 sn | geçti |
| PERF-6 | 200 eşzamanlı durum sayfası ziyaretçisi, 60 sn | 12.000 istek, 0 hata; p95 31,2 ms | %99 hatasız, p95 < 2 sn | geçti |
| PERF-7 | 1 yıllık geçmiş: liste, özet, nöbet yükü (3 tekrar) | en yavaş: ilk özet sorgusu 0,23 sn; sonra 0,01-0,10 sn | < 3 sn | geçti |

Notlar:

- PERF-5'te k6'nın saydığı tek başarısız istek, kurulumda girişten önce gönderilen `GET /auth/me` çağrısının beklenen 401 yanıtıdır.
- Panel betiği tek bir oturumu bütün sanal kullanıcılara paylaştırır. Böylece giriş istek sınırına (dakikada 10) takılmaz.
- Bilgi için (PERF-8 değil, o normal yükte ve prod compose'ta ölçülür): yük sonrası backend RSS 561 MB, PostgreSQL kapsayıcısı 215 MB.

Tekrarlamak için (boş bir ölçüm veritabanında, değerleri kendiniz üretin, betiklere yazmayın):

```bash
# 1) Boş veritabanı aç, backend'i ona bağlı başlat (Flyway şemayı kurar)
SERVER_PORT=8090 DB_NAME=alertflow_perf TELEGRAM_BOT_TOKEN= java -jar backend/target/alertflow-*.jar --spring.profiles.active=dev
# 2) Veri
psql -v perf_password="$PERF_PASSWORD" -v perf_key_prefix="$PERF_KEY_PREFIX" -d alertflow_perf -f scripts/seed-history.sql
# 3) Yük
BASE_URL=http://localhost:8090 PERF_KEY_PREFIX=$PERF_KEY_PREFIX k6 run scripts/k6/webhook.js
BASE_URL=http://localhost:8090 PERF_EMAIL=perf-sup@example.test PERF_PASSWORD=$PERF_PASSWORD k6 run scripts/k6/panel.js
BASE_URL=http://localhost:8090 k6 run scripts/k6/status.js
```

k6 AGPL-3.0 lisanslı ayrı bir ölçüm aracıdır; projeye bağlanmaz ve dağıtılmaz.
