# Reliable Payments Workflow API

Production-style **Java Spring Boot** portfolio project demonstrating wallet balances, idempotent transactions, audit logging, RBAC, and admin reconciliation workflows.

**Portfolio demo only** — not a licensed payment processor, not connected to real banks or mobile-money networks, and not deployed as a production financial system.

[![Tests](https://github.com/dawit-Tegegnwork/reliable-payments-workflow-api/actions/workflows/ci.yml/badge.svg)](https://github.com/dawit-Tegegnwork/reliable-payments-workflow-api/actions/workflows/ci.yml)

**Stack:** Java 21 · Spring Boot 3.4 · PostgreSQL 16 · Flyway · JWT · Docker

## Quick start (Docker)

```bash
docker compose up --build
curl http://localhost:8082/actuator/health
open http://localhost:8082/swagger-ui.html
```

**Seeded demo accounts** (password for all: `ChangeMe123!`):

| Email | Role | Notes |
|-------|------|-------|
| `admin@demo.local` | ADMIN | Review pending withdrawals, export CSV |
| `alice@demo.local` | USER | Has transfer history |
| `bob@demo.local` | USER | Has a pending large withdrawal |

## What this proves for recruiters

- **Reliable API design** — RESTful resources, validation, consistent error JSON, OpenAPI docs
- **Financial correctness** — integer cents, pessimistic wallet locking, DB transactions, double-entry ledger
- **Idempotency** — `Idempotency-Key` header prevents duplicate debits on client retries
- **Auditability** — append-only audit events for every financial action
- **Security** — JWT authentication, BCrypt passwords, role-based admin access
- **Operations thinking** — health checks, structured logging with correlation IDs, reconciliation reports, CSV export
- **Engineering discipline** — Flyway migrations, integration tests, GitHub Actions CI, Docker Compose

## Interview talking points

1. **Why pessimistic locking?** Transfers debit/credit two wallet rows atomically. `SELECT … FOR UPDATE` prevents concurrent transfers from overdrafting the same balance.
2. **How does idempotency work?** Each mutating request stores `(user_id, idempotency_key) → response`. Retries return the cached response without re-processing.
3. **How do you reconcile?** Ledger entries record debits/credits with `balance_after_cents`. Admin reconciliation compares wallet balance vs ledger roll-up.
4. **Auth vs authorization?** JWT proves identity (authentication). `@PreAuthorize` / URL rules enforce who can call admin endpoints (authorization).
5. **What would you add for production?** Rate limiting at the gateway, HSM/KMS for secrets, outbox pattern for async payouts, multi-currency, observability (metrics/traces).

## How this maps to fintech / cash-transfer systems

| This project | Real-world analogue |
|--------------|---------------------|
| Wallet balance | Beneficiary account / mobile wallet balance |
| Deposit | Inbound funding, grant disbursement |
| Withdrawal | Cash-out / payout to external account |
| Transfer | P2P or internal ledger movement |
| Pending withdrawal + admin review | High-value payout approval (GiveDirectly-style) |
| Idempotency key | Safe retries from unreliable mobile clients |
| Audit log | Compliance and fraud investigation trail |
| Reconciliation report | Finance ops daily balance check |

## Architecture

See [docs/architecture.md](docs/architecture.md).

```mermaid
flowchart LR
    Client --> JWT[JWT Filter]
    JWT --> API[REST Controllers]
    API --> Idem[Idempotency Check]
    Idem --> Svc[Transaction Service]
    Svc --> PG[(PostgreSQL)]
    Svc --> Audit[Audit Log]
```

## Data model

See [docs/data-model.md](docs/data-model.md).

Core tables: `users`, `wallets`, `transactions`, `ledger_entries`, `audit_events`, `idempotency_records`.

Money is stored as **BIGINT cents** (USD) to avoid floating-point errors.

## API examples

### Register and login

```bash
curl -s -X POST http://localhost:8082/api/v1/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"email":"me@example.com","password":"Password123!"}'

curl -s -X POST http://localhost:8082/api/v1/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"me@example.com","password":"Password123!"}'
```

Save the `accessToken` from the response.

### Deposit

```bash
TOKEN="<accessToken>"
WALLET_ID="<wallet-uuid-from-/accounts/me>"

curl -s -X POST http://localhost:8082/api/v1/transactions/deposit \
  -H "Authorization: Bearer $TOKEN" \
  -H "Idempotency-Key: $(uuidgen)" \
  -H 'Content-Type: application/json' \
  -d "{\"walletId\":\"$WALLET_ID\",\"amountCents\":5000}"
```

### Transfer (with idempotency)

```bash
IDEM_KEY="$(uuidgen)"
curl -s -X POST http://localhost:8082/api/v1/transactions/transfer \
  -H "Authorization: Bearer $TOKEN" \
  -H "Idempotency-Key: $IDEM_KEY" \
  -H 'Content-Type: application/json' \
  -d '{"destinationWalletId":"<dest-wallet-uuid>","amountCents":1000}'

# Retry with same key — returns identical transaction, no double debit
curl -s -X POST http://localhost:8082/api/v1/transactions/transfer \
  -H "Authorization: Bearer $TOKEN" \
  -H "Idempotency-Key: $IDEM_KEY" \
  -H 'Content-Type: application/json' \
  -d '{"destinationWalletId":"<dest-wallet-uuid>","amountCents":1000}'
```

### Admin: review pending withdrawal

```bash
ADMIN_TOKEN="<admin-jwt>"

curl -s http://localhost:8082/api/v1/admin/transactions?status=PENDING \
  -H "Authorization: Bearer $ADMIN_TOKEN"

curl -s -X PATCH "http://localhost:8082/api/v1/admin/transactions/<tx-id>/review" \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"approved":true,"reason":"Verified beneficiary"}'
```

### Admin: reconciliation and CSV export

```bash
curl -s "http://localhost:8082/api/v1/admin/reports/reconciliation?from=2026-01-01T00:00:00Z&to=2026-12-31T23:59:59Z" \
  -H "Authorization: Bearer $ADMIN_TOKEN"

curl -s "http://localhost:8082/api/v1/admin/export/transactions.csv" \
  -H "Authorization: Bearer $ADMIN_TOKEN" -o transactions.csv
```

## Local development

**Requirements:** Java 21, Maven 3.9+, Docker

```bash
# Start Postgres only
docker compose up -d postgres

# Run API locally
export SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5433/payments
export JWT_SECRET=local-dev-secret-change-me-min-32-chars
mvn spring-boot:run
```

## Run tests

```bash
# Start Postgres (port 5433)
docker compose up -d postgres
docker exec reliable-payments-workflow-api-postgres-1 \
  psql -U payments -d payments -c "CREATE DATABASE payments_test;" 2>/dev/null || true

SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5433/payments_test mvn test
```

CI runs the same tests against a PostgreSQL service container on GitHub Actions.

## Authentication and authorization

| Layer | Mechanism |
|-------|-----------|
| Authentication | JWT bearer token after login/register |
| Authorization | `ROLE_USER` for wallet ops, `ROLE_ADMIN` for `/api/v1/admin/**` |
| Password storage | BCrypt hash — never logged or returned in API responses |

## Known limitations and next improvements

- Single currency (USD), single region, synchronous processing only
- No external PSP / bank / mobile-money integration
- No distributed sagas, outbox, or message queues
- Rate limiting documented but not fully implemented (see [docs/operations.md](docs/operations.md))
- JWT secret from environment — production would use KMS/HSM rotation
- No PCI scope — this is a demo ledger, not card processing

## Documentation

- [Architecture](docs/architecture.md)
- [Data model](docs/data-model.md)
- [Operations](docs/operations.md)

## License

MIT — portfolio/educational use.
