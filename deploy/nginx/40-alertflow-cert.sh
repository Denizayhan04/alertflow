#!/bin/sh
# Nginx'in kullanacağı sertifikayı seçer: Let's Encrypt sertifikası varsa onu, yoksa geçici
# kendinden imzalı sertifikayı (/etc/nginx/cert sembolik bağlantısı). Böylece Nginx ilk açılışta
# sertifika yokken de başlar ve certbot webroot doğrulamasını 80 üzerinden yapabilir.
# Argümansız: konteyner açılışında çalışır, 6 saatte bir yeniden seçip Nginx'i yeniden yükler.
# "reload": hemen yeniden seç ve yükle (deploy/init-cert.sh kullanır).
set -eu

DOMAIN="${DOMAIN:-localhost}"
LE_DIR="/etc/letsencrypt/live/${DOMAIN}"
SELF_DIR=/etc/nginx/selfsigned

select_cert() {
  if [ -s "$LE_DIR/fullchain.pem" ] && [ -s "$LE_DIR/privkey.pem" ]; then
    target="$LE_DIR"
  else
    if [ ! -s "$SELF_DIR/fullchain.pem" ]; then
      mkdir -p "$SELF_DIR"
      openssl req -x509 -nodes -newkey rsa:2048 -days 30 -subj "/CN=${DOMAIN}" \
        -keyout "$SELF_DIR/privkey.pem" -out "$SELF_DIR/fullchain.pem" 2>/dev/null
    fi
    target="$SELF_DIR"
  fi
  ln -sfn "$target" /etc/nginx/cert
  echo "alertflow-cert: sertifika dizini $target"
}

select_cert

if [ "${1:-}" = "reload" ]; then
  nginx -s reload
  exit 0
fi

# certbot 12 saatte bir yeniler; yenilenen sertifikayı Nginx'e yüklemek için periyodik yeniden yükleme.
(while sleep 21600; do select_cert && nginx -s reload; done) &
