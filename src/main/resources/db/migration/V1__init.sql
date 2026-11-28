CREATE TABLE consultants (
    id               BIGSERIAL PRIMARY KEY,
    name             TEXT        NOT NULL,
    phone            TEXT        NOT NULL,
    active           BOOLEAN     NOT NULL DEFAULT TRUE,
    last_assigned_at TIMESTAMPTZ
);

-- One row per form submission. source_event_id makes webhook retries idempotent.
CREATE TABLE leads (
    id                 BIGSERIAL PRIMARY KEY,
    source_event_id    TEXT        NOT NULL UNIQUE,
    full_name          TEXT        NOT NULL,
    phone              TEXT        NOT NULL,
    service            TEXT,
    utm_source         TEXT        NOT NULL DEFAULT 'direct',
    utm_medium         TEXT,
    utm_campaign       TEXT,
    status             TEXT        NOT NULL DEFAULT 'NEW'
        CHECK (status IN ('NEW', 'CONTACTED', 'BOOKED', 'LOST')),
    consultant_id      BIGINT REFERENCES consultants (id),
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    first_contacted_at TIMESTAMPTZ,
    sla_alerted_at     TIMESTAMPTZ
);
CREATE INDEX idx_leads_waiting ON leads (created_at) WHERE status = 'NEW' AND sla_alerted_at IS NULL;
CREATE INDEX idx_leads_phone ON leads (phone);
CREATE INDEX idx_leads_created ON leads (created_at);

CREATE TABLE appointments (
    id           BIGSERIAL PRIMARY KEY,
    lead_id      BIGINT      NOT NULL REFERENCES leads (id),
    scheduled_at TIMESTAMPTZ NOT NULL,
    status       TEXT        NOT NULL DEFAULT 'BOOKED'
        CHECK (status IN ('BOOKED', 'ARRIVED', 'NO_SHOW', 'DONE', 'CANCELLED')),
    revenue      BIGINT      NOT NULL DEFAULT 0 CHECK (revenue >= 0),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_appointments_lead ON appointments (lead_id);

-- Every outgoing ZNS / SMS / Zalo OA message goes through this table, so a crash
-- never loses a message and a retry never sends one twice (dedupe_key).
CREATE TABLE outbox_messages (
    id           BIGSERIAL PRIMARY KEY,
    dedupe_key   TEXT        NOT NULL UNIQUE,
    channel      TEXT        NOT NULL CHECK (channel IN ('ZNS', 'SMS', 'ZALO_OA')),
    recipient    TEXT        NOT NULL,
    template     TEXT        NOT NULL,
    body         TEXT        NOT NULL,
    send_after   TIMESTAMPTZ NOT NULL,
    status       TEXT        NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'SENDING', 'SENT', 'FAILED', 'CANCELLED')),
    attempts     INT         NOT NULL DEFAULT 0,
    locked_until TIMESTAMPTZ,
    last_error   TEXT,
    sent_at      TIMESTAMPTZ,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_outbox_due ON outbox_messages (send_after) WHERE status = 'PENDING';
CREATE INDEX idx_outbox_stuck ON outbox_messages (locked_until) WHERE status = 'SENDING';

CREATE TABLE alerts (
    id         BIGSERIAL PRIMARY KEY,
    lead_id    BIGINT      NOT NULL REFERENCES leads (id),
    kind       TEXT        NOT NULL,
    message    TEXT        NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE content_posts (
    id               BIGSERIAL PRIMARY KEY,
    brief            TEXT        NOT NULL,
    platform         TEXT        NOT NULL
        CHECK (platform IN ('FACEBOOK', 'INSTAGRAM', 'THREADS', 'TIKTOK', 'YOUTUBE_SHORTS', 'ZALO_OA')),
    caption          TEXT        NOT NULL,
    hashtags         TEXT        NOT NULL DEFAULT '',
    generated_by     TEXT        NOT NULL,
    status           TEXT        NOT NULL DEFAULT 'DRAFT'
        CHECK (status IN ('DRAFT', 'APPROVED', 'PUBLISHED', 'REJECTED')),
    scheduled_at     TIMESTAMPTZ,
    published_at     TIMESTAMPTZ,
    external_post_id TEXT,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_content_due ON content_posts (scheduled_at) WHERE status = 'APPROVED';

INSERT INTO consultants (name, phone) VALUES
    ('Tư vấn viên An', '0901000001'),
    ('Tư vấn viên Bình', '0901000002'),
    ('Tư vấn viên Chi', '0901000003');
