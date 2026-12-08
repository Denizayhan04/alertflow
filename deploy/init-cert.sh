#!/bin/sh
# İlk Let's Encrypt sertifikasını alır ve Nginx'i yeniden yükler. Depo kökünden, compose ayaktayken:
#   sh deploy/init-cert.sh
# DOMAIN'in DNS kaydı bu sunucuyu göstermeli ve 80 portu dışarıdan erişilebilir olmalı.
set -eu
cd "$(dirname "$0")/.."

[ -f .env ] || { echo ".env bulunamadı (cp .env.example .env)"; exit 1; }
DOMAIN=$(grep -E '^DOMAIN=' .env | cut -d= -f2-)
LETSENCRYPT_EMAIL=$(grep -E '^LETSENCRYPT_EMAIL=' .env | cut -d= -f2-)
[ -n "$DOMAIN" ] && [ -n "$LETSENCRYPT_EMAIL" ] || { echo ".env içinde DOMAIN ve LETSENCRYPT_EMAIL dolu olmalı"; exit 1; }

compose="docker compose --env-file .env -f deploy/docker-compose.yml"

$compose run --rm --entrypoint certbot certbot certonly --webroot -w /var/www/certbot \
  -d "$DOMAIN" --email "$LETSENCRYPT_EMAIL" --agree-tos --no-eff-email --non-interactive

$compose exec nginx /docker-entrypoint.d/40-alertflow-cert.sh reload
echo "Sertifika alındı: https://$DOMAIN"
