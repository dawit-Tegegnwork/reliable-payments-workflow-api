# Operations Guide

## Health checks

```bash
curl http://localhost:8082/actuator/health
curl http://localhost:8082/actuator/info
```

Use `/actuator/health` for container orchestration liveness probes.

## Logging

- **Format:** timestamp, thread, correlation ID, level, logger, message
- **Correlation ID:** `X-Correlation-Id` header — generated if absent, echoed in response
- **Financial logs:** transaction IDs and amounts only — no passwords, JWTs, or full request bodies

Example:

```
2026-07-03 08:25:21 [http-nio-8080-exec-4] [58ae16fb-...] INFO AuditService - audit action=DEPOSIT_COMPLETED entityType=transaction entityId=...
```

## Monitoring (production recommendations)

| Signal | Tool | Notes |
|--------|------|-------|
| HTTP latency / errors | Prometheus + Grafana or Datadog | Scrape Spring Actuator metrics |
| DB connection pool | HikariCP metrics via Actuator | Alert on pool exhaustion |
| Transaction failures | Custom metric counter | `INSUFFICIENT_BALANCE`, `IDEMPOTENCY_CONFLICT` |
| Audit gap detection | Scheduled reconciliation job | Compare ledger vs wallet balances |

This demo exposes `health` and `info` only. Production would enable `metrics` and integrate Micrometer.

## Rate limiting

**Not implemented in-app** — intentional for clarity. Recommended placement:

1. **API gateway** (Kong, AWS API Gateway, Cloudflare) — global per-IP limits
2. **Spring filter** (Bucket4j) — per-endpoint limits, e.g.:
   - `POST /auth/login` — 10 req/min per IP (brute-force protection)
   - `POST /transactions/*` — 60 req/min per user

Example Bucket4j placement:

```java
// Future: LoginRateLimitFilter before UsernamePasswordAuthenticationFilter
// Key: client IP + email
// Limit: 10 tokens per minute
```

## Security operations

| Secret | Location | Rotation |
|--------|----------|----------|
| `JWT_SECRET` | Environment variable | Rotate with dual-key validation window |
| DB password | Docker Compose / secrets manager | Rotate via connection pool drain |

Never commit `.env` — use `.env.example` as template.

## Backup and recovery

- PostgreSQL volume: `postgres-data` in Docker Compose
- Production: automated snapshots, point-in-time recovery, tested restore drills

## Runbook: pending withdrawal backlog

1. `GET /api/v1/admin/transactions?status=PENDING`
2. Verify beneficiary and balance
3. `PATCH /api/v1/admin/transactions/{id}/review` with `approved: true|false`
4. Export audit trail: `GET /api/v1/admin/audit`

## Runbook: reconciliation mismatch

1. `GET /api/v1/admin/reports/reconciliation?from=...&to=...`
2. If `balanced: false` for a wallet, inspect `ledger_entries` for that wallet
3. Compare against `transactions` table for the period
4. Escalate — do not manually edit balances without audit trail
