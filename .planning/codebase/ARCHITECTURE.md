# Architecture

**Analysis Date:** 2026-11-18

## Pattern Overview

**Overall:** Event-Driven Microservices Architecture with Distributed Saga Pattern (Hybrid Orchestration & Choreography)

**Key Characteristics:**
- **Decoupled Autonomous Services:** 6 standalone Spring Boot microservices organized around distinct banking sub-domains (`accountService`, `transactionService`, `fraudDetectionService`, `notificationService`, `paymentService`, `apiGateway`).
- **Hybrid Saga Pattern:** Initial sender debit is performed synchronously via OpenFeign RPC for immediate consistency, followed by asynchronous Kafka event choreographies for fraud screening, OTP step-up authentication, receiver crediting, and compensating refunds.
- **Event-Driven Asynchrony:** Services communicate state changes through Kafka topics (`transaction.initiated`, `verification.required`, `fraud.check.clean`, `transaction.completed`, `fraud.detected`, `transaction.otp.generated`).
- **Multi-Store State Separation:** Relational persistence (MySQL) for immutable financial ledger transactions and customer accounts; In-memory state (Redis) for real-time velocity metrics and expiring OTP tokens.

## Layers

Each Spring Boot microservice adheres to standard layered architecture:

```
┌────────────────────────────────────────────────────────┐
│               REST API / Controller Layer              │
│    AccountController, TransactionController (HTTP)     │
├────────────────────────────────────────────────────────┤
│                 Service / Business Layer               │
│   AccountService, TransactionService, FraudService     │
├──────────────────────────┬─────────────────────────────┤
│   Persistence Layer      │      Integration Layer      │
│   AccountRepository      │   Kafka Consumers/Producers │
│   TransactionRepository  │   OpenFeign Client Proxies  │
│   (Spring Data JPA)      │   RedisTemplate Operations  │
├──────────────────────────┴─────────────────────────────┤
│                   Domain / Model Layer                 │
│        Entities, Enums, DTOs, Event Records            │
└────────────────────────────────────────────────────────┘
```

**Controller Layer (`controller`):**
- Purpose: Exposes HTTP REST endpoints, validates incoming payloads (`@Valid`), and maps responses into client-facing DTOs.
- Key files:
  - `accountService/src/main/java/com/banking/accountService/controller/AccountController.java`
  - `transactionService/src/main/java/com/banking/transactionService/controller/TransactionController.java`

**Service Layer (`service`):**
- Purpose: Contains core banking business rules, initiates Saga workflows, performs fraud rule evaluations, and manages compensating rollbacks.
- Key files:
  - `accountService/src/main/java/com/banking/accountService/service/AccountService.java`
  - `transactionService/src/main/java/com/banking/transactionService/service/TransactionService.java`
  - `fraudDetectionService/src/main/java/com/example/fraud_detection_service/service/FraudDetectionService.java`
  - `notificationService/src/main/java/com/banking/notificationService/service/NotificationService.java`

**Event & Messaging Layer (`service` / `event`):**
- Purpose: Consumes Kafka messages, parses event payloads, and delegates processing to service components.
- Key files:
  - `accountService/src/main/java/com/banking/accountService/service/AccountEventConsumer.java`
  - `transactionService/src/main/java/com/banking/transactionService/service/TransactionEventConsumer.java`
  - `fraudDetectionService/src/main/java/com/example/fraud_detection_service/service/FraudDetectionEventConsumer.java`

**Client / RPC Layer (`client`):**
- Purpose: Declarative OpenFeign HTTP interfaces for synchronous inter-service communication.
- Key files:
  - `transactionService/src/main/java/com/banking/transactionService/client/AccountServiceClient.java`
  - `fraudDetectionService/src/main/java/com/example/fraud_detection_service/client/AccountServiceClient.java`

**Data Access Layer (`repository`):**
- Purpose: Spring Data JPA interfaces providing CRUD and specialized queries against MySQL.
- Key files:
  - `accountService/src/main/java/com/banking/accountService/repository/AccountRepository.java`
  - `transactionService/src/main/java/com/banking/transactionService/repository/TransactionRepository.java`

## Data Flow

### 1. Happy Path Transfer (Clean Transaction Flow)

```
[Client]
   │
   ▼ POST /api/v1/transactions/transfer
[Transaction Service]
   │
   ├── (1) Feign PUT /accounts/{sender}/deduct ──► [Account Service] (Balance deducted)
   │
   ├── (2) Saves Transaction status: PROCESSING in MySQL
   │
   └── (3) Publishes 'transaction.initiated' ────► [Kafka]
                                                      │
                                                      ▼
                                          [Fraud Detection Service]
                                                      │
                                                      ├── Feign GET /accounts/{sender}/balance
                                                      ├── Evaluates Velocity, Avg Amount, Balance %
                                                      └── Publishes 'fraud.check.clean' ──► [Kafka]
                                                                                               │
                                                                                               ▼
                                                                                   [Transaction Service]
                                                                                               │
                                                                                               ├── Updates status: COMPLETED
                                                                                               └── Publishes 'transaction.completed' ──► [Kafka]
                                                                                                                                            │
                                                                                                                                            ▼
                                                                                                                                  [Account Service]
                                                                                                                                  (Credits Receiver)
```

### 2. Suspicious Transaction & Step-Up OTP Verification Flow

