# External Integrations

**Analysis Date:** 2026-11-18

## APIs & External Services

**Payment Gateways:**
- **SSLCommerz (Planned):**
  - References: `paymentService/src/main/java/com/banking/paymentService/entity/Payment.java`
  - Entity fields: `sslcommerzTranId`, `sslcommerzValId`, `accountNumber`, `amount`, `currency`, `status`
  - Status: Schema prepared for gateway verification callbacks, but API client and controller endpoints are not yet implemented.

**Email / SMS Notification Services:**
- **JavaMailSender (Planned):**
  - References: `notificationService/pom.xml`, `notificationService/src/main/java/com/banking/notificationService/service/NotificationService.java`
  - Dependencies: `spring-boot-starter-mail`
  - Status: `sendAlert(...)` method currently stubbed with no outbound SMTP or SMS provider configured.

**Inter-Service Synchronous REST (Spring Cloud OpenFeign):**
- **Account Service Feign Clients:**
  - Client 1: `transactionService/src/main/java/com/banking/transactionService/client/AccountServiceClient.java`
    - Target: `accountService` at `${account.service.url}` (Default: `http://localhost:8081`)
    - Endpoints called:
      - `PUT /api/v1/accounts/{accountNumber}/deduct?amount={amount}` (Saga Step 1: Initial debit)
      - `PUT /api/v1/accounts/{accountNumber}/credit?amount={amount}` (Saga Compensation: Refund upon failed OTP or cancellation)
  - Client 2: `fraudDetectionService/src/main/java/com/example/fraud_detection_service/client/AccountServiceClient.java`
    - Target: `accountService` at `${account.service.url}` (Default: `http://localhost:8081`)
    - Endpoints called:
      - `GET /api/v1/accounts/{accountNumber}/balance` (Fraud pattern 3: Account balance ratio check)

## Data Storage

**Relational Databases (MySQL 8.0):**
- Managed in `docker-compose.yml` (`image: mysql:8.0`, port `3306`).
- **`account_db`:**
  - Used by: `accountService` (`accountService/src/main/resources/application.yaml`)
  - Connection: `jdbc:mysql://localhost:3306/account_db?createDatabaseIfNotExist=true`
  - Entities: `accounts` (`accountService/src/main/java/com/banking/accountService/entity/Account.java`)
  - ORM: Hibernate DDL auto-update (`ddl-auto: update`)
- **`transaction_db`:**
  - Used by: `transactionService` (`transactionService/src/main/resources/application.yaml`)
  - Connection: `jdbc:mysql://localhost:3306/transaction_db?createDatabaseIfNotExist=true`
  - Entities: `transactions` (`transactionService/src/main/java/com/banking/transactionService/entity/Transaction.java`)
  - ORM: Hibernate DDL auto-update (`ddl-auto: update`)
- **`payment_db` (Anticipated):**
  - Entity definition exists in `paymentService/src/main/java/com/banking/paymentService/entity/Payment.java`, but database URL is not yet declared in `paymentService/src/main/resources/application.yaml`.

**In-Memory Cache & Key-Value Stores (Redis):**
- Managed in `docker-compose.yml` (`image: redis:latest`, port `6379`).
- **Fraud Velocity & Historical Baselines:**
  - Used by: `fraudDetectionService/src/main/java/com/example/fraud_detection_service/service/FraudDetectionService.java`
  - Keys:
    - `fraud:velocity{accountNumber}` (String counter, expires in 60 seconds)
    - `fraud:avg_amount{accountNumber}` (String decimal value, rolling 2-point moving average)
- **One-Time Password (OTP) Cache:**
  - Used by: `transactionService/src/main/java/com/banking/transactionService/service/TransactionEventConsumer.java` & `TransactionService.java`
  - Keys:
    - `verification:otp{transactionId}` (String 6-digit OTP, expires in 5 minutes)

## Event Streaming & Message Brokers

**Apache Kafka (Confluent Platform 7.4.0):**
- Managed in `docker-compose.yml` (`image: confluentinc/cp-kafka:7.4.0` with Zookeeper on port `2181`).
- Port: `9092`
- Serialization: `StringSerializer` / `StringDeserializer` for keys; `JsonSerializer` / `JsonDeserializer` for payloads with `spring.json.trusted.packages: "*"`
- **Topics & Event Flow:**

| Topic Name | Producer Service | Consumer Service(s) | Payload Content | Purpose |
|---|---|---|---|---|
| `transaction.initiated` | `transactionService` | `fraudDetectionService` | `TransactionInitiatedEvent` (id, sender, receiver, amount, desc) | Triggers fraud evaluation pipeline |
| `verification.required` | `fraudDetectionService` | `transactionService` | `{transactionId, accountNumber, amount, reason}` | Signals fraud suspicion; triggers OTP generation |
| `fraud.check.clean` | `fraudDetectionService` | `transactionService` | `{transactionId, isFraud: false, reason: null}` | Signals clean transaction; allows auto-completion |
| `transaction.otp.generated` | `transactionService` | `notificationService` | `{transactionId, accountNumber, reason, otp, amount}` | Dispatches generated OTP for customer alerting |
| `transaction.completed` | `transactionService` | `accountService` | `TransactionCompletedEvent` (id, sender, receiver, amount, desc) | Saga Step: Credits receiver account |
| `fraud.detected` | `transactionService` | `accountService` | `{transactionId, accountNumber, reason}` | Saga Step: Permanently blocks fraudulent account |
| `transaction.refunded` | `transactionService` | *(None currently)* | `{transactionId, senderAccountNumber, amount, reason}` | Audit trail for compensated refunds |

## Authentication & Identity

**Current State:**
- Custom banking domain models (`Account.java`, `AccountStatus.ACTIVE | BLOCKED`, `AccountType.SAVINGS | CURRENT`).
- Transaction authorization uses step-up OTP verification (`verification:otp{transactionId}`).
- No OAuth2/OIDC, JWT, or Spring Security filter chains are currently configured across the services or API Gateway.

## Monitoring & Observability

**Spring Boot Actuator:**
- Dependencies: `spring-boot-starter-actuator` in all 6 services.
- Web exposure configuration in `application.yaml`:
  - `management.endpoints.web.exposure.include: health,info` (`accountService`, `transactionService`, `fraudDetectionService`)
- Metrics and distributed tracing (e.g., Micrometer, Zipkin, OpenTelemetry) are not yet integrated.

## CI/CD & Deployment

**Local Orchestration:**
- `docker-compose.yml` orchestrates backend storage and streaming services (`redis`, `mysql`, `zookeeper`, `kafka`) on a custom bridge network `banking-network`.
- Application microservices are currently compiled and launched via local Maven wrappers (`mvnw spring-boot:run`).

**Environment Configuration:**
- Active configurations are embedded in `application.yaml` files.
- Default settings assume localhost bindings (`localhost:3306`, `localhost:6379`, `localhost:9092`, `localhost:8081`).

---

*Integrations analysis: 2026-11-18*
*Update after infrastructure changes*
