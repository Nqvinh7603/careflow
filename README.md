# CareFlow

Lead, customer care, and content automation for clinics and spas. A personal project built
with Spring Boot and PostgreSQL to show how the pieces of a clinic's marketing automation fit
together: where leads come from, who calls them, which messages go out, and which channel
actually brings revenue.

## What it does

| Area | Feature |
|---|---|
| Lead intake | `POST /api/webhooks/leads` with an HMAC-SHA256 signature (`X-Signature: sha256=…`). A retried event id does not create a second lead. UTM tags are read from the fields or from the landing page URL. Vietnamese phone numbers are normalized. |
| Assignment | Each new lead goes to the next active consultant (round robin, `FOR UPDATE SKIP LOCKED` so concurrent webhooks do not wait on each other). The consultant gets a Zalo OA message. |
| SLA alert | Every minute, leads not called within 15 minutes raise one alert and a Zalo message to their consultant. |
| Customer care | Booking sends a confirmation and schedules reminders 24h and 2h before. A finished treatment schedules an aftercare message (D+1) and a survey (D+7). A no-show gets a rebooking message. Customers whose last treatment was over 90 days ago are invited back, at most once a month. |
| Message delivery | Every message goes through an outbox table. Workers claim batches with `FOR UPDATE SKIP LOCKED`, retry with back-off (1, 5, 15 min), recover rows left by a crashed worker, and resend by SMS when Zalo ZNS fails 3 times. |
| AI content | The Claude API writes one caption per platform (Facebook, Instagram, Threads, TikTok, YouTube Shorts, Zalo OA) with structured outputs. A marketer edits and approves each draft; a job publishes approved posts at their scheduled time. |
| Dashboard | Leads, first response time, booking rate, show-up rate, and revenue per `utm_source`, in one SQL query. |

Scheduled jobs that must run on one instance only take a PostgreSQL advisory lock.

## What is simulated

The Zalo ZNS, SMS, Zalo OA, and social media senders are fakes that log the message
(`FakeSenders`, `FakeSocialPublisher`). Each is one interface (`MessageSender`,
`SocialPublisher`), so a real provider client replaces one class. Phone numbers ending in 9 make
the fake ZNS sender fail, to show the retry and SMS fallback.

## Run it

```bash
docker compose up -d                      # PostgreSQL 16 on port 5433
mvn spring-boot:run
open http://localhost:8080
```

To write captions with Claude instead of the offline templates:

```bash
export ANTHROPIC_API_KEY=...
AI_PROVIDER=claude mvn spring-boot:run
```

## Tests

```bash
mvn test
```

22 tests. The integration tests run against a real PostgreSQL in Docker (Testcontainers):
webhook signature and idempotency, round robin assignment, SLA alerts sent once, retry and SMS
fallback, crashed-worker recovery, reminder scheduling and cancellation, aftercare, reactivation
once a month, content approval and publishing, and the dashboard numbers.

## Stack

Java 21, Spring Boot 3.5, Spring JDBC (`JdbcClient`), PostgreSQL 16, Flyway, Anthropic Java SDK,
JUnit 5, Testcontainers, plain HTML and JavaScript for the screen.