```
[Fraud Detection Service]
   │ (Detects anomaly in velocity, baseline amount, or 90%+ balance drain)
   └── Publishes 'verification.required' ─────────► [Kafka]
                                                       │
                                                       ▼
                                           [Transaction Service]
                                                       │
                                                       ├── Generates 6-digit OTP
                                                       ├── Saves OTP to Redis (TTL 5 mins)
                                                       ├── Sets status: PENDING_VERIFICATION
                                                       └── Publishes 'transaction.otp.generated' ──► [Kafka]
                                                                                                        │
                                                                                                        ▼
                                                                                            [Notification Service]
                                                                                            (Dispatches SMS/Email OTP)

[Client]
   │
   ▼ POST /api/v1/transactions/{id}/verify?otp=123456
[Transaction Service]
   │
   ├── Checks Redis key: verification:otp{id}
   │
   ├──► [Case A: Valid OTP]
   │      ├── Removes OTP from Redis
   │      ├── Updates status: COMPLETED
   │      └── Publishes 'transaction.completed' ──► [Account Service] (Credits receiver)
   │
   ├──► [Case B: Wrong OTP]
   │      ├── Removes OTP from Redis
   │      ├── Publishes 'fraud.detected' ─────────► [Account Service] (Blocks Account)
   │      └── Triggers SAGA Compensation:
   │            ├── Feign PUT /accounts/{sender}/credit (Refunds sender)
   │            ├── Sets status: FLAGGED
   │            └── Publishes 'transaction.refunded'
   │
   └──► [Case C: Expired OTP (Redis key null)]
          └── Triggers SAGA Compensation:
                ├── Feign PUT /accounts/{sender}/credit (Refunds sender)
                ├── Sets status: FLAGGED
                └── Publishes 'transaction.refunded'
```

## Key Abstractions

**Saga Coordinator & Compensator:**
- Location: `transactionService/src/main/java/com/banking/transactionService/service/TransactionService.java`
- Functions: `transfer`, `verifyOTP`, `processCleanResult`, `compensateTransaction`, `blockAccountAndCompensate`.
- Responsibility: Manages state machine transitions across transaction statuses (`PROCESSING` -> `PENDING_VERIFICATION` / `COMPLETED` / `FLAGGED`).

**Fraud Check Engine:**
- Location: `fraudDetectionService/src/main/java/com/example/fraud_detection_service/service/FraudDetectionService.java`
- Core rules:
  1. *Velocity Rule (`isVelocityExceeded`):* Redis counter with 60s expiration; flags > 5 transactions/minute.
  2. *Amount Spike Rule (`isAmountSuspicious`):* Compares against rolling average in Redis; flags if `amount > avg * multiplier` (default multiplier = 5.0).
  3. *Balance Depletion Rule (`isBalanceCheckFailed`):* Flags transactions that consume > 90% of the sender's current balance.

**Event Contracts:**
- `TransactionInitiatedEvent` (`transactionService/src/main/java/com/banking/transactionService/event/TransactionInitiatedEvent.java`)
- `TransactionCompletedEvent` (`transactionService/src/main/java/com/banking/transactionService/event/TransactionCompletedEvent.java`)
- Untyped `Map<String, Object>` payloads used for `verification.required`, `fraud.check.clean`, `transaction.otp.generated`, `fraud.detected`, `transaction.refunded`.

## Entry Points

**REST Entry Points:**
- `AccountController`: `http://localhost:8081/api/v1/accounts`
  - `POST /` - Register customer account
  - `GET /{accountNumber}` - Query account details
  - `GET /{accountNumber}/balance` - Query balance
  - `PUT /{accountNumber}/block` - Lock account
  - `PUT /{accountNumber}/deduct` - Debit funds
  - `PUT /{accountNumber}/credit` - Credit funds
- `TransactionController`: `http://localhost:8082/api/v1/transactions`
  - `POST /transfer` - Trigger transfer Saga
  - `GET /{transactionId}` - Query transaction status
  - `GET /{accountNumber}` - Query customer transaction history
  - `POST /{transactionId}/verify?otp=...` - Complete step-up OTP challenge
- `ApiGatewayApplication`: `http://localhost:8080/`
  - Planned unified reverse proxy for client routing.

## Error Handling

**Current Strategy:**
- Synchronous exceptions: Unhandled `RuntimeException` instances thrown from service methods bubble up as standard Spring Boot `500 Internal Server Error` responses.
- Asynchronous Kafka consumers: Exception handling wrapped in `try/catch` blocks inside consumer methods, logging errors to `@Slf4j`.
- In `fraudDetectionService/src/main/java/com/example/fraud_detection_service/service/FraudDetectionEventConsumer.java`, exception is caught in an empty block, which risks silent event loss.
- Distributed failure handling: Managed via Saga compensation (`compensateTransaction`) which rolls back balance deductions by invoking the credit endpoint on `accountService`.

## Cross-Cutting Concerns

- **Logging:** SLF4J with Logback (via Lombok `@Slf4j`) logging info and error messages to standard output.
- **Validation:** Jakarta validation annotations (`@Valid`, `@NotBlank`, `@Email`, `@Positive`, `@NotNull`) on DTO classes.
- **Configuration Properties:** Injected via `@Value` annotations in `FraudDetectionService` (`fraud.max-transactions-per-minute`, etc.).

---

*Architecture analysis: 2026-11-18*
*Update after structural architectural changes*
