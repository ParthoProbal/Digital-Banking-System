# Digital Banking System

An event-driven digital banking backend built with Spring Boot microservices. It provides account management, saga-based money transfers, rule-based fraud detection with OTP step-up verification, and deposit payments through SSLCommerz.

The system is composed of six independent services, a static payment test frontend, and a Docker Compose stack for MySQL, Redis, Kafka, Zookeeper, and phpMyAdmin.

---

## Table of Contents

- [Overview](#overview)
- [Key Features](#key-features)
- [Architecture](#architecture)
- [Technology Stack](#technology-stack)
- [Project Structure](#project-structure)
- [Prerequisites](#prerequisites)
- [Installation and Setup](#installation-and-setup)
- [Configuration](#configuration)
- [Running the Application](#running-the-application)
- [API Reference](#api-reference)
- [Database Design](#database-design)
- [How the Components Communicate](#how-the-components-communicate)
- [Testing](#testing)
- [Diagrams](#diagrams)
- [Known Limitations and Open Questions](#known-limitations-and-open-questions)
- [Future Improvements](#future-improvements)
- [License](#license)

---

## Overview

The project models a small digital bank split into bounded contexts:

| Service | Package | Port | Responsibility |
|---|---|---|---|
| [`apiGateway`](./apiGateway) | `com.banking.apiGateway` | 8080 | Reverse proxy, CORS, Redis-based request rate limiting |
| [`accountService`](./accountService) | `com.banking.accountService` | 8081 | Account creation, lookup, balance, blocking, debit and credit |
| [`transactionService`](./transactionService) | `com.banking.transactionService` | 8082 | Transfer saga coordination, OTP generation and verification, history |
| [`paymentService`](./paymentService) | `com.banking.paymentService` | 8083 | SSLCommerz checkout session, webhook validation, payment events |
| [`fraudDetectionService`](./fraudDetectionService) | `com.example.fraud_detection_service` | 8084 | Velocity, amount anomaly, and balance-ratio fraud checks |
| [`notificationService`](./notificationService) | `com.banking.notificationService` | 8085 | Consumes domain events and composes customer alerts (log output only) |
| [`frontend`](./frontend) | static HTML/JS | 5500 | Test page for creating a payment order |

All services are standalone Maven projects under one repository root. There is no parent aggregator POM.

---

## Key Features

- **Account lifecycle** - create accounts with generated 12-digit account numbers, fetch account details and balances, block accounts, and debit or credit funds.
- **Saga-based transfers** - the sender is debited synchronously through OpenFeign, then the transaction is screened asynchronously through Kafka before completion or compensation.
- **Rule-based fraud detection** - three checks backed by Redis:
  - velocity (more than 5 transactions per minute per account),
  - amount anomaly (amount higher than 5x the stored rolling average),
  - balance ratio (amount above 90% of the current balance).
- **Step-up OTP verification** - suspicious transactions are paused, a 6-digit OTP is stored in Redis for 5 minutes, and the customer must verify it.
- **Compensating transactions** - expired or incorrect OTPs refund the sender, mark the transaction `FLAGGED`, and (for a wrong OTP) request that the account be blocked.
- **Payment integration** - creates SSLCommerz sandbox sessions, validates webhook callbacks against the SSLCommerz validation API, and publishes `payment.completed` / `payment.failed` events.
- **Event-driven notifications** - a notification service consumes OTP, transfer, refund, fraud, and payment events and renders alert messages.
- **API gateway** - path-based routing, global CORS, duplicate CORS header de-duplication, and per-route Redis token-bucket rate limits.
- **Relational persistence** - MySQL with Spring Data JPA/Hibernate schema generation.
- **Health endpoints** - Spring Boot Actuator `health` and `info`.

---

## Architecture

The system uses **event-driven microservices** with a **hybrid saga**: one synchronous debit call at the start, then Kafka choreography for fraud screening, OTP verification, completion, and refunds.

```mermaid
flowchart LR
    Client[Client / Frontend]

    subgraph Edge
        GW[apiGateway :8080]
    end

    subgraph Services
        ACC[accountService :8081]
        TXN[transactionService :8082]
        PAY[paymentService :8083]
        FRAUD[fraudDetectionService :8084]
        NOTIF[notificationService :8085]
    end

    subgraph Infrastructure
        DB[(MySQL 8)]
        REDIS[(Redis)]
        KAFKA[[Kafka]]
        SSL[[SSLCommerz Sandbox]]
    end

    Client --> GW
    GW --> ACC
    GW --> TXN
    GW --> PAY

    TXN -- Feign: deduct / credit --> ACC
    FRAUD -- Feign: balance --> ACC

    ACC --> DB
    TXN --> DB
    PAY --> DB

    TXN --> REDIS
    FRAUD --> REDIS
    GW --> REDIS

    ACC <--> KAFKA
    TXN <--> KAFKA
    FRAUD <--> KAFKA
    NOTIF <--> KAFKA
    PAY --> KAFKA
    PAY <--> SSL
```

Each service follows the classic layered layout: `controller` → `service` → `repository` / integration clients, with `entity`, `dto`, `event`, `config`, and `client` packages.

---

## Technology Stack

### Languages and Runtime

| Technology | Version | Used in |
|---|---|---|
| Java | 17 | All backend services |
| JavaScript (ES modules) | Browser-native | `frontend` |
| HTML / CSS | - | `frontend` |
| YAML / XML | - | Configuration and Maven POMs |

### Frameworks and Libraries

| Technology | Version / Notes | Used in |
|---|---|---|
| Spring Boot | 4.1.1 (`fraudDetectionService`: 4.1.2) | All services |
| Spring Cloud | 2025.1.3 (`fraudDetectionService`: 2025.1.4) | `apiGateway`, `transactionService`, `fraudDetectionService` |
| Spring Web MVC | `spring-boot-starter-webmvc` | All services except `apiGateway` |
| Spring Cloud Gateway (WebFlux) | `spring-cloud-starter-gateway-server-webflux` | `apiGateway` |
| Spring Data JPA / Hibernate | - | `accountService`, `transactionService`, `paymentService` |
| Spring Data Redis | - | `transactionService`, `fraudDetectionService` |
| Spring Data Redis Reactive | - | `apiGateway` |
| Spring Kafka | `spring-boot-starter-kafka` | All services except `apiGateway` |
| Spring Cloud OpenFeign | - | `transactionService`, `fraudDetectionService` |
| Jakarta Bean Validation | - | `accountService`, `transactionService`, `paymentService` |
| Spring Boot Actuator | - | All services |
| Spring Mail | Starter only, no sender configured | `paymentService`, `notificationService` |
| Lombok | - | All services |
| MySQL Connector/J | Runtime | `accountService`, `transactionService`, `paymentService` |

### Infrastructure

| Component | Image / Version | Port | Purpose |
|---|---|---|---|
| MySQL | `mysql:8.0` | 3306 | Account, transaction, and payment data |
| Redis | `redis:latest` | 6379 | OTP storage, fraud counters, gateway rate limiting |
| Kafka | `confluentinc/cp-kafka:7.4.0` | 9092 | Asynchronous event bus |
| Zookeeper | `confluentinc/cp-zookeeper:7.4.0` | Internal 2181 | Kafka coordination |
| phpMyAdmin | `phpmyadmin:latest` | 9090 | Database administration |
| Frontend | `python:3.12-alpine` | 5500 | Static file server |

### Testing

| Technology | Notes |
|---|---|
| JUnit 5 (Jupiter) | Via Spring Boot test starters |
| Spring Boot Test | One `@SpringBootTest` context-load test per service |

---

## Project Structure

```text
Digital-Banking-System/
├── docker-compose.yml              # MySQL, Redis, Kafka, Zookeeper, phpMyAdmin, frontend
├── accountService/
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/banking/accountService/
│       │   ├── AccountServiceApplication.java
│       │   ├── controller/AccountController.java
│       │   ├── service/AccountService.java
│       │   ├── service/AccountEventConsumer.java
│       │   ├── repository/AccountRepository.java
│       │   ├── entity/Account.java, AccountType.java, AccountStatus.java
│       │   └── dto/CreateAccountRequest.java, AccountResponse.java
│       └── resources/application.yaml
├── transactionService/
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/banking/transactionService/
│       │   ├── TransactionServiceApplication.java
│       │   ├── controller/TransactionController.java
│       │   ├── service/TransactionService.java
│       │   ├── service/TransactionEventConsumer.java
│       │   ├── repository/TransactionRepository.java
│       │   ├── client/AccountServiceClient.java
│       │   ├── config/RedisConfig.java
│       │   ├── event/TransactionInitiatedEvent.java, TransactionCompletedEvent.java
│       │   ├── entity/Transaction.java, TransactionType.java, TransactionStatus.java
│       │   └── dto/TransferRequest.java, TransactionResponse.java
│       └── resources/application.yaml
├── fraudDetectionService/
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/example/fraud_detection_service/
│       │   ├── FraudDetectionServiceApplication.java
│       │   ├── service/FraudDetectionService.java
│       │   ├── service/FraudDetectionEventConsumer.java
│       │   ├── client/AccountServiceClient.java
│       │   └── model/FraudCheckResult.java
│       └── resources/application.yaml
├── paymentService/
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/banking/paymentService/
│       │   ├── PaymentServiceApplication.java
│       │   ├── controller/PaymentController.java
│       │   ├── service/PaymentService.java
│       │   ├── repository/PaymentRepository.java
│       │   ├── config/corsConfig.java
│       │   ├── entity/Payment.java, PaymentStatus.java
│       │   └── dto/CreatePaymentRequest.java, PaymentOrderResponse.java
│       └── resources/application.yaml
├── notificationService/
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/banking/notificationService/
│       │   ├── NotificationServiceApplication.java
│       │   └── service/NotificationService.java
│       └── resources/application.yaml
├── apiGateway/
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/banking/apiGateway/
│       │   ├── ApiGatewayApplication.java
│       │   └── config/RateLimiterConfig.java
│       └── resources/application.yaml
├── frontend/
│   ├── index.html
│   ├── css/styles.css
│   └── js/app.js, api.js, config.js, ui.js
└── .planning/codebase/             # Dated analysis notes (historical, not authoritative)
```

> The documents in `.planning/codebase/` are dated analyses (2026-11-18) and describe an earlier state of the repository. They are not a source of truth; this README reflects the current source code.

---

## Prerequisites

| Requirement | Notes |
|---|---|
| JDK 17 | Declared as `java.version` in every POM |
| Apache Maven 3.9+ | Required because most services are missing the Maven wrapper configuration (see below) |
| Docker Engine + Docker Compose | For MySQL, Redis, Kafka, Zookeeper, phpMyAdmin, frontend |
| Git | To clone the repository |
| Python 3.12 | Only if serving the frontend outside Docker |
| Internet access | Required for Maven dependencies and the SSLCommerz sandbox |

> Each service contains `mvnw` / `mvnw.cmd`, but only `fraudDetectionService` includes `.mvn/wrapper/maven-wrapper.properties`. The other five wrappers cannot resolve a Maven distribution as committed. Use an installed `mvn`, or add the missing wrapper configuration. **Requires confirmation** if the wrapper is expected to be used.

---

## Installation and Setup

1. **Clone the repository**

   ```bash
   git clone https://github.com/ParthoProbal/Digital-Banking-System.git
   cd Digital-Banking-System
   ```

2. **Start the infrastructure**

   ```bash
   docker compose up -d
   ```

   This starts `redis`, `mysql`, `phpmyadmin`, `zookeeper`, `kafka`, and `frontend`. MySQL is initialized with `MYSQL_ROOT_PASSWORD=root`; phpMyAdmin is available at <http://localhost:9090> (server `mysql`, user `root`, password `root`).

3. **Build each service** (run from the repository root, or `cd` into each directory first)

   ```bash
   mvn -f accountService/pom.xml clean package
   mvn -f transactionService/pom.xml clean package
   mvn -f fraudDetectionService/pom.xml clean package
   mvn -f paymentService/pom.xml clean package
   mvn -f notificationService/pom.xml clean package
   mvn -f apiGateway/pom.xml clean package
   ```

   If the infrastructure is not running yet, the context-load tests may fail; add `-DskipTests` to package only.

4. **Configure SSLCommerz credentials (optional, payment only)**

   `paymentService/src/main/resources/application.yaml` declares `sslcommerz.store-id` and `sslcommerz.store-password` with empty values. The payment flow cannot create a session until sandbox credentials are supplied. **Requires confirmation** of the intended credential source.

5. **Start the services** in the order described in [Running the Application](#running-the-application).

---

## Configuration

All configuration lives in each service's [`src/main/resources/application.yaml`](./accountService/src/main/resources/application.yaml). The services do **not** read environment variables directly; Docker Compose supplies environment variables only to its own containers.

### Service Configuration

| Property | Service | Value in repository | Purpose |
|---|---|---|---|
| `server.port` | `accountService` | `8081` | HTTP port |
| `server.port` | `transactionService` | `8082` | HTTP port |
| `server.port` | `paymentService` | `8083` | HTTP port |
| `server.port` | `fraudDetectionService` | `8084` | HTTP port |
| `server.port` | `notificationService` | `8085` | HTTP port |
| `server.port` | `apiGateway` | `8080` | HTTP port |
| `spring.datasource.url` | account / transaction / payment | `jdbc:mysql://localhost:3306/<db>?createDatabaseIfNotExist=true` | Databases `account_db`, `transaction_db`, `payment_db` |
| `spring.datasource.username` | account / transaction / payment | `root` | MySQL user |
| `spring.datasource.password` | account / transaction / payment | `root` | MySQL password |
| `spring.jpa.hibernate.ddl-auto` | account / transaction / payment | `update` | Hibernate schema generation |
| `spring.jpa.show-sql` | account / transaction / payment | `true` | SQL logging |
| `spring.kafka.bootstrap-servers` | all Kafka services | `localhost:9092` | Kafka broker |
| `spring.data.redis.host` | transaction / fraud / gateway | `localhost` | Redis host |
| `spring.data.redis.port` | transaction / fraud / gateway | `6379` | Redis port |
| `account.service.url` | transaction / fraud | `http://localhost:8081` | Feign target |
| `fraud.max-transactions-per-minute` | fraud | `5` | Velocity threshold |
| `fraud.velocity-window-seconds` | fraud | `60` | Velocity window / Redis TTL |
| `fraud.suspicious-amount-multiplier` | fraud | `5` | Amount anomaly multiplier |
| `fraud.max-balance-percentage` | fraud | `0.90` | Maximum balance share per transaction |
| `sslcommerz.store-id` | payment | *(empty)* | SSLCommerz sandbox store ID |
| `sslcommerz.store-password` | payment | *(empty)* | SSLCommerz sandbox password |
| `management.endpoints.web.exposure.include` | all | `health,info` (`apiGateway` also `gateway`) | Actuator exposure |

### Kafka Settings

| Setting | Value |
|---|---|
| Key serializer / deserializer | `StringSerializer` / `StringDeserializer` |
| Value serializer / deserializer | `JacksonJsonSerializer` / `JacksonJsonDeserializer` |
| `spring.json.trusted.packages` | `*` |
| `spring.json.use.type.headers` | `false` |
| `spring.json.value.default.type` | `java.util.HashMap` |
| `auto-offset-reset` | `earliest` |

Consumer group IDs as configured: `account-service-group`, `transaction-service-group`, `fraud-service-group`, `notification-service-group`. The fraud consumer for `transaction.initiated` overrides the group with `fraud-detection-group`.

### Docker Compose Environment

| Container | Variable | Value |
|---|---|---|
| `mysql` | `MYSQL_ROOT_PASSWORD` | `root` |
| `phpmyadmin` | `PMA_HOST` | `mysql` |
| `zookeeper` | `ZOOKEEPER_CLIENT_PORT` | `2181` |
| `zookeeper` | `ZOOKEEPER_TICK_TIME` | `2000` |
| `kafka` | `KAFKA_BROKER_ID` | `1` |
| `kafka` | `KAFKA_ZOOKEEPER_CONNECT` | `zookeeper:2181` |
| `kafka` | `KAFKA_ADVERTISED_LISTENERS` | `PLAINTEXT://kafka:29092,PLAINTEXT_HOST://localhost:9092` |
| `kafka` | `KAFKA_AUTO_CREATE_TOPICS_ENABLE` | `true` |

---

## Running the Application

Start the infrastructure first, then the services. Each service runs in its own terminal.

| Order | Service | Command | Port |
|---|---|---|---|
| 0 | Infrastructure | `docker compose up -d` | 3306, 6379, 9092, 9090, 5500 |
| 1 | `accountService` | `cd accountService && mvn spring-boot:run` | 8081 |
| 2 | `fraudDetectionService` | `cd fraudDetectionService && mvn spring-boot:run` | 8084 |
| 3 | `transactionService` | `cd transactionService && mvn spring-boot:run` | 8082 |
| 4 | `paymentService` | `cd paymentService && mvn spring-boot:run` | 8083 |
| 5 | `notificationService` | `cd notificationService && mvn spring-boot:run` | 8085 |
| 6 | `apiGateway` | `cd apiGateway && mvn spring-boot:run` | 8080 |

On Windows, use `mvnw.cmd` where the wrapper is configured, or `mvn` as shown.

Alternatively, run the packaged JARs:

```bash
java -jar accountService/target/accountService-0.0.1-SNAPSHOT.jar
java -jar transactionService/target/transactionService-0.0.1-SNAPSHOT.jar
java -jar fraudDetectionService/target/fraud-detection-service-0.0.1-SNAPSHOT.jar
java -jar paymentService/target/paymentService-0.0.1-SNAPSHOT.jar
java -jar notificationService/target/notificationService-0.0.1-SNAPSHOT.jar
java -jar apiGateway/target/apiGateway-0.0.1-SNAPSHOT.jar
```

The frontend is served by Docker Compose at <http://localhost:5500>. To run it without Docker:

```bash
cd frontend
python -m http.server 5500
```

Health checks are available at `http://localhost:<port>/actuator/health`.

---

## API Reference

All paths below can be reached through the gateway at `http://localhost:8080` when the matching route is configured.

### Gateway Routes

Configured in [`apiGateway/src/main/resources/application.yaml`](./apiGateway/src/main/resources/application.yaml):

| Route | Upstream | Rate limit (replenish / burst) |
|---|---|---|
| `/api/v1/accounts/**` | `http://localhost:8081` | 10 / 20 |
| `/api/v1/transactions/**` | `http://localhost:8082` | 10 / 20 |
| `/api/v1/payments/**` | `http://localhost:8083` | 5 / 10 |

The rate limiter is keyed by the client's remote IP address ([`RateLimiterConfig.java`](./apiGateway/src/main/java/com/banking/apiGateway/config/RateLimiterConfig.java)).

### Account Service

Base path: `/api/v1/accounts` ([`AccountController.java`](./accountService/src/main/java/com/banking/accountService/controller/AccountController.java))

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/v1/accounts` | Create an account |
| `GET` | `/api/v1/accounts/{accountNumber}` | Get account details |
| `GET` | `/api/v1/accounts/{accountNumber}/balance` | Get balance |
| `PUT` | `/api/v1/accounts/{accountNumber}/block` | Block an account |
| `PUT` | `/api/v1/accounts/{accountNumber}/deduct?amount=` | Debit an account |
| `PUT` | `/api/v1/accounts/{accountNumber}/credit?amount=` | Credit an account |

**Create an account**

```bash
curl -X POST http://localhost:8080/api/v1/accounts \
  -H "Content-Type: application/json" \
  -d '{
    "accountHolderName": "Jane Doe",
    "email": "jane@example.com",
    "phone": "01700000000",
    "accountType": "SAVINGS",
    "initialDeposit": 1000.00
  }'
```

`201 Created` (example values):

```json
{
  "id": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
  "accountNumber": "000123456789",
  "accountHolderName": "Jane Doe",
  "email": "jane@example.com",
  "phone": "01700000000",
  "accountType": "SAVINGS",
  "status": "ACTIVE",
  "balance": 1000.00,
  "dailyTransactionLimit": 100000,
  "createdAt": "2026-12-11T10:15:30"
}
```

Notes:
- `accountType` accepts `SAVINGS`, `CURRENT`, or `FIXED_DEPOSIT`.
- The daily limit is set to `100000` for `SAVINGS` and `500000` for all other types.
- The account number is a random, zero-padded 12-digit string.

**Fetch balance**

```bash
curl http://localhost:8080/api/v1/accounts/000123456789/balance
```

```text
1000.00
```

**Debit / credit**

```bash
curl -X PUT "http://localhost:8080/api/v1/accounts/000123456789/deduct?amount=250.00"
curl -X PUT "http://localhost:8080/api/v1/accounts/000123456789/credit?amount=250.00"
```

Both return a plain-text confirmation. Debits fail with an exception if the account is not `ACTIVE` or has insufficient funds.

### Transaction Service

Base path: `/api/v1/transactions` ([`TransactionController.java`](./transactionService/src/main/java/com/banking/transactionService/controller/TransactionController.java))

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/v1/transactions/transfer` | Start a transfer saga |
| `GET` | `/api/v1/transactions/{transactionId}` | Get a transaction by ID |
| `GET` | `/api/v1/transactions/{accountNumber}` | Get history for an account |
| `POST` | `/api/v1/transactions/{transactionId}/verify?otp=` | Verify the OTP of a pending transaction |

> The two `GET` endpoints use the same single-segment path shape. How they are meant to be disambiguated **requires confirmation**; see [Known Limitations](#known-limitations-and-open-questions).

**Start a transfer**

```bash
curl -X POST http://localhost:8080/api/v1/transactions/transfer \
  -H "Content-Type: application/json" \
  -d '{
    "senderAccountNumber": "000123456789",
    "receiverAccountNumber": "000987654321",
    "amount": 250.00,
    "description": "Rent"
  }'
```

`201 Created` (example values):

```json
{
  "id": "b2a1c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d",
  "senderAccountNumber": "000123456789",
  "receiverAccountNumber": "000987654321",
  "amount": 250.00,
  "type": "TRANSFER",
  "status": "PROCESSING",
  "description": "Rent",
  "failureReason": null,
  "referenceNumber": "6f1c2d3e-4a5b-6c7d-8e9f-0a1b2c3d4e5f",
  "createdAt": "2026-12-11T10:20:00",
  "completedAt": null
}
```

**Verify an OTP**

```bash
curl -X POST "http://localhost:8080/api/v1/transactions/b2a1c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d/verify?otp=123456"
```

Possible outcomes:
- valid OTP - status becomes `COMPLETED`, and the receiver is credited through Kafka;
- wrong OTP - the sender is refunded, the account is blocked, and the status becomes `FLAGGED`;
- expired OTP - the sender is refunded and the status becomes `FLAGGED`.

### Payment Service

Base path: `/api/v1/payments` ([`PaymentController.java`](./paymentService/src/main/java/com/banking/paymentService/controller/PaymentController.java))

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/v1/payments/create-order` | Create an SSLCommerz checkout session |
| `POST` | `/api/v1/payments/webhook` | SSLCommerz IPN callback |
| `GET`, `POST` | `/api/v1/payments/success` | Success redirect; processes the payload and redirects to the frontend |
| `GET`, `POST` | `/api/v1/payments/fail` | Failure redirect |
| `GET`, `POST` | `/api/v1/payments/cancel` | Cancellation redirect |

**Create a payment order**

```bash
curl -X POST http://localhost:8080/api/v1/payments/create-order \
  -H "Content-Type: application/json" \
  -d '{
    "accountNumber": "000123456789",
    "amount": 500.00,
    "description": "Top-up"
  }'
```

`201 Created` (example values; `gatewayUrl` comes from SSLCommerz):

```json
{
  "paymentId": "c3d4e5f6-a7b8-4c9d-0e1f-2a3b4c5d6e7f",
  "sslcommerzTranId": "9a8b7c6d-5e4f-3a2b-1c0d-9e8f7a6b5c4d",
  "amount": 500.00,
  "currency": "BDT",
  "status": "CREATED",
  "gatewayUrl": "https://sandbox.sslcommerz.com/Ecommerce/checkout/..."
}
```

The service uses the SSLCommerz sandbox endpoints:
- session creation: `https://sandbox.sslcommerz.com/gwprocess/v4/api.php`
- validation: `https://sandbox.sslcommerz.com/validator/api/validationserverAPI.php`

Callback URLs are hardcoded to `http://localhost:8080/api/v1/payments/{success,fail,cancel,webhook}`.

**Webhook**

SSLCommerz posts form parameters. The code reads `status`, `tran_id`, `val_id`, and `error`:

```bash
curl -X POST http://localhost:8080/api/v1/payments/webhook \
  -d "status=VALID&tran_id=<sslcommerz-tran-id>&val_id=<validation-id>"
```

A `VALID`/`VALIDATED` status triggers re-validation with SSLCommerz and then a `payment.completed` event. `FAILED`/`CANCELLED` publishes `payment.failed`.

### Error Handling

There is no global exception handler. Service methods throw `RuntimeException`, which Spring Boot renders as a `500 Internal Server Error` with its default error body. Validation failures on `@Valid` request bodies return `400 Bad Request`.

---

## Database Design

Hibernate generates the schema (`ddl-auto: update`) from the JPA entities. Three MySQL databases are created automatically on first connection.

```mermaid
erDiagram
    ACCOUNTS {
        string id PK
        string account_number UK
        string account_holder_name
        string email
        string phone
        string account_type
        string status
        decimal balance
        decimal daily_transaction_limit
        datetime created_at
        datetime updated_at
    }
    TRANSACTIONS {
        string id PK
        string sender_account_number
        string receiver_account_number
        decimal amount
        string type
        string status
        string description
        string failure_reason
        string reference_number
        datetime created_at
        datetime completed_at
    }
    PAYMENTS {
        string id PK
        string sslcommerz_tran_id
        string sslcommerz_val_id
        string account_number
        decimal amount
        string currency
        string status
        string description
        string failure_reason
        datetime created_at
        datetime up_dated_at
    }
```

The three entities are independent; there are no JPA relationships or foreign keys between them.

### `account_db.accounts`

Source: [`Account.java`](./accountService/src/main/java/com/banking/accountService/entity/Account.java)

| Field | Type | Constraints |
|---|---|---|
| `id` | `String` (UUID) | Primary key, generated |
| `accountNumber` | `String` | Not null, unique |
| `accountHolderName` | `String` | Not null |
| `email` | `String` | Not null |
| `phone` | `String` | Not null |
| `accountType` | `AccountType` enum | Not null, stored as string |
| `status` | `AccountStatus` enum | Not null, stored as string |
| `balance` | `BigDecimal` | Not null, precision 15, scale 2 |
| `dailyTransactionLimit` | `BigDecimal` | Not null, precision 15, scale 2 |
| `createdAt` | `LocalDateTime` | `@CreationTimestamp` |
| `updatedAt` | `LocalDateTime` | `@UpdateTimestamp` |

### `transaction_db.Transactions`

Source: [`Transaction.java`](./transactionService/src/main/java/com/banking/transactionService/entity/Transaction.java)

| Field | Type | Constraints |
|---|---|---|
| `id` | `String` (UUID) | Primary key, generated |
| `senderAccountNumber` | `String` | Not null |
| `receiverAccountNumber` | `String` | Not null |
| `amount` | `BigDecimal` | Not null, precision 15, scale 2 |
| `type` | `TransactionType` enum | Not null |
| `status` | `TransactionStatus` enum | Not null |
| `description` | `String` | - |
| `failureReason` | `String` | - |
| `referenceNumber` | `String` | - |
| `createdAt` | `LocalDateTime` | `@CreationTimestamp` |
| `completedAt` | `LocalDateTime` | - |

`TransactionStatus`: `PENDING`, `PROCESSING`, `PENDING_VERIFICATION`, `COMPLETED`, `FAILED`, `FLAGGED`.

### `payment_db.payments`

Source: [`Payment.java`](./paymentService/src/main/java/com/banking/paymentService/entity/Payment.java)

| Field | Type | Constraints |
|---|---|---|
| `id` | `String` (UUID) | Primary key, generated |
| `sslcommerzTranId` | `String` | - |
| `sslcommerzValId` | `String` | - |
| `accountNumber` | `String` | Not null |
| `amount` | `BigDecimal` | Not null, precision 15, scale 2 |
| `currency` | `String` | - |
| `status` | `PaymentStatus` enum | Stored as string |
| `description` | `String` | - |
| `failureReason` | `String` | - |
| `createdAt` | `LocalDateTime` | `@CreationTimestamp` |
| `upDatedAt` | `LocalDateTime` | `@UpdateTimestamp` |

`PaymentStatus`: `CREATED`, `PENDING`, `COMPLETED`, `FAILED`, `REFUNDED`.

### Redis Keys

| Key pattern | Written by | TTL | Purpose |
|---|---|---|---|
| `fraud:velocity{accountNumber}` | fraud service | 60 seconds | Transaction counter per velocity window |
| `fraud:avg_amount{accountNumber}` | fraud service | none | Rolling two-point average amount |
| `verification:otp{transactionId}` | transaction service | 5 minutes | OTP for step-up verification |
| Gateway rate-limit keys | apiGateway | Managed by Spring Cloud Gateway | Request rate limiting |

> The key prefixes are concatenated without a separator in the source (for example `fraud:velocity` + account number). This is documented as implemented, not as an ideal convention.

---

## How the Components Communicate

### Event Flow (Kafka)

| Topic | Producer | Consumer(s) | Payload |
|---|---|---|---|
| `transaction.initiated` | transaction | fraud | `TransactionInitiatedEvent` |
| `verification.required` | fraud | transaction | `{ transactionId, accountNumber, amount, reason }` |
| `fraud.check.clean` | fraud | transaction | `{ transactionId, isFraud, reason }` |
| `transaction.otp.generated` | transaction | notification | `{ transactionId, accountNumber, reason, otp, amount }` |
| `transaction.completed` | transaction | account, notification | `TransactionCompletedEvent` |
| `fraud.detected` | transaction | account, notification | `{ transactionId, accountNumber, reason }` |
| `transaction.refunded` | transaction | notification | `{ transactionId, senderAccountNumber, amount, reason }` |
| `payment.completed` | payment | notification | `{ paymentId, accountNumber, amount, sslcommerzTranId, currency, sslcommerzValId }` |
| `payment.failed` | payment | notification | `{ paymentId, accountNumber, amount, sslcommerzTranId, currency, reason }` |

Topics are auto-created by Kafka (`KAFKA_AUTO_CREATE_TOPICS_ENABLE: "true"`); there are no `NewTopic` beans.

### Synchronous Calls (OpenFeign)

| Caller | Target | Endpoint | Used for |
|---|---|---|---|
| `transactionService` | `accountService` | `PUT /api/v1/accounts/{n}/deduct?amount=` | Initial debit |
| `transactionService` | `accountService` | `PUT /api/v1/accounts/{n}/credit?amount=` | Compensation / refund |
| `fraudDetectionService` | `accountService` | `GET /api/v1/accounts/{n}/balance` | Balance-ratio check |

### Happy Path

1. Client calls `POST /api/v1/transactions/transfer`.
2. Transaction service debits the sender through Feign.
3. It saves the transaction as `PROCESSING` and publishes `transaction.initiated`.
4. Fraud service evaluates velocity, amount, and balance rules.
5. If clean, it publishes `fraud.check.clean`.
6. Transaction service marks the transaction `COMPLETED` and publishes `transaction.completed`.
7. Account service credits the receiver; notification service sends debit/credit alerts.

### Suspicious Path and Compensation

1. Fraud service publishes `verification.required`.
2. Transaction service generates a 6-digit OTP, stores it in Redis for 5 minutes, sets the status to `PENDING_VERIFICATION`, and publishes `transaction.otp.generated`.
3. Notification service renders the OTP alert.
4. The client calls `POST /{transactionId}/verify?otp=...`.
5. On success, the transaction completes.
6. On a wrong OTP, transaction service publishes `fraud.detected` (account service blocks the account), refunds the sender through Feign, marks the transaction `FLAGGED`, and publishes `transaction.refunded`.
7. On an expired OTP, it refunds the sender and marks the transaction `FLAGGED`.

### Gateway

The API Gateway is the single entry point on port 8080. It proxies `/api/v1/accounts/**`, `/api/v1/transactions/**`, and `/api/v1/payments/**`, applies global CORS, de-duplicates CORS response headers, and rate-limits each route by client IP through Redis.

---

## Testing

Each service has one generated test class (`*ApplicationTests`) containing a single `contextLoads()` test annotated with `@SpringBootTest`.

```bash
cd accountService
mvn test
```

Repeat in each service directory. Because these tests boot the full Spring context, the matching infrastructure must be reachable:

| Service test | Needs |
|---|---|
| `accountService` | MySQL |
| `transactionService` | MySQL, Redis, Kafka |
| `fraudDetectionService` | Redis, Kafka |
| `paymentService` | MySQL |
| `notificationService` | Kafka |
| `apiGateway` | Redis |

No unit tests, integration tests, or end-to-end tests currently exist beyond context loading. No CI workflow is configured.

---

## Diagrams

No screenshots are included in the repository. The architecture and entity diagrams above are generated with Mermaid from the project structure.

### Transfer Lifecycle

```mermaid
sequenceDiagram
    autonumber
    participant C as Client
    participant T as transactionService
    participant A as accountService
    participant K as Kafka
    participant F as fraudDetectionService
    participant N as notificationService

    C->>T: POST /api/v1/transactions/transfer
    T->>A: Feign PUT /accounts/{sender}/deduct
    A-->>T: 200 OK
    T->>T: Save transaction as PROCESSING
    T->>K: Publish transaction.initiated
    K->>F: transaction.initiated
    F->>A: Feign GET /accounts/{sender}/balance
    A-->>F: balance

    alt Transaction is clean
        F->>K: Publish fraud.check.clean
        K->>T: fraud.check.clean
        T->>T: Mark COMPLETED
        T->>K: Publish transaction.completed
        K->>A: transaction.completed (credit receiver)
        K->>N: transaction.completed (alerts)
    else Transaction is suspicious
        F->>K: Publish verification.required
        K->>T: verification.required
        T->>T: Generate OTP, store in Redis (5 min)
        T->>K: Publish transaction.otp.generated
        K->>N: OTP alert
        C->>T: POST /{id}/verify?otp=
        alt OTP valid
            T->>K: Publish transaction.completed
        else OTP wrong
            T->>K: Publish fraud.detected (block account)
            T->>A: Feign PUT /accounts/{sender}/credit (refund)
            T->>K: Publish transaction.refunded
        else OTP expired
            T->>A: Feign PUT /accounts/{sender}/credit (refund)
            T->>K: Publish transaction.refunded
        end
    end
```

---

## Known Limitations and Open Questions

The following are observable in the current source and are listed for accuracy rather than as a verdict on the project:

| Area | Observation | Status |
|---|---|---|
| SSLCommerz credentials | `sslcommerz.store-id` and `sslcommerz.store-password` are empty | Payment setup needs credentials; source **requires confirmation** |
| Notifications | `sendAlert()` only logs; `spring-boot-starter-mail` is present but no `JavaMailSender` is used or configured | Email/SMS delivery **requires confirmation** |
| Payment crediting | `payment.completed` is consumed only by `notificationService`; no service credits the depositing account | Intent **requires confirmation** |
| Transaction routing | `GET /{transactionId}` and `GET /{accountNumber}` share the same path pattern in one controller | Intended disambiguation **requires confirmation** |
| Fraud consumer errors | [`FraudDetectionEventConsumer.java`](./fraudDetectionService/src/main/java/com/example/fraud_detection_service/service/FraudDetectionEventConsumer.java) catches exceptions in an empty block | Failures are not logged or recovered |
| Authentication | No Spring Security, JWT, or OAuth2 anywhere; balance-mutating endpoints are open | Not implemented |
| OTP generation | Uses `Math.random()` | Not cryptographically secure |
| Balance updates | No `@Transactional` or optimistic/pessimistic locking on debit/credit | Concurrent requests may race |
| Maven wrapper | `.mvn/wrapper/maven-wrapper.properties` exists only in `fraudDetectionService` | Other wrappers cannot run as committed |
| Containerization | No Dockerfiles for the six backend services; Compose only runs infrastructure and the frontend | Deployment target **requires confirmation** |
| License | No `LICENSE` file | Ownership terms **require confirmation** |

---

## Future Improvements

The following changes would address gaps visible in the current implementation:

- Add authentication and authorization at the API Gateway (for example JWT or OAuth2) and protect internal service endpoints.
- Send real notifications through a configured mail or SMS provider, or formally document log-only behavior.
- Credit the depositing account when `payment.completed` is consumed.
- Add error handling, dead-letter topics, and recovery events for Kafka consumers, especially the fraud consumer.
- Replace `Math.random()` OTP generation with `SecureRandom`.
- Add `@Transactional` and locking around account balance mutations.
- Make Redis read-modify-write operations atomic (for example, Lua scripts) for the fraud moving average.
- Externalize configuration and secrets with Spring profiles or environment variables instead of hardcoded localhost credentials.
- Add unit, integration, and end-to-end tests, plus a CI pipeline.
- Add Dockerfiles and a full Compose definition for the backend services.
- Disambiguate the transaction lookup and history endpoints.

---

## License

No license file is present in this repository. The project is publicly hosted at <https://github.com/ParthoProbal/Digital-Banking-System>. Licensing terms **require confirmation** from the repository owner.
