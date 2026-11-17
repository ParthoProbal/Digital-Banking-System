# Codebase Structure

**Analysis Date:** 2026-11-18

## Directory Layout

```
Digital-Banking-System/
├── .gitignore                          # Git ignore rules for Maven target, logs, etc.
├── docker-compose.yml                  # Local infrastructure (MySQL, Redis, Zookeeper, Kafka)
├── accountService/                     # Core banking account management microservice (Port 8081)
│   ├── pom.xml                         # Maven dependencies and build configuration
│   ├── mvnw / mvnw.cmd                 # Maven wrapper executable scripts
│   └── src/
│       ├── main/
│       │   ├── java/com/banking/accountService/
│       │   │   ├── controller/         # AccountController.java (REST API)
│       │   │   ├── dto/                # CreateAccountRequest.java, AccountResponse.java
│       │   │   ├── entity/             # Account.java, AccountStatus.java, AccountType.java
│       │   │   ├── repository/         # AccountRepository.java (Spring Data JPA)
│       │   │   ├── service/            # AccountService.java, AccountEventConsumer.java
│       │   │   └── AccountServiceApplication.java
│       │   └── resources/
│       │       └── application.yaml    # Database, Kafka, server port config
│       └── test/java/com/banking/accountService/
│           └── AccountServiceApplicationTests.java
├── apiGateway/                         # Spring Cloud Gateway routing service (Port 8080)
│   ├── pom.xml
│   ├── mvnw / mvnw.cmd
│   └── src/
│       ├── main/
│       │   ├── java/com/banking/apiGateway/
│       │   │   └── ApiGatewayApplication.java
│       │   └── resources/
│       │       └── application.yaml
│       └── test/java/com/banking/apiGateway/
│           └── ApiGatewayApplicationTests.java
├── fraudDetectionService/              # Real-time fraud detection engine (Port 8084)
│   ├── pom.xml
│   ├── mvnw / mvnw.cmd
│   └── src/
│       ├── main/
│       │   ├── java/com/example/fraud_detection_service/
│       │   │   ├── client/             # AccountServiceClient.java (OpenFeign)
│       │   │   ├── model/              # FraudCheckResult.java
│       │   │   ├── service/            # FraudDetectionService.java, FraudDetectionEventConsumer.java
│       │   │   └── FraudDetectionServiceApplication.java
│       │   └── resources/
│       │       └── application.yaml    # Kafka, Redis, Fraud rule thresholds
│       └── test/java/com/example/fraud_detection_service/
│           └── FraudDetectionServiceApplicationTests.java
├── notificationService/                # Alert and OTP notification microservice (Port 8080)
│   ├── pom.xml
│   ├── mvnw / mvnw.cmd
│   └── src/
│       ├── main/
│       │   ├── java/com/banking/notificationService/
│       │   │   ├── service/            # NotificationService.java (Kafka listener for OTP)
│       │   │   └── NotificationServiceApplication.java
│       │   └── resources/
│       │       └── application.yaml
│       └── test/java/com/banking/notificationService/
│           └── NotificationServiceApplicationTests.java
├── paymentService/                     # Payment gateway integration microservice (Port 8080)
│   ├── pom.xml
│   ├── mvnw / mvnw.cmd
│   └── src/
│       ├── main/
│       │   ├── java/com/banking/paymentService/
│       │   │   ├── entity/             # Payment.java, PaymentStatus.java
│       │   │   └── PaymentServiceApplication.java
│       │   └── resources/
│       │       └── application.yaml
│       └── test/java/com/banking/paymentService/
│           └── PaymentServiceApplicationTests.java
├── transactionService/                 # Transaction ledger and Saga orchestrator (Port 8082)
│   ├── pom.xml
│   ├── mvnw / mvnw.cmd
│   └── src/
│       ├── main/
│       │   ├── java/com/banking/transactionService/
│       │   │   ├── client/             # AccountServiceClient.java (OpenFeign)
│       │   │   ├── config/             # RedisConfig.java
│       │   │   ├── controller/         # TransactionController.java (REST API)
│       │   │   ├── dto/                # TransferRequest.java, TransactionResponse.java
│       │   │   ├── entity/             # Transaction.java, TransactionStatus.java, TransactionType.java
│       │   │   ├── event/              # TransactionInitiatedEvent.java, TransactionCompletedEvent.java
│       │   │   ├── repository/         # TransactionRepository.java (Spring Data JPA)
│       │   │   ├── service/            # TransactionService.java, TransactionEventConsumer.java
│       │   │   └── TransactionServiceApplication.java
│       │   └── resources/
│       │       └── application.yaml    # Database, Kafka, Redis, Feign target config
│       └── test/java/com/banking/transactionService/
│           └── TransactionServiceApplicationTests.java
└── .planning/                          # GSD project planning and codebase intelligence
    └── codebase/                       # Generated codebase mapping documents
```

## Directory Purposes

**`accountService/`:**
- Purpose: Manages bank accounts, customer records, account creation, account locking/blocking, and account balance mutations (debits and credits).
- Key files:
  - `accountService/src/main/java/com/banking/accountService/controller/AccountController.java`
  - `accountService/src/main/java/com/banking/accountService/service/AccountService.java`
  - `accountService/src/main/java/com/banking/accountService/service/AccountEventConsumer.java`
  - `accountService/src/main/java/com/banking/accountService/entity/Account.java`

