#!/usr/bin/env bash
# Alertmanager biçiminde (IF-3) test alarmı gönderir (PRD 12.5).
# Kullanım: scripts/test-alarm.sh <base_url> <anahtar> [critical|warning|info] [firing|resolved] [fingerprint]
# Örnek:    scripts/test-alarm.sh http://localhost:8080 af_xxx critical firing test-1
set -euo pipefail

if [ $# -lt 2 ]; then
  echo "Kullanım: $0 <base_url> <anahtar> [critical|warning|info] [firing|resolved] [fingerprint]" >&2
  exit 1
fi

BASE_URL="${1%/}"
KEY="$2"
SEVERITY="${3:-critical}"
STATUS="${4:-firing}"
FINGERPRINT="${5:-test-$(date +%s)}"
NOW="$(date -u +%Y-%m-%dT%H:%M:%SZ)"

case "$SEVERITY" in critical|warning|info) ;; *) echo "Önem critical, warning veya info olmalı" >&2; exit 1 ;; esac
case "$STATUS" in firing|resolved) ;; *) echo "Durum firing veya resolved olmalı" >&2; exit 1 ;; esac

BODY=$(cat <<JSON
{
  "version": "4",
  "groupKey": "{}:{alertname=\"TestAlarm\"}",
  "status": "$STATUS",
  "receiver": "alertflow",
  "groupLabels": { "alertname": "TestAlarm" },
  "commonLabels": { "alertname": "TestAlarm", "severity": "$SEVERITY" },
  "commonAnnotations": { "summary": "Test alarmı ($SEVERITY)" },
  "externalURL": "http://alertmanager:9093",
  "alerts": [
    {
      "status": "$STATUS",
      "labels": { "alertname": "TestAlarm", "severity": "$SEVERITY", "instance": "test-1" },
      "annotations": { "summary": "Test alarmı ($SEVERITY)", "description": "scripts/test-alarm.sh ile gönderildi" },
      "startsAt": "$NOW",
      "endsAt": "0001-01-01T00:00:00Z",
      "generatorURL": "http://prometheus:9090/graph",
      "fingerprint": "$FINGERPRINT"
    }
  ]
}
JSON
)

echo "Gönderiliyor: $SEVERITY $STATUS fingerprint=$FINGERPRINT"
curl -sS -w '\nHTTP %{http_code}\n' -X POST "$BASE_URL/api/v1/webhooks/alertmanager" \
  -H "Authorization: Bearer $KEY" \
  -H "Content-Type: application/json" \
  --data "$BODY"
