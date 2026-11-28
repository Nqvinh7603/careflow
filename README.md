# CareFlow

[![CI](https://github.com/Nqvinh7603/careflow/actions/workflows/ci.yml/badge.svg)](https://github.com/Nqvinh7603/careflow/actions/workflows/ci.yml)

Marketing and customer care automation for clinics and spas. Leads come in from Facebook Lead
Ads, Zalo OA forms, and landing pages; the AI sorts them by how urgent they are; consultants
get them in turn; customers get reminders and aftercare on Zalo; and the dashboard shows which
channel actually brings revenue.

**Live demo:** https://careflow.vinhnq.com (sample data; press "Tạo dữ liệu mẫu" if empty)

## Features

| Area | What it does |
|---|---|
| Lead sources | **Facebook Lead Ads** webhook: endpoint verification (`hub.challenge`), `X-Hub-Signature-256` check, then the lead is read from the Graph API. **Zalo OA** `user_submit_info` webhook with `X-ZEvent-Signature` check. **Landing pages** webhook with an HMAC signature. Retried events never create a second lead. UTM tags are kept for every lead. |
| AI lead triage | A background worker sends each new lead's message to the **Claude API** (structured outputs) and gets back HOT / WARM / COLD, the service, and a one-line summary. Hot leads go to the front of the queue. The AI call runs outside the database transaction; after 3 failures, keyword rules decide. |
| Assignment and SLA | Each lead goes to the next active consultant (round robin with `FOR UPDATE SKIP LOCKED`), who is told on Zalo. A lead not called within 15 minutes raises one alert. |
| Customer care | Booking confirmation, reminders 24h and 2h before, aftercare (D+1), survey (D+7), no-show rebooking, and a monthly invitation for customers not seen in 90 days. |
| Delivery | Every message goes through an outbox table: workers claim batches with `FOR UPDATE SKIP LOCKED`, retry with back-off (1, 5, 15 min), recover rows left by a crashed worker, and resend by SMS when **Zalo ZNS** fails 3 times. ZNS uses approved template ids. |
| Content studio | One brief becomes a caption per platform (Facebook, Instagram, Threads, TikTok, YouTube Shorts, Zalo OA) through the Claude API, with rules against banned medical ad claims. A person edits and approves each draft; a job publishes it on schedule. Facebook posts go through the **Graph API** (`/{page-id}/feed`). |
| Dashboard | KPIs, a 30-day trend, and per-channel leads, first response time, booking rate, show-up rate, and revenue, all from SQL. React front end. |

Jobs that must run on one instance at a time take a PostgreSQL advisory lock.

## Live or simulated

`GET /api/integrations` and the Integrations screen show the mode of each integration.

| Integration | Live when | Otherwise |
|---|---|---|
| Claude API | `AI_PROVIDER=claude` and `ANTHROPIC_API_KEY` | keyword rules and caption templates |
| Facebook Lead Ads and Page posts | `FB_PAGE_ACCESS_TOKEN`, `FB_PAGE_ID`, `FB_APP_SECRET`, `FB_VERIFY_TOKEN` | the webhook is real; lead data and post ids are simulated |
| Zalo ZNS | `ZALO_OA_ACCESS_TOKEN` and `ZNS_TPL_*` template ids | simulated; phones ending in 9 fail, to show the SMS fallback |
| Zalo OA form webhook | always (`ZALO_APP_ID`, `ZALO_OA_SECRET_KEY`) | |
| SMS, Instagram, Threads, TikTok, YouTube Shorts | not wired yet | simulated |

## Run it

```bash
docker compose up -d                 # PostgreSQL 16 on port 5433
(cd web && npm ci && npm run build)  # React app into src/main/resources/static
mvn spring-boot:run
open http://localhost:8080
```

Front-end development with hot reload: `cd web && API_TARGET=http://localhost:8080 npm run dev`.

## Tests

```bash
mvn test
```

38 tests; the integration tests run against a real PostgreSQL in Docker (Testcontainers). They
cover the three webhooks and their signatures, idempotency, AI triage and its fallback, queue
order, round robin, SLA alerts, outbox retry and SMS fallback, crashed-worker recovery,
reminders and cancellation, aftercare, reactivation, content approval and publishing, the Graph
API and ZNS clients (mock HTTP server), and the dashboard numbers. GitHub Actions runs them on
every push.

## Deploy

`deploy/` has a single-VPS setup: app, PostgreSQL, and a Cloudflare Tunnel in Docker Compose,
with no public port open. Build the jar locally (`mvn package`), copy it next to
`deploy/docker-compose.prod.yml`, and run `docker compose -f docker-compose.prod.yml up -d --build`.

## Stack

Java 21, Spring Boot 3.5, Spring JDBC, PostgreSQL 16, Flyway, Anthropic Java SDK, React,
TypeScript, Vite, JUnit 5, Testcontainers, Docker, GitHub Actions, Cloudflare Tunnel.
