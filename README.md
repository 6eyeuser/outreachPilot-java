# OutreachPilot (Java + Spring Boot)

An AI business development copilot Live link https://outreachpilot-ioba.onrender.com/login.html?next=%2F
type an industry → find companies → enrich and score
leads → draft research-based cold emails with Grok → approve and send via Gmail → track
replies, follow-ups and pipeline.

This is the Java rewrite of the original Next.js prototype, and it keeps the same HTTP
contract and the same safety rules:

- **Backend:** Java 21 · Spring Boot 3.3 (Web + JDBC) · Postgres · no ORM, plain SQL.
- **Frontend:** static HTML + vanilla ES modules, served by Spring Boot from
  `src/main/resources/static`. No build step, no framework.
- **Database:** real Postgres. If `DATABASE_URL` is unset the app starts an **embedded
  Postgres 16** in-process (data is temporary), so there is nothing to install.

## Quick start

Requirements: JDK 21 (or newer). Maven is bundled via the wrapper.

```bash
cd outreachpilot-java
./mvnw.cmd spring-boot:run        # Windows
# ./mvnw spring-boot:run          # macOS / Linux
```

Open <http://localhost:8080>.

### Demo sign-in

The workspace pages sit behind a demo-only gate (`login.html`). Use the single seeded
account:

| Field | Value |
|---|---|
| Email | `demo@outreachpilot.ai` |
| Password | `Outreach@2026` |

The gate stores `outreachpilot_demo_auth=authenticated` in `sessionStorage`; it is a
client-side demo guard, not real authentication, and the API routes stay open.
`unsubscribe.html` is intentionally public. Sign out from the nav (or the mobile drawer)
to clear the session.

The schema (`src/main/resources/db/schema.sql`) and the sample data (`seed.sql`) are
applied automatically on first start. Sample companies are fictional and use the reserved
`.example.com` domain.

To keep data between restarts, point it at your own Postgres:

```bash
cp .env.example .env.local        # set DATABASE_URL
./mvnw.cmd spring-boot:run
```

`.env.local` is read at startup (real environment variables win). It is gitignored.
This build ships a local `.env.local` with demo keys: Serper discovery, Groq for
AI drafting, and the Gmail OAuth client. `GOOGLE_REFRESH_TOKEN` is still empty, so
sending stays `gmail_not_configured` until you run `node scripts/gmail-auth.mjs`
and paste the printed token in.

## Deploy

The app ships with a `Dockerfile` and a `render.yaml` blueprint, so it runs on any
container host with Postgres. Render is the chosen host: a Docker web service plus a
managed Postgres, both from the blueprint.

1. Push this repo to GitHub.
2. In Render: **New → Blueprint**, pick the repo, and apply `render.yaml`.
3. Fill the prompted values: `APP_BASE_URL` (the service URL, e.g.
   `https://outreachpilot.onrender.com`), `TEST_ALLOWLIST`, and any provider keys.
4. Wait for `/api/health` to pass. The schema and seed data apply on first start.

The container binds `0.0.0.0` and reads `PORT`; `DATABASE_URL` comes from the managed
database. Local runs keep the loopback default (`127.0.0.1:8080`).

Notes:

- Set `DEMO_MODE=false` and fill the Gmail values only when you intend to send mail.
- The free Render Postgres is deleted after 30 days. Move to a paid plan to keep data.
- The free web service sleeps when idle. The first request after a pause is slow.
- Provider keys stay server-side. Do not commit `.env.local`; set the same names as
  Render environment variables.

## Configuration (all optional)

| Variable | Without it |
|---|---|
| `DATABASE_URL` | embedded Postgres, data discarded on restart |
| `SEARCH_API_KEY` / `SEARCH_API_URL` | discovery uses a clearly labelled demo dataset. The key is Serper format |
| `XAI_API_KEY` / `GROK_MODEL` | xAI Grok is used when this key is set |
| `GROQ_API_KEY` / `GROQ_MODEL` | Groq is used when `XAI_API_KEY` is unset (default model `openai/gpt-oss-120b`) |
| no AI key at all | drafts fall back to a deterministic local template; reply classification uses keywords; call prep returns `409 grok_not_configured` |
| Gmail OAuth trio + `SENDER_EMAIL` | sending returns `409 gmail_not_configured`; nothing is sent. Mint the token once with `node scripts/gmail-auth.mjs` |
| `DEMO_MODE`, `DAILY_SEND_CAP`, `TEST_ALLOWLIST` | demo mode on, cap 15/day, only allowlisted recipients |
| `CRON_SECRET` | cron endpoints answer `401` |
| `UNSUBSCRIBE_SECRET` | opt-out links cannot be generated, so drafts are refused |

