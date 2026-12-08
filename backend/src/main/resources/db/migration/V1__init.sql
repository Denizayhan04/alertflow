-- AlertFlow şeması (PRD 5.1). Tüm zamanlar timestamptz, UTC (OR-1). Yabancı anahtarlar kısıtla korunur (OR-3).

-- Kullanıcılar ve roller
create table app_user (
  id                 bigserial primary key,
  first_name         varchar(60)  not null,
  last_name          varchar(60)  not null,
  email              varchar(254) not null,       -- toLowerCase(Locale.ROOT) ile normalize
  password_hash      varchar(100),                -- BCrypt cost 12; etkinleştirme öncesi null
  status             varchar(20)  not null,       -- PENDING_ACTIVATION | ACTIVE | DEACTIVATED | ANONYMIZED
  telegram_chat_id   bigint,
  failed_login_count int          not null default 0,
  locked_until       timestamptz,
  kvkk_accepted_at   timestamptz,
  created_at         timestamptz  not null,
  deactivated_at     timestamptz
);
create unique index ux_app_user_email on app_user(email);

create table user_role (
  user_id bigint      not null references app_user(id),
  role    varchar(30) not null,                   -- SYSTEM_ADMIN | ON_CALL_ENGINEER | SUPERVISOR
  primary key (user_id, role)
);

-- Ekipler
create table team (
  id         bigserial primary key,
  name       varchar(50) not null unique,
  created_at timestamptz not null
);
create table team_member (
  team_id bigint not null references team(id),
  user_id bigint not null references app_user(id),
  primary key (team_id, user_id)
);

-- İzlenen servisler
create table monitored_service (
  id                  bigserial primary key,
  name                varchar(60)  not null unique,
  description         varchar(500),
  team_id             bigint       not null references team(id),
  integration_type    varchar(20)  not null,       -- ALERTMANAGER | GENERIC
  show_on_status_page boolean      not null,
  key_hash            char(64)     not null unique, -- webhook anahtarının SHA-256 hex özeti
  key_hint            varchar(12)  not null,        -- anahtarın ilk 7 karakteri, yalnızca gösterim
  active              boolean      not null default true,
  status              varchar(30)  not null default 'OPERATIONAL',
  created_at          timestamptz  not null
);

-- Yükseltme kuralı
create table escalation_policy (
  id                       bigserial primary key,
  service_id               bigint not null unique references monitored_service(id),
  final_level_repeat_count int    not null check (final_level_repeat_count between 0 and 5),
  updated_at               timestamptz not null
);
create table escalation_level (
  id           bigserial primary key,
  policy_id    bigint not null references escalation_policy(id) on delete cascade,
  position     int    not null check (position between 1 and 5),
  wait_minutes int    not null check (wait_minutes between 1 and 60),
  unique (policy_id, position)
);
create table escalation_level_target (               -- position 1 için satır olmaz: hedef her zaman ekip nöbetçisi
  level_id bigint not null references escalation_level(id) on delete cascade,
  user_id  bigint not null references app_user(id),
  primary key (level_id, user_id)
);

-- Nöbet: rotasyon sürümleri değiştirilmez, yeni sürüm eklenir (FR-4.11.9)
create table rotation_version (
  id             bigserial primary key,
  team_id        bigint   not null references team(id),
  handover_day   smallint not null check (handover_day between 1 and 7),  -- ISO: 1 = Pazartesi
  handover_time  time     not null,                                       -- Europe/Istanbul yerel saati
  start_date     date     not null,                                       -- handover_day ile aynı gün olmalı
  effective_from timestamptz not null,
  effective_to   timestamptz,                                             -- null = geçerli sürüm
  created_by     bigint references app_user(id)
);
create unique index ux_rotation_current on rotation_version(team_id) where effective_to is null;
create table rotation_member (
  rotation_version_id bigint not null references rotation_version(id),
  position            int    not null,
  user_id             bigint references app_user(id),   -- 1 yıl sonra anonimleştirmede null olabilir
  primary key (rotation_version_id, position)
);
create table shift_swap (
  id                  bigserial primary key,
  team_id             bigint      not null references team(id),
  starts_at           timestamptz not null,
  ends_at             timestamptz not null,
  replacement_user_id bigint      references app_user(id),
  created_by          bigint      references app_user(id),
  created_at          timestamptz not null,
  check (ends_at > starts_at)
);

-- Olaylar
create sequence incident_number_seq;
create table incident (
  id                  bigserial primary key,
  number              bigint       not null unique,     -- gösterim: "OLY-" || number (FR-4.2.8)
  service_id          bigint       not null references monitored_service(id),
  title               varchar(200) not null,
  severity            varchar(10)  not null,            -- CRITICAL | WARNING | INFO
  status              varchar(20)  not null,            -- TRIGGERED | ACKNOWLEDGED | INVESTIGATING | IDENTIFIED | MONITORING | RESOLVED
  impact              varchar(30),                      -- DEGRADED_PERFORMANCE | PARTIAL_OUTAGE | MAJOR_OUTAGE | null
  fingerprint         varchar(200) not null,
  source              varchar(20)  not null,            -- ALERTMANAGER | GENERIC
  alert_count         int          not null default 1,
  current_level       int,                              -- son bildirilen kademe
  escalation_stopped  boolean      not null default false,
  unanswered          boolean      not null default false,
  policy_snapshot     jsonb,                            -- FR-4.3.11
  opened_at           timestamptz  not null,
  acknowledged_at     timestamptz,
  acknowledged_by     bigint references app_user(id),
  resolved_at         timestamptz,
  resolved_by         bigint references app_user(id),
  resolution_note     varchar(2000),
  source_resolved_at  timestamptz,
  report_reminder_sent boolean     not null default false
);
-- Kapatılmamış olaylarda aynı servis + parmak izi tek olur. Eşzamanlı tekrar alarmlarında yarışı da çözer (FR-4.2.6, BR-6, OR-4).
create unique index ux_incident_open_fingerprint on incident(service_id, fingerprint) where status <> 'RESOLVED';
create index ix_incident_opened_at on incident(opened_at desc);
create index ix_incident_status on incident(status);

