# Architecture

## System context

```mermaid
flowchart TB
    subgraph clients [Clients]
        UserApp[UserClient]
        AdminApp[AdminClient]
    end

    subgraph api [SpringBootAPI]
        Correlation[CorrelationIdFilter]
        JwtFilter[JwtAuthenticationFilter]
        Controllers[RESTControllers]
        Idempotency[IdempotencyService]
        TxService[TransactionService]
        AuditSvc[AuditService]
    end

    subgraph data [PostgreSQL]
        Users[(users)]
        Wallets[(wallets)]
        Transactions[(transactions)]
        Ledger[(ledger_entries)]
        Audit[(audit_events)]
        Idem[(idempotency_records)]
    end

    UserApp --> Correlation
    AdminApp --> Correlation
    Correlation --> JwtFilter
    JwtFilter --> Controllers
    Controllers --> Idempotency
    Idempotency --> TxService
    TxService --> Users
    TxService --> Wallets
    TxService --> Transactions
    TxService --> Ledger
    TxService --> AuditSvc
    AuditSvc --> Audit
    Idempotency --> Idem
```

## Transfer request flow

1. Client sends `POST /api/v1/transactions/transfer` with JWT and `Idempotency-Key`.
2. `JwtAuthenticationFilter` validates token and sets security context.
3. Controller checks idempotency cache; returns cached response if key exists.
4. `TransactionService` opens a DB transaction:
   - Locks source wallet (`PESSIMISTIC_WRITE`)
   - Validates balance
   - Creates `transactions` row
   - Debits source, credits destination
   - Writes `ledger_entries` (double-entry)
   - Writes `audit_events`
   - Stores idempotency record
5. Commits and returns `201 Created`.

## Layer responsibilities

| Layer | Responsibility |
|-------|----------------|
| `web` | HTTP mapping, DTO validation, error responses |
| `service` | Business rules, transactions, idempotency, audit |
| `repository` | JPA data access, pessimistic lock query |
| `domain` | Entities and enums |
| `security` | JWT issue/parse, Spring Security config |
| `seed` | Demo data on empty database |

## Transaction status lifecycle

```mermaid
stateDiagram-v2
    [*] --> PENDING: Large withdrawal
    [*] --> COMPLETED: Deposit / transfer / small withdrawal
    PENDING --> COMPLETED: Admin approves
    PENDING --> REJECTED: Admin rejects
    [*] --> FAILED: Insufficient balance
```

## Deployment (local)

Docker Compose runs two services:

- `postgres:16-alpine` on host port **5433**
- Spring Boot API on host port **8082**

Flyway applies schema on startup. Seed data loads when the database is empty.
