# AlertFlow

İzleme araçlarından (Prometheus Alertmanager, Zabbix, genel JSON webhook) gelen alarmı olaya dönüştüren, nöbetçiye Telegram ve e-posta ile bildiren, süresinde üstlenilmeyen olayı yükselten, durum sayfasını güncelleyen ve olay raporu üreten, kendi sunucunuza kurduğunuz olay yönetimi sistemi.

Ürün gereksinimleri: [docs/PRD.md](docs/PRD.md). Geliştirme kuralları: [CLAUDE.md](CLAUDE.md).

> Bu README Faz 0 durumundadır. Prod kurulum (Docker Compose, HTTPS, yedekten dönüş) Faz 1-2'de eklenecek.

## Geliştirme ortamı

Gerekenler: JDK 21+, Node.js 22.13+, Docker (Compose v2).

```bash
# 1. PostgreSQL 18 (localhost:5433) ve Mailpit (SMTP 1025, arayüz http://localhost:8025)
docker compose -f deploy/docker-compose.dev.yml up -d

# 2. Backend (http://localhost:8080). İlk açılışta Flyway şemayı kurar, ilk yönetici oluşturulur.
cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev

# 3. Frontend (http://localhost:5173), /api isteklerini backend'e yönlendirir
cd frontend && npm install && npm run dev
```

Dev profilinde ilk Sistem Yöneticisi `admin@alertflow.local` / `Yonetici2026` olarak oluşturulur (`INITIAL_ADMIN_EMAIL` ve `INITIAL_ADMIN_PASSWORD` ile değiştirilebilir). Bu değerler yalnızca geliştirme içindir.

8080 portu doluysa backend'i başka portta açıp Vite'a bildirin:

```bash
cd backend && SERVER_PORT=8081 ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

```bash
cd frontend && ALERTFLOW_API_URL=http://localhost:8081 npm run dev
```

### Deneme alarmı

Dev profilinde `ESCALATION_SECONDS_PER_MINUTE=1` varsayılandır: politikadaki 1 dakika 1 saniye sürer. Yönetim panelinde bir servis oluşturup anahtarını aldıktan sonra:

```bash
./scripts/test-alarm.sh http://localhost:8080 <servis-anahtarı> critical firing
```

Argümanlar: `<base_url> <anahtar> [critical|warning|info] [firing|resolved] [fingerprint]`. Aynı fingerprint ile `resolved` göndermek yükseltmeyi durdurur. Giden e-postalar Mailpit'te görünür: http://localhost:8025

## Testler

```bash
cd backend && ./mvnw verify
```

```bash
cd frontend && npm run lint && npm test && npm run build
```

Backend testleri Testcontainers ile gerçek PostgreSQL 18 kullanır; Docker'ın çalışıyor olması gerekir. Kapsam raporu: `backend/target/site/jacoco/index.html`.

## Ortam değişkenleri

Tüm değişkenler ve açıklamaları [.env.example](.env.example) dosyasındadır (PRD 12.2). `.env` dosyası git'e girmez.

### Telegram (dev)

Dev profili depo kökündeki `.env.local` dosyasını okur (git'e girmez, `.gitignore`: `.env.*`). Bot token'ını ve kullanıcı adını oraya yazın:

```properties
TELEGRAM_BOT_TOKEN=<BotFather'dan alınan token>
TELEGRAM_BOT_USERNAME=<bot kullanıcı adı, @ olmadan>
```

Token boşsa Telegram kapalıdır ve bildirimler yalnızca e-postayla gider. Bot long polling kullanır; dışarıdan erişilebilir bir adres gerekmez. Bağlamak için panelde Hesabım > "Telegram'ı Bağla".

API belgesi dev ortamında http://localhost:8080/api/docs adresindedir; prod'da yalnızca Sistem Yöneticisi erişir.
