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
