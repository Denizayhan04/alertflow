# AlertFlow

Webhook ile gelen alarmı olaya dönüştüren, nöbetçiye Telegram ve e-posta ile bildiren, yükselten, durum sayfasını güncelleyen ve olay raporu üreten, kendi sunucuna kurulan olay yönetimi sistemi. Tek kurulum tek şirket, arayüz yalnızca Türkçe.

Yığın: Java 21, Spring Boot 4.1.x (Spring Security 7, Hibernate 7, Jackson 3), Maven, PostgreSQL 18, Flyway, Quartz (JDBC), React 19 + Vite (JavaScript/JSX), Docker Compose, GitHub Actions. Ayrıntı: `docs/PRD.md` Bölüm 3.

## Çalışma kuralları (PRD Bölüm 15)

- Bu PRD tek gerçek kaynaktır: `docs/PRD.md`. Her faza başlamadan önce ilgili bölümleri oku, plan modunda bir plan çıkar ve onay al.
- Küçük, test edilebilir adımlarla ilerle. Her özellik için önce entegrasyon testinin iskeletini yaz, sonra kodu.
- Test adlarında ister kimliği geçsin: `@DisplayName("FR-4.2.7 tekrar alarm mevcut olaya eklenir, bildirim gitmez")`.
- Commit mesajları Conventional Commits biçiminde, ister kimliğiyle: `feat(incident): tekrar alarmı tekilleştir (FR-4.2.5, FR-4.2.7)`.
- Her iş ayrı dalda, PR ile birleşir (QA-7). Ana dala doğrudan commit atma.
- Kapsam dışı (PRD 2.2) hiçbir şeyi ekleme. Gerekli görürsen önce sor.
- Kod, sınıf, tablo, sütun, API alan adları İngilizce; arayüz, e-posta, Telegram ve PDF metinleri Türkçe ve `tr.json` / şablonlardan gelir. Hata gövdesi alanları IF-11'e göre Türkçe: `kod`, `mesaj`, `alanlar`, `hataKimligi`.
- Spring Boot 4 / Spring Security 7 / Jackson 3 API'lerini kullan. Boot 3'e ait örnekleri doğrulamadan kopyalama; deprecated API kullanma.
- Zaman için her yerde enjekte edilen `Clock`.
- Gizli bilgi koda, teste veya commit'e girmez. Yeni ortam değişkeni eklersen `.env.example` ve README'yi güncelle.
- Yeni bağımlılık eklerken lisansını kontrol et (GPL/AGPL/LGPL yok) ve `THIRD-PARTY-NOTICES`'e ekle.
- Bir fazı bitirince PRD Bölüm 13'teki ilgili senaryoların sonucunu ve kalan işleri kısa bir listeyle raporla.
- PRD ile kod arasında çelişki görürsen PRD'yi sessizce değiştirme; dur ve sor.

Çelişkide öncelik: PRD > İsterler Raporu > kendi varsayımın. PRD'de cevabı olmayan ve sonradan değiştirmesi pahalı bir karar çıkarsa dur ve sor.

## Komutlar

```bash
# Backend
cd backend && ./mvnw verify

# Frontend
cd frontend && npm run lint && npm test && npm run build

# Dev ortamı (PostgreSQL 18 + Mailpit: SMTP 1025, arayüz 8025)
docker compose -f deploy/docker-compose.dev.yml up -d

# Uygulamayı dev profilinde çalıştır
cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
cd frontend && npm run dev   # /api → http://localhost:8080 proxy
```

## Hızlı başvuru

- Paket yapısı ve bağımlılık kuralları: PRD 4.1 (`com.alertflow.{webhook,incident,oncall,escalation,notification,reporting,statuspage,admin,auth,common}`; döngü yok, başka paketin repository'sine doğrudan erişim yok, gerekirse application event).
- Zaman: DB `timestamptz` UTC; API ISO 8601 Europe/Istanbul farkıyla; arayüz `dd.MM.yyyy HH:mm`. `LocalDateTime.now()` / parametresiz `Instant.now()` yasak (PRD 4.2).
- Şema: PRD 5.1 → Flyway `V1__init.sql`, Quartz → `V2__quartz.sql`, `spring.quartz.jdbc.initialize-schema=never`.
- Hata modeli ve kodlar: PRD 7.17. Yetki matrisi: PRD 8. API listesi: PRD 9. Arayüz rotaları: PRD 10.1.
- Kabul senaryoları (S1-S22): PRD 13. Fazlar: PRD 14.
- **Bilinen tuzaklar: PRD 16'yı koda başlamadan oku** (Locale.ROOT, Türkçe ekler, Telegram 64 bayt, Quartz, transaction sınırları, Boot 4 Flyway starter'ı, Secure çerez yalnızca prod).
