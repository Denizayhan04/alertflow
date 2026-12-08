-- PERF-7 test verisi: 100 kullanıcı, 10 ekip, 50 servis, 1 yıla yayılmış 10.000 olay ve 100.000 alarm.
--
-- YALNIZCA ölçüm için açılmış BOŞ bir veritabanında çalıştırın (Flyway şeması uygulanmış olmalı).
-- Gerçek ya da dev verisi olan veritabanında çalışmaz: olay veya servis varsa betik hata verip durur.
--
-- Parola ve webhook anahtarı betiğe yazılmaz, psql değişkeniyle verilir:
--   psql -v ON_ERROR_STOP=1 -v perf_password="$PERF_PASSWORD" -v perf_key_prefix="$PERF_KEY_PREFIX" \
--        -d alertflow_perf -f scripts/seed-history.sql
-- Giriş: perf-sup@example.test (SUPERVISOR) ve perf-user-N@example.test, parola perf_password.
-- Webhook anahtarları: <perf_key_prefix>-1 ... <perf_key_prefix>-50 (servis 1..50).

\set ON_ERROR_STOP on

do $$
begin
  if exists (select 1 from incident) or exists (select 1 from monitored_service) then
    raise exception 'Veritabanı boş değil; seed-history.sql yalnızca boş ölçüm veritabanında çalıştırılır.';
  end if;
end $$;

create extension if not exists pgcrypto;

begin;

-- Kullanıcılar: 1 Supervisor + 99 Nöbetçi Mühendis, tek BCrypt özeti (cost 12) hepsinde.
create temp table perf_hash as select crypt(:'perf_password', gen_salt('bf', 12)) as h;

insert into app_user (first_name, last_name, email, password_hash, status, kvkk_accepted_at, created_at)
select 'Perf', 'Kullanıcı ' || n,
       case when n = 1 then 'perf-sup@example.test' else 'perf-user-' || n || '@example.test' end,
       (select h from perf_hash), 'ACTIVE', now(), now() - interval '400 days'
from generate_series(1, 100) n;

insert into user_role (user_id, role)
select id, case when email = 'perf-sup@example.test' then 'SUPERVISOR' else 'ON_CALL_ENGINEER' end from app_user;

-- 10 ekip, her birinde ~10 nöbetçi ve haftalık rotasyon.
insert into team (name, created_at) select 'Perf Ekip ' || n, now() - interval '400 days' from generate_series(1, 10) n;

insert into team_member (team_id, user_id)
select t.id, u.id
from app_user u
join user_role r on r.user_id = u.id and r.role = 'ON_CALL_ENGINEER'
join team t on t.id = (select min(id) from team) + (u.id % 10);

insert into rotation_version (team_id, handover_day, handover_time, start_date, effective_from)
select t.id, 1, '09:00', date_trunc('week', now() - interval '400 days')::date, now() - interval '400 days'
from team t;

insert into rotation_member (rotation_version_id, position, user_id)
select v.id, row_number() over (partition by v.id order by m.user_id) - 1, m.user_id
from rotation_version v join team_member m on m.team_id = v.team_id;

-- 50 servis; anahtar özeti uygulamadaki gibi SHA-256 hex.
insert into monitored_service (name, team_id, integration_type, show_on_status_page, key_hash, key_hint, created_at)
select 'Perf Servis ' || lpad(n::text, 2, '0'),
       (select min(id) from team) + (n % 10),
       'GENERIC', true,
       encode(digest(:'perf_key_prefix' || '-' || n, 'sha256'), 'hex'),
       left(:'perf_key_prefix' || '-' || n, 7),
       now() - interval '400 days'
from generate_series(1, 50) n;

-- 10.000 kapatılmış olay, son 365 güne eşit yayılmış.
insert into incident (number, service_id, title, severity, status, impact, fingerprint, source, alert_count,
                      opened_at, acknowledged_at, acknowledged_by, resolved_at, resolved_by, resolution_note)
select n,
       s.id,
       'Perf olay ' || n,
       (array['CRITICAL', 'WARNING', 'INFO'])[1 + n % 3],
       'RESOLVED',
       case when n % 3 = 2 then null else 'PARTIAL_OUTAGE' end,
       'perf-' || n,
       'GENERIC',
       10,
       o.opened,
       o.opened + make_interval(mins => 2 + n % 15),
       m.user_id,
       o.opened + make_interval(mins => 30 + n % 120),
       m.user_id,
       'Perf kapanış'
from generate_series(1, 10000) n
cross join lateral (select now() - make_interval(secs => (n * 3153.6)::int) as opened) o
join monitored_service s on s.id = (select min(id) from monitored_service) + (n % 50)
join lateral (select user_id from team_member tm where tm.team_id = s.team_id order by user_id
              offset (n % 9) limit 1) m on true;

select setval('incident_number_seq', 10000);

-- Olay başına 10 alarm: 100.000.
insert into alert (service_id, incident_id, source, status, severity, fingerprint, raw_body, received_at)
select i.service_id, i.id, 'GENERIC', case when k = 10 then 'RESOLVED' else 'FIRING' end, i.severity, i.fingerprint,
       '{"perf": true}'::jsonb, i.opened_at + make_interval(secs => k * 30)
from incident i cross join generate_series(1, 10) k;

-- Zaman çizelgesi: açılış, üstlenme, kapanış; her beş olaydan biri yükseltilmiş.
insert into timeline_entry (incident_id, occurred_at, type, description, actor_user_id)
select id, opened_at, 'ALERT_RECEIVED', 'Alarm alındı', null::bigint from incident
union all
select id, opened_at + interval '1 minute', 'ESCALATED', 'Kademe 2''ye yükseltildi', null::bigint from incident where number % 5 = 0
union all
select id, acknowledged_at, 'ACKNOWLEDGED', 'Üstlenildi', acknowledged_by from incident
union all
select id, resolved_at, 'RESOLVED', 'Kapatıldı', resolved_by from incident;

-- Nöbet yükü için yükseltme bildirimleri (e-posta, gönderildi).
insert into notification (incident_id, user_id, channel, purpose, level, attempt, status, created_at, sent_at)
select id, acknowledged_by, 'EMAIL', 'ESCALATION', 1, 0, 'SENT', opened_at, opened_at from incident;

commit;

analyze;

select (select count(*) from app_user) as kullanici, (select count(*) from monitored_service) as servis,
       (select count(*) from incident) as olay, (select count(*) from alert) as alarm;
