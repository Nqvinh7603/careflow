-- Where a lead came from, what the customer wrote, and the AI triage of that message.
ALTER TABLE leads
    ADD COLUMN source_channel      TEXT NOT NULL DEFAULT 'LANDING_PAGE'
        CHECK (source_channel IN ('LANDING_PAGE', 'FACEBOOK_LEAD_ADS', 'ZALO_FORM')),
    ADD COLUMN message             TEXT,
    ADD COLUMN priority            TEXT CHECK (priority IN ('HOT', 'WARM', 'COLD')),
    ADD COLUMN ai_service          TEXT,
    ADD COLUMN ai_summary          TEXT,
    ADD COLUMN triage_status       TEXT NOT NULL DEFAULT 'PENDING'
        CHECK (triage_status IN ('PENDING', 'RUNNING', 'DONE', 'FAILED')),
    ADD COLUMN triage_attempts     INT  NOT NULL DEFAULT 0,
    ADD COLUMN triage_locked_until TIMESTAMPTZ;

UPDATE leads SET triage_status = 'DONE', priority = 'WARM';

CREATE INDEX idx_leads_triage ON leads (created_at) WHERE triage_status IN ('PENDING', 'RUNNING');
CREATE INDEX idx_leads_queue ON leads (status, priority, created_at);
