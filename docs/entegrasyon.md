# Entegrasyon kılavuzu: alarm gönderme

AlertFlow, izleme sistemlerinden gelen alarmları webhook ile alır ve olaya dönüştürür (PRD 7.2). İki biçim desteklenir:

| Biçim | Adres | Kullanım |
|---|---|---|
| Alertmanager (sürüm 4) | `POST /api/v1/webhooks/alertmanager` | Prometheus Alertmanager |
| Genel webhook | `POST /api/v1/webhooks/generic` | Kendi betiğiniz veya başka bir izleme aracı |

## 1. Servis ve anahtar

1. Panelde **Servisler → Servis Ekle** ile izlenen servisi tanımlayın ve entegrasyon türünü seçin.
2. Kaydedince webhook anahtarı (`af_` ile başlar) **yalnızca bir kez** gösterilir. Anahtarı kopyalayıp izleme sisteminin gizli ayarlarına koyun. AlertFlow anahtarın kendisini değil, yalnızca SHA-256 özetini saklar.
3. Anahtar sızarsa servis sayfasından **Anahtarı Yenile** ile yenisini alın; eski anahtar hemen geçersiz olur.

Her istekte anahtar `Authorization` başlığında gönderilir:

```
Authorization: Bearer af_...
```

## 2. Alertmanager

`alertmanager.yml` örneği:

```yaml
receivers:
  - name: alertflow-siparis-api
    webhook_configs:
      - url: https://alertflow.example.com/api/v1/webhooks/alertmanager
        send_resolved: true
        http_config:
          authorization:
            type: Bearer
            credentials_file: /etc/alertmanager/secrets/alertflow-siparis-api   # anahtar bu dosyada

route:
  receiver: alertflow-siparis-api
  group_by: ['alertname']
  group_wait: 30s
  repeat_interval: 4h
```

Alanların kullanımı:

| Alertmanager alanı | AlertFlow'da |
|---|---|
| `alerts[].fingerprint` | Tekilleştirme anahtarı (zorunlu). Aynı parmak izi, kapatılmamış olaya eklenir. |
| `alerts[].annotations.summary`, yoksa `alerts[].labels.alertname` | Olay başlığı (ikisinden biri zorunlu) |
| `alerts[].labels.severity` | `critical` → KRİTİK, `info` → BİLGİ, diğer her şey veya boş → UYARI |
| `alerts[].status` (yoksa üst düzey `status`) | `firing` veya `resolved` |

Ham gövde olduğu gibi saklanır. Bir istekteki her alarm ayrı işlenir.

## 3. Genel webhook

Gövde:

```json
{
  "dedupKey": "disk-dolu-db01",
  "title": "db01 diski %95 dolu",
  "severity": "critical",
  "status": "firing",
  "description": "İsteğe bağlı açıklama"
}
```

| Alan | Zorunlu | Kural |
|---|---|---|
| `dedupKey` | evet | En fazla 200 karakter. Aynı anahtar, kapatılmamış olaya eklenir. |
| `title` | evet | En fazla 200 karakter |
| `severity` | evet | `critical`, `warning` veya `info` |
| `status` | evet | `firing` veya `resolved` |
| `description` | hayır | Serbest metin |

Örnek:

```bash
curl -X POST https://alertflow.example.com/api/v1/webhooks/generic \
  -H "Authorization: Bearer $ALERTFLOW_KEY" \
  -H "Content-Type: application/json" \
  -d '{"dedupKey":"disk-dolu-db01","title":"db01 diski %95 dolu","severity":"critical","status":"firing"}'
```

Geliştirme ortamında Alertmanager biçiminde deneme alarmı için `scripts/test-alarm.sh` kullanılabilir.

## 4. Davranış

- **Yeni olay:** Aynı serviste aynı parmak izli kapatılmamış olay yoksa `TRIGGERED` durumunda `OLY-n` numaralı olay açılır ve yükseltme kuralına göre nöbetçiye bildirim gider.
- **Tekrar alarm:** Aynı parmak izli açık olay varsa alarm o olaya eklenir, yeni bildirim gitmez.
- **`resolved`:** Olayın zaman çizelgesine eklenir. Olay henüz üstlenilmemişse bekleyen yükseltmeler durur. Olay otomatik kapanmaz; kapatmayı nöbetçi yapar.
- **`info`:** Olay açılır ama bildirim gitmez, yükseltme başlamaz ve servis durumu değişmez.

## 5. Yanıtlar ve hatalar

| Kod | Anlamı |
|---|---|
| `202` | Alındı ve kaydedildi. Gövde: `{"receivedAlerts": n}` |
| `400` | Gövde şemaya uymuyor. `alanlar` hangi alanın neden hatalı olduğunu listeler (ör. `alerts[0].fingerprint`). |
| `401` | Anahtar yok, yanlış ya da servis pasif. IP ve zaman güvenlik günlüğüne yazılır. |
| `429` | Servis başına **dakikada 60 istek** sınırı aşıldı. Bir dakika sonra yeniden deneyin. |

Hata gövdesi (PRD 7.17):

```json
{ "kod": "DOGRULAMA_HATASI", "mesaj": "...", "alanlar": { "severity": "critical, warning veya info olmalıdır." }, "hataKimligi": "..." }
```

Alertmanager `5xx` ve bağlantı hatalarında kendisi yeniden dener. `4xx` yanıtlarında yapılandırmayı düzeltin; yeniden denemek işe yaramaz.