## API

Same routes as the Node version, so either front end can talk to either server.

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/api/campaigns` | discover companies, create the campaign + leads |
| `GET` | `/api/campaigns` | recent campaigns with lead counts |
| `GET` | `/api/leads?stage=&minScore=&industry=` | filtered lead table |
| `GET` | `/api/leads/{id}` | lead, contacts, facts, emails, replies, events, cadence |
| `POST` | `/api/leads/{id}/enrich` | robots.txt-aware crawl, contacts + source-backed facts |
| `POST` | `/api/leads/{id}/score` | rule-based fit score with reasons |
| `POST` | `/api/leads/{id}/draft` | `{step,version}` → validated draft |
| `POST` | `/api/leads/{id}/contacts` | add a contact you found, with its public source URL |
| `POST` | `/api/leads/{id}/callprep` | discovery-call brief from stored facts |
| `PATCH` | `/api/leads/{id}/stage` | `{to,note}` → state machine, `409` when illegal |
| `GET` | `/api/emails` | review queue |
| `PATCH` | `/api/emails/{id}` | `{action: edit\|approve\|reject}` |
| `POST` | `/api/emails/{id}/send` | the only send path; goes through the gate |
| `GET` | `/api/analytics` | funnel, rates, by industry/variant/score |
| `POST` | `/api/unsubscribe` | `{e,s}` HMAC-signed opt-out |
| `POST` | `/api/cron/followups` | draft due follow-ups, close exhausted cadences |
| `POST` | `/api/cron/replies` | poll sent threads, classify replies |
| `GET` | `/api/status` | demo mode + which providers are configured |
| `GET` | `/api/health` | database version and lead count |

Cron jobs need the secret:

```bash
curl -X POST http://localhost:8080/api/cron/followups -H "X-Cron-Secret: $CRON_SECRET"
curl -X POST http://localhost:8080/api/cron/replies   -H "X-Cron-Secret: $CRON_SECRET"
```

## Layout

```
src/main/java/com/outreachpilot/
  config/        DataSource (DATABASE_URL or embedded Postgres), schema bootstrap
  db/Db.java     the only query helper; returns JSON-safe rows
  discovery/     domain normaliser, search API + demo dataset
  enrichment/    robots.txt, page fetch, extraction, MX verification
  scoring/       rule-based fit score with reasons
  ai/            Grok client, draft writer + validator, reply classifier, call prep
  mail/          send gate, Gmail REST client, follow-up cadence, send service
  leads/         draft creation (shared by the route and the cron job)
  service/       campaigns, leads, emails, analytics, unsubscribe, cron
  web/           REST controllers
src/main/resources/
  db/            schema.sql, seed.sql
  static/        index.html, leads.html, lead.html, review.html, pipeline.html,
                 analytics.html, unsubscribe.html, css/app.css, js/*.js
```

## Responsible use (built in, not bolted on)

| Risk | Mitigation |
|---|---|
| Double send | the row is claimed before Gmail is called; unique message id |
| Duplicate leads/drafts | unique constraints on domain and `(lead_id, step)` |
| Hallucinated claims | a draft needs a stored fact; the validator rejects invented numbers, links and hype |
| Spam complaints | daily cap, 30-day domain cooldown, opt-out in every mail, suppression checked everywhere |
| Scraping violations | `robots.txt` parsed and obeyed, official sites only, no LinkedIn, identified user agent |
| Wrong recipients | only addresses published on the company's own site; no guessing |
| Accidental outreach | `DEMO_MODE` allowlist, checked in the gate |
| Secrets in client | server-only env reads; the browser only sees `/api/*` JSON |

## Honest limitations

- Public pages rarely list the HR head's direct email. The app stores what is publicly listed
  and flags role inboxes (`info@`, `hr@`) as `role_based`. It never guesses.
- An MX check proves the domain accepts mail; it cannot prove a mailbox exists.
- Scoring is hand-written heuristics, not a model trained on reply data.
- Open rates are not tracked. Only replies and meetings are measured.
- With no API keys, discovery, drafting and reply classification use clearly labelled local
  fallbacks so the workflow can still be demonstrated.
- Embedded Postgres is for local demo use. Set `DATABASE_URL` for anything persistent.
- The `contact_count`/`lead_count` aggregates come back as `long` from Postgres; the JSON is
  numeric either way, but the API does not coerce them to ints.
