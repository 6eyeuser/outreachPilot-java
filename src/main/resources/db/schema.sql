-- OutreachPilot schema (Postgres 13+; gen_random_uuid is core).
-- Safe to re-run: types are guarded and tables/indexes use IF NOT EXISTS.

DO $$ BEGIN
  CREATE TYPE lead_stage AS ENUM
    ('new','contacted','replied','meeting','won','lost','suppressed');
EXCEPTION WHEN duplicate_object THEN NULL; END $$;

DO $$ BEGIN
  CREATE TYPE email_status AS ENUM
    ('draft','approved','rejected','sent','failed');
EXCEPTION WHEN duplicate_object THEN NULL; END $$;

DO $$ BEGIN
  CREATE TYPE verify_status AS ENUM
    ('unverified','valid','invalid','role_based','risky');
EXCEPTION WHEN duplicate_object THEN NULL; END $$;

CREATE TABLE IF NOT EXISTS campaigns (
  id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  industry    TEXT NOT NULL,
  lead_type   TEXT NOT NULL DEFAULT 'hiring_partner', -- hiring_partner | corporate_training | college
  created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS leads (
  id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  campaign_id  UUID REFERENCES campaigns(id) ON DELETE SET NULL,
  company_name TEXT NOT NULL,
  domain       TEXT NOT NULL UNIQUE,           -- de-duplication key
  website      TEXT NOT NULL,
  industry     TEXT,
  location     TEXT,
  summary      TEXT,
  source_url   TEXT,                           -- where we found the company
  fit_score    INT,
  fit_reasons  JSONB NOT NULL DEFAULT '[]',
  stage        lead_stage NOT NULL DEFAULT 'new',
  enriched_at  TIMESTAMPTZ,
  created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS leads_stage_idx ON leads(stage);
CREATE INDEX IF NOT EXISTS leads_score_idx ON leads(fit_score DESC);

CREATE TABLE IF NOT EXISTS contacts (
  id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  lead_id          UUID NOT NULL REFERENCES leads(id) ON DELETE CASCADE,
  name             TEXT,
  role             TEXT,                       -- e.g. "Head of HR", "L&D Manager"
  email            TEXT NOT NULL,
  email_source_url TEXT NOT NULL,              -- proof the email is public
  verify           verify_status NOT NULL DEFAULT 'unverified',
  UNIQUE (lead_id, email)
);

CREATE TABLE IF NOT EXISTS research_facts (
  id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  lead_id    UUID NOT NULL REFERENCES leads(id) ON DELETE CASCADE,
  fact       TEXT NOT NULL,
  source_url TEXT NOT NULL,
  UNIQUE (lead_id, fact)
);

CREATE TABLE IF NOT EXISTS emails (
  id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  lead_id          UUID NOT NULL REFERENCES leads(id) ON DELETE CASCADE,
  contact_id       UUID NOT NULL REFERENCES contacts(id) ON DELETE CASCADE,
  step             INT NOT NULL DEFAULT 0,     -- 0 = first email, 1.. = follow-ups
  version          TEXT NOT NULL DEFAULT 'A',  -- message variant for analytics
  subject          TEXT NOT NULL,
  body             TEXT NOT NULL,
  fact_id          UUID REFERENCES research_facts(id),
  status           email_status NOT NULL DEFAULT 'draft',
  gmail_message_id TEXT UNIQUE,
  gmail_thread_id  TEXT,
  error            TEXT,
  sent_at          TIMESTAMPTZ,
  created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE (lead_id, step)                       -- one email per step per lead
);

CREATE TABLE IF NOT EXISTS followups (
  id       UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  lead_id  UUID NOT NULL REFERENCES leads(id) ON DELETE CASCADE,
  step     INT NOT NULL,
  due_at   TIMESTAMPTZ NOT NULL,
  status   TEXT NOT NULL DEFAULT 'pending',    -- pending | drafted | cancelled
  UNIQUE (lead_id, step)
);

CREATE TABLE IF NOT EXISTS replies (
  id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  lead_id          UUID NOT NULL REFERENCES leads(id) ON DELETE CASCADE,
  gmail_message_id TEXT NOT NULL UNIQUE,
  snippet          TEXT,
  classification   TEXT,                       -- interested | not_now | objection | unsubscribe | other
  suggested_reply  TEXT,
  received_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS suppressions (
  email      TEXT PRIMARY KEY,
  reason     TEXT NOT NULL,                    -- unsubscribe | bounce | manual
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS events (
  id         BIGSERIAL PRIMARY KEY,
  lead_id    UUID REFERENCES leads(id) ON DELETE CASCADE,
  type       TEXT NOT NULL,                    -- lead_found, enriched, scored, drafted, approved, sent, replied, stage_changed...
  payload    JSONB NOT NULL DEFAULT '{}',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS events_lead_idx ON events(lead_id, created_at DESC);