**`transactionService/`:**
- Purpose: Serves as the central transaction ledger and Saga orchestrator for fund transfers between accounts. Handles OTP generation, step-up verification, and compensation rollbacks.
- Key files:
  - `transactionService/src/main/java/com/banking/transactionService/controller/TransactionController.java`
  - `transactionService/src/main/java/com/banking/transactionService/service/TransactionService.java`
  - `transactionService/src/main/java/com/banking/transactionService/service/TransactionEventConsumer.java`
  - `transactionService/src/main/java/com/banking/transactionService/client/AccountServiceClient.java`

**`fraudDetectionService/`:**
- Purpose: Inspects transactions in real-time by consuming `transaction.initiated` events, querying account balance, running algorithmic checks against Redis, and emitting decision events (`fraud.check.clean` or `verification.required`).
- Key files:
  - `fraudDetectionService/src/main/java/com/example/fraud_detection_service/service/FraudDetectionService.java`
  - `fraudDetectionService/src/main/java/com/example/fraud_detection_service/service/FraudDetectionEventConsumer.java`
  - `fraudDetectionService/src/main/java/com/example/fraud_detection_service/client/AccountServiceClient.java`

**`notificationService/`:**
- Purpose: Receives OTP generated events and dispatches notifications (SMS / Email) to customers.
- Key files:
  - `notificationService/src/main/java/com/banking/notificationService/service/NotificationService.java`

**`paymentService/`:**
- Purpose: Domain entity models and future endpoints for third-party payment gateways (e.g., SSLCommerz).
- Key files:
  - `paymentService/src/main/java/com/banking/paymentService/entity/Payment.java`
  - `paymentService/src/main/java/com/banking/paymentService/entity/PaymentStatus.java`

**`apiGateway/`:**
- Purpose: Front gateway for external clients to access the internal microservices without directly communicating with individual service ports.
- Key files:
  - `apiGateway/src/main/java/com/banking/apiGateway/ApiGatewayApplication.java`

## Key File Locations

**Infrastructure & Orchestration:**
- `docker-compose.yml`: Defines MySQL 8.0, Redis, Zookeeper, and Kafka containers.

**Application Entry Points:**
- `accountService/src/main/java/com/banking/accountService/AccountServiceApplication.java`
- `transactionService/src/main/java/com/banking/transactionService/TransactionServiceApplication.java`
- `fraudDetectionService/src/main/java/com/example/fraud_detection_service/FraudDetectionServiceApplication.java`
- `notificationService/src/main/java/com/banking/notificationService/NotificationServiceApplication.java`
- `paymentService/src/main/java/com/banking/paymentService/PaymentServiceApplication.java`
- `apiGateway/src/main/java/com/banking/apiGateway/ApiGatewayApplication.java`

**Configuration:**
- `accountService/src/main/resources/application.yaml` (Port 8081, `account_db`)
- `transactionService/src/main/resources/application.yaml` (Port 8082, `transaction_db`)
- `fraudDetectionService/src/main/resources/application.yaml` (Port 8084, fraud rules)
- `notificationService/src/main/resources/application.yaml`
- `paymentService/src/main/resources/application.yaml`
- `apiGateway/src/main/resources/application.yaml`

## Naming Conventions

**Package Names:**
- Core banking services: `com.banking.<serviceName>` (e.g., `com.banking.accountService`, `com.banking.transactionService`)
- Exception / Anomaly: `fraudDetectionService` uses `com.example.fraud_detection_service` (snake_case in package name, inconsistent with other services).

**Classes & Interfaces:**
- Controller classes: `*Controller.java` (e.g., `AccountController`, `TransactionController`)
- Service classes: `*Service.java` (e.g., `AccountService`, `TransactionService`, `FraudDetectionService`)
- Event Consumer classes: `*EventConsumer.java` (e.g., `AccountEventConsumer`, `TransactionEventConsumer`, `FraudDetectionEventConsumer`)
- Feign Client interfaces: `*Client.java` (e.g., `AccountServiceClient`)
- Repository interfaces: `*Repository.java` (e.g., `AccountRepository`, `TransactionRepository`)
- DTO classes: `*Request.java` and `*Response.java` (e.g., `CreateAccountRequest`, `TransferRequest`, `AccountResponse`, `TransactionResponse`)
- Event classes: `*Event.java` (e.g., `TransactionInitiatedEvent`, `TransactionCompletedEvent`)
- Enums: Represent status or classification types (e.g., `AccountStatus`, `AccountType`, `TransactionStatus`, `TransactionType`, `PaymentStatus`)

**Files & Directories:**
- Standard Maven directory layout (`src/main/java`, `src/main/resources`, `src/test/java`).
- Service directories use lowerCamelCase (`accountService`, `apiGateway`, `fraudDetectionService`, `notificationService`, `paymentService`, `transactionService`).

---

*Structure analysis: 2026-11-18*
*Update after directory structure changes*
