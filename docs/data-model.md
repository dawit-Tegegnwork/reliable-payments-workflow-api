# Data Model

## Entity relationship diagram

```mermaid
erDiagram
    users ||--o| wallets : owns
    users ||--o{ transactions : initiates
    wallets ||--o{ transactions : source
    wallets ||--o{ transactions : destination
    transactions ||--o{ ledger_entries : posts
    users ||--o{ audit_events : actor
    users ||--o{ idempotency_records : owns

    users {
        uuid id PK
        string email UK
        string password_hash
        string role
        timestamptz created_at
    }
    wallets {
        uuid id PK
        uuid user_id FK UK
        bigint balance_cents
        string currency
        int version
        timestamptz updated_at
    }
    transactions {
        uuid id PK
        string type
        string status
        bigint amount_cents
        uuid source_wallet_id FK
        uuid dest_wallet_id FK
        uuid initiated_by FK
        string idempotency_key
        string failure_reason
        timestamptz created_at
        timestamptz completed_at
    }
    ledger_entries {
        uuid id PK
        uuid transaction_id FK
        uuid wallet_id FK
        string direction
        bigint amount_cents
        bigint balance_after_cents
        timestamptz created_at
    }
    audit_events {
        uuid id PK
        uuid actor_user_id FK
        string action
        string entity_type
        uuid entity_id
        jsonb metadata
        timestamptz created_at
    }
    idempotency_records {
        uuid id PK
        uuid user_id FK
        string idempotency_key
        string request_fingerprint
        int response_status
        jsonb response_body
        timestamptz created_at
    }
```

## Field notes

### Money

- All amounts are **BIGINT cents** (e.g. `5000` = $50.00).
- `wallets.balance_cents` has a `CHECK (balance_cents >= 0)` constraint.

### Wallets

- One wallet per user (`user_id` unique).
- `@Version` column supports optimistic conflict detection; transfers use pessimistic locks.

### Transactions

- `DEPOSIT` — credits `dest_wallet_id`
- `WITHDRAWAL` — debits `source_wallet_id`; amounts above threshold stay `PENDING`
- `TRANSFER` — debits source, credits destination atomically

### Ledger entries

Double-entry bookkeeping per completed movement:

| Direction | Meaning |
|-----------|---------|
| `DEBIT` | Money leaving wallet |
| `CREDIT` | Money entering wallet |

`balance_after_cents` snapshots the wallet balance after each entry for audit/reconciliation.

### Idempotency records

- Unique on `(user_id, idempotency_key)`
- `request_fingerprint` is SHA-256 of request body — reusing a key with different payload returns `409 Conflict`

### Audit events

Append-only. Metadata includes transaction IDs and amounts — never passwords or JWTs.

## Migrations

Schema is managed by Flyway: `src/main/resources/db/migration/V1__init.sql`
