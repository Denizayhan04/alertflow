# AlertFlow

İzleme araçlarından (Prometheus Alertmanager, Zabbix, genel JSON webhook) gelen alarmı olaya dönüştüren, nöbetçiye Telegram ve e-posta ile bildiren, süresinde üstlenilmeyen olayı yükselten, durum sayfasını güncelleyen ve olay raporu üreten, kendi sunucunuza kurduğunuz olay yönetimi sistemi.

Ürün gereksinimleri: [docs/PRD.md](docs/PRD.md). Geliştirme kuralları: [CLAUDE.md](CLAUDE.md).

Diğer belgeler:

- [docs/entegrasyon.md](docs/entegrasyon.md): Alertmanager ve genel webhook ile alarm gönderme
- [docs/owasp-kontrol.md](docs/owasp-kontrol.md): OWASP Top 10 kontrol listesi (SEC-8)
- [docs/olcumler.md](docs/olcumler.md): Lighthouse ve k6 ölçümleri, nasıl tekrarlanacağı
- [THIRD-PARTY-NOTICES](THIRD-PARTY-NOTICES): üçüncü taraf bileşenler ve lisansları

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

## Prod kurulum (Docker Compose)

Gereksinimler: Docker Engine ve Compose eklentisi kurulu, en az 4 GB belleği olan bir Linux sunucu; alan adınızın DNS kaydı bu sunucuyu gösteriyor; 80 ve 443 portları dışarıya açık.

Sistemi kuran şirket, AlertFlow'da işlenen kişisel verilerin (kullanıcı ad-soyad, e-posta, Telegram sohbet kimliği, abone e-postaları) veri sorumlusudur (KVKK, OR-5).

1. Depoyu sunucuya alın ve ortam dosyasını hazırlayın:

   ```bash
   cp .env.example .env
   chmod 600 .env
   ```

   `.env` içinde en az şunları doldurun: `APP_BASE_URL` (`https://<alan adı>`), `DOMAIN`, `LETSENCRYPT_EMAIL`, `DB_PASSWORD`, `SMTP_*`, `MAIL_FROM`, `APP_SIGNING_SECRET` (`openssl rand -base64 48`), `INITIAL_ADMIN_EMAIL`, `INITIAL_ADMIN_PASSWORD`. Telegram isteğe bağlıdır. `APP_SIGNING_SECRET` 32 bayttan kısaysa ya da veritabanı boşken ilk yönetici bilgileri eksikse uygulama açılmaz.

2. Kapsayıcıları başlatın (ilk derleme birkaç dakika sürer):

   ```bash
   docker compose --env-file .env -f deploy/docker-compose.yml up -d --build
   ```

   Nginx ilk açılışta geçici, kendinden imzalı bir sertifikayla başlar.

3. Let's Encrypt sertifikasını alın:

   ```bash
   sh deploy/init-cert.sh
   ```

   certbot sertifikayı 12 saatte bir yenilemeyi dener; Nginx yenilenen sertifikayı 6 saatte bir yükler.

4. `https://<alan adı>/giris` adresinden `INITIAL_ADMIN_EMAIL` ile girin. Yönetici oluştuktan sonra `INITIAL_ADMIN_PASSWORD` satırını `.env` dosyasından silebilirsiniz.

Durum sayfası `https://<alan adı>/durum`, sağlık kontrolü `https://<alan adı>/actuator/health` adresindedir. Veritabanı ve uygulama portları dışarıya açılmaz; tüm trafik Nginx üzerinden HTTPS ile gelir (80'den 301 yönlendirme).

Güncelleme: `git pull` sonrası 2. adımdaki komutu yeniden çalıştırın. Günlükler: `docker compose --env-file .env -f deploy/docker-compose.yml logs -f app`.

Yerel deneme için `.env` içinde `HTTP_PORT` ve `HTTPS_PORT` farklı portlara ayarlanabilir (ör. 8088, 8443). Bu durumda tarayıcı kendinden imzalı sertifika uyarısı verir.

## Yedekleme

Prod compose'taki `backup` servisi her gün 03:00'te (İstanbul saati) `pg_dump -Fc` ile yedek alır ve `backups` birimine yazar:

- `/backups/daily/alertflow-YYYY-MM-DD.dump`: son 7 gün
- `/backups/weekly/alertflow-YYYY-MM-DD.dump`: pazar yedekleri, son 4 hafta

Kısaltma: `C="docker compose --env-file .env -f deploy/docker-compose.yml"`.

Elle yedek almak ve yedekleri listelemek:

```bash
$C exec backup sh /usr/local/bin/backup.sh now
$C exec backup ls -lh /backups/daily /backups/weekly
```

Yedeği sunucudan dışarı almak (ör. kendi bilgisayarınıza `scp` ile çekmek için önce sunucuya kopyalayın):

```bash
$C cp backup:/backups/daily/alertflow-2026-12-20.dump ./alertflow-2026-12-20.dump
```

Yedekten dönüş (mevcut veri yedektekiyle değiştirilir; önce uygulamayı durdurun):

```bash
$C stop app
$C cp ./alertflow-2026-12-20.dump backup:/tmp/restore.dump
$C exec backup sh -c 'PGPASSWORD="$DB_PASSWORD" pg_restore -h db -U "$DB_USER" -d "$DB_NAME" --clean --if-exists --no-owner /tmp/restore.dump'
$C start app
```

**Risk:** Veritabanı ve yedekler şimdilik aynı sunucuda duruyor; sunucu ya da disk kaybında yedekler de gider. Şifreli, sunucu dışı kopya (SEC-11) henüz yapılmadı; hedef konum kararı bekliyor (TBD-3). O zamana kadar önemli yedekleri düzenli olarak sunucu dışına kopyalayın.

## Saklama süreleri

Her gece 02:00'de (İstanbul saati) çalışan iş saklama süresi dolan verileri temizler (PRD 11.5). Süreler `.env` içindeki `RETENTION_*` değişkenleriyle ayarlanır:

- 30 gün önce kapatılan hesaplar anonimleşir ve geçmişte "Silinmiş kullanıcı" olarak görünür.
- 90 günden eski giriş kayıtları silinir.
- 730 günden eski denetim ve olay işlem kayıtları silinir.
- 1 yıldan eski rotasyon kayıtlarında kişi bağı kaldırılır.
