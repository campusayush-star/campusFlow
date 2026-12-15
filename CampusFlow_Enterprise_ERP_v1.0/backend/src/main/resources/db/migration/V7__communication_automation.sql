-- =====================================================================
-- CampusFlow V7: communication channels, templates, automation, outbox
-- =====================================================================

CREATE TABLE channel_config (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    channel         varchar(20) NOT NULL CHECK (channel IN ('EMAIL','SMS','WHATSAPP','IN_APP','PUSH')),
    provider        varchar(40) NOT NULL,
    enabled         boolean NOT NULL DEFAULT false,
    sandbox         boolean NOT NULL DEFAULT true,
    sender_id       varchar(120),
    secret_ref      varchar(120),                 -- name of the env var / vault key, never the secret
    quiet_hours_start time,
    quiet_hours_end time,
    UNIQUE (institution_id, channel)
);

CREATE TABLE message_template (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    code            varchar(60) NOT NULL,
    name            varchar(150) NOT NULL,
    channel         varchar(20) NOT NULL,
    subject         varchar(250),
    body            text NOT NULL,
    version         integer NOT NULL DEFAULT 1,
    updated_at      timestamptz NOT NULL DEFAULT now(),
    UNIQUE (institution_id, code, channel)
);

CREATE TABLE automation_workflow (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    code            varchar(60) NOT NULL,
    name            varchar(200) NOT NULL,
    description     varchar(500),
    trigger_type    varchar(50) NOT NULL,
    trigger_config  jsonb NOT NULL DEFAULT '{}'::jsonb,     -- e.g. {"daysBefore":3}
    conditions      jsonb NOT NULL DEFAULT '[]'::jsonb,     -- [{field, op, value}]
    actions         jsonb NOT NULL DEFAULT '[]'::jsonb,     -- [{type, audience, channels, templateCode}]
    enabled         boolean NOT NULL DEFAULT false,         -- never active until an institution enables it
    paused_until    timestamptz,
    version         integer NOT NULL DEFAULT 1,
    created_by      uuid REFERENCES app_user(id),
    updated_by      uuid REFERENCES app_user(id),
    updated_at      timestamptz NOT NULL DEFAULT now(),
    UNIQUE (institution_id, code)
);

CREATE TABLE automation_workflow_version (
    id              bigserial PRIMARY KEY,
    institution_id  uuid NOT NULL REFERENCES institution(id),
    workflow_id     uuid NOT NULL REFERENCES automation_workflow(id) ON DELETE CASCADE,
    version         integer NOT NULL,
    snapshot        jsonb NOT NULL,
    changed_by      uuid REFERENCES app_user(id),
    changed_at      timestamptz NOT NULL DEFAULT now(),
    UNIQUE (workflow_id, version)
);

CREATE TABLE automation_execution (
    id              bigserial PRIMARY KEY,
    institution_id  uuid NOT NULL REFERENCES institution(id),
    workflow_id     uuid NOT NULL REFERENCES automation_workflow(id) ON DELETE CASCADE,
    workflow_version integer NOT NULL,
    event_key       varchar(200) NOT NULL,
    status          varchar(20) NOT NULL CHECK (status IN ('COMPLETED','SKIPPED','FAILED')),
    detail          varchar(500),
    notifications_created integer NOT NULL DEFAULT 0,
    created_at      timestamptz NOT NULL DEFAULT now(),
    UNIQUE (workflow_id, event_key)                          -- duplicate prevention
);
CREATE INDEX ix_automation_exec_time ON automation_execution(institution_id, created_at DESC);

-- Transactional outbox for all outbound communication
CREATE TABLE notification (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    channel         varchar(20) NOT NULL,
    recipient_user_id uuid REFERENCES app_user(id),
    recipient_name  varchar(200),
    recipient_address varchar(200),
    subject         varchar(250),
    body            text NOT NULL,
    category        varchar(40) NOT NULL DEFAULT 'GENERAL',
    status          varchar(20) NOT NULL DEFAULT 'QUEUED' CHECK (status IN ('QUEUED','SENDING','DEFERRED','SENT','FAILED','SUPPRESSED')),
    attempts        integer NOT NULL DEFAULT 0,
    next_attempt_at timestamptz NOT NULL DEFAULT now(),
    last_error      varchar(500),
    provider_message_id varchar(120),
    dedupe_key      varchar(250) NOT NULL,
    workflow_id     uuid REFERENCES automation_workflow(id) ON DELETE SET NULL,
    created_at      timestamptz NOT NULL DEFAULT now(),
    sent_at         timestamptz,
    read_at         timestamptz,
    UNIQUE (institution_id, dedupe_key)
);
CREATE INDEX ix_notification_dispatch ON notification(status, next_attempt_at);
CREATE INDEX ix_notification_user ON notification(recipient_user_id, created_at DESC);

CREATE TABLE communication_preference (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    user_id         uuid NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    channel         varchar(20) NOT NULL,
    opted_in        boolean NOT NULL,
    updated_at      timestamptz NOT NULL DEFAULT now(),
    UNIQUE (user_id, channel)
);

CREATE TABLE notice (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    title           varchar(250) NOT NULL,
    body            text NOT NULL,
    audience        varchar(20) NOT NULL DEFAULT 'ALL' CHECK (audience IN ('ALL','STUDENTS','PARENTS','STAFF')),
    published_at    timestamptz NOT NULL DEFAULT now(),
    created_by      uuid REFERENCES app_user(id)
);
CREATE INDEX ix_notice_inst ON notice(institution_id, published_at DESC);

CREATE TABLE calendar_event (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    title           varchar(250) NOT NULL,
    location        varchar(200),
    starts_at       timestamptz NOT NULL,
    audience        varchar(20) NOT NULL DEFAULT 'ALL'
);
