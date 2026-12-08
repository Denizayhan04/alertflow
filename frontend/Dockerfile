# AlertFlow arayüz + Nginx imajı (PRD 12.3). Bağlam: depo kökü.
FROM node:22-alpine AS build
WORKDIR /src
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM nginx:1.28-alpine
RUN apk add --no-cache openssl
COPY deploy/nginx/alertflow.conf /etc/nginx/conf.d/default.conf
COPY deploy/nginx/40-alertflow-cert.sh /docker-entrypoint.d/40-alertflow-cert.sh
RUN chmod +x /docker-entrypoint.d/40-alertflow-cert.sh
COPY --from=build /src/dist /usr/share/nginx/html