create table alert (
  id          bigserial primary key,
  service_id  bigint       not null references monitored_service(id),
  incident_id bigint       references incident(id),
  source      varchar(20)  not null,
  status      varchar(10)  not null,                    -- FIRING | RESOLVED
  severity    varchar(10)  not null,
  fingerprint varchar(200) not null,
  raw_body    jsonb        not null,                    -- FR-4.2.4, OR-3
  received_at timestamptz  not null
);
create index ix_alert_incident on alert(incident_id);
create index ix_alert_received_at on alert(received_at);

create table timeline_entry (
  id             bigserial primary key,
  incident_id    bigint       not null references incident(id),
  occurred_at    timestamptz  not null,
  type           varchar(40)  not null,                 -- Bölüm 6.6
  description    varchar(2000) not null,                -- iç metin; durum sayfasında gösterilmez
  actor_user_id  bigint references app_user(id),
  stage          varchar(20),
  public_message varchar(500)
);
create index ix_timeline_incident on timeline_entry(incident_id, occurred_at);

create table notification (
  id                  bigserial primary key,
  incident_id         bigint      not null references incident(id),
  user_id             bigint      not null references app_user(id),
  channel             varchar(10) not null,             -- TELEGRAM | EMAIL
  purpose             varchar(20) not null,             -- ESCALATION | ACK_INFO
  level               int         not null default 0,
  attempt             int         not null default 0,
  status              varchar(10) not null,             -- PENDING | SENT | FAILED
  error               varchar(500),
  telegram_message_id bigint,
  created_at          timestamptz not null,
  sent_at             timestamptz,
  unique (incident_id, user_id, channel, purpose, level, attempt)   -- FR-4.3.5, SEC-17
);

create table ack_token (
  id          uuid        primary key,
  incident_id bigint      not null references incident(id),
  user_id     bigint      not null references app_user(id),
  expires_at  timestamptz not null,
  used_at     timestamptz
);

-- Olay raporu
create table incident_report (
  id           bigserial primary key,
  incident_id  bigint      not null unique references incident(id),
  status       varchar(10) not null,                    -- DRAFT | PUBLISHED
  summary      text,
  root_cause   text,
  impact       text,
  created_by   bigint references app_user(id),
  created_at   timestamptz not null,
  updated_at   timestamptz not null,
  published_at timestamptz,
  published_by bigint references app_user(id)
);
create table report_action (
  id            bigserial primary key,
  report_id     bigint       not null references incident_report(id) on delete cascade,
  position      int          not null,
  description   varchar(500) not null,
  owner_user_id bigint references app_user(id),
  due_date      date
);

-- Durum sayfası aboneleri
create table subscriber (
  id                     bigserial primary key,
  email                  varchar(254) not null unique,
  all_services           boolean      not null,
  confirmed              boolean      not null default false,
  pending_selection      jsonb,                         -- zaten aboneyse yeni seçim onaya kadar burada (4.10-A2)
  confirm_token_hash     char(64),
  confirm_expires_at     timestamptz,
  unsubscribe_token_hash char(64) not null unique,
  kvkk_accepted_at       timestamptz not null,
  created_at             timestamptz not null,
  confirmed_at           timestamptz
);
create table subscriber_service (
  subscriber_id bigint not null references subscriber(id) on delete cascade,
  service_id    bigint not null references monitored_service(id),
  primary key (subscriber_id, service_id)
);

-- Tek kullanımlık bağlantılar ve Telegram bağlama
create table one_time_token (
  id         bigserial primary key,
  user_id    bigint      not null references app_user(id),
  purpose    varchar(20) not null,                      -- ACTIVATION | PASSWORD_RESET
  token_hash char(64)    not null unique,
  expires_at timestamptz not null,
  used_at    timestamptz,
  created_at timestamptz not null
);
create table telegram_link_code (
  user_id    bigint      primary key references app_user(id),
  code_hash  char(64)    not null,
  expires_at timestamptz not null
);

-- Denetim izi (SEC-9). Uygulama arayüzünden değiştirilemez, silinmez.
create table audit_log (
  id          bigserial primary key,
  occurred_at timestamptz not null,
  user_id     bigint references app_user(id),
  ip          varchar(45),
  action      varchar(50) not null,
  target_type varchar(30),
  target_id   varchar(50),
  details     jsonb
);
create index ix_audit_occurred_at on audit_log(occurred_at);
