# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Repository layout

Six independent Spring Boot 4 / Java 17 Maven projects (no parent POM), plus a static frontend and infra definitions:

- `accountService` (8081), `transactionService` (8082), `paymentService` (8083), `fraudDetectionService` (8084), `notificationService` (8085), `apiGateway` (8080)
- `frontend/`: plain HTML/JS (ES modules), served on 5500. Calls only the gateway at `http://localhost:8080` (`frontend/js/config.js`).
- `docker-compose.yml`: infra only (MySQL, Redis, Kafka, Zookeeper, phpMyAdmin) plus the frontend.
- `docker-compose-full.yml`: infra plus all services, run from prebuilt `parthoprobal/*:v0.1.0-alpha.1` images.
- `k8s/` and `launch_in_k8s.sh`: kind-based Kubernetes setup. Work in progress on the `Launch-in-Kubernetes` branch; `k8s/deployments/` is empty.
- `.planning/codebase/*.md`: generated analysis from 2026-11-18. Partly stale. For example, `CONCERNS.md` says the gateway has no routes, but `apiGateway/src/main/resources/application.yaml` defines them. Verify against the code before trusting it.

## Commands

Each service is built on its own. Run Maven from inside the service directory or with `-f <service>/pom.xml`.

```bash
# Infrastructure (MySQL 3306, Redis 6379, Kafka 9092, phpMyAdmin 9090)
docker compose up -d

# Build one service (skip tests if infra is not running)
mvn -f accountService/pom.xml clean package
mvn -f accountService/pom.xml clean package -DskipTests

# Run one service (start in this order: account, fraud, transaction, payment, notification, gateway)
cd accountService && mvn spring-boot:run

# Tests: each service has only a @SpringBootTest contextLoads test.
# Requires MySQL, Redis and Kafka running locally.
mvn -f transactionService/pom.xml test
mvn -f transactionService/pom.xml test -Dtest=TransactionServiceApplicationTests
```

- The `mvnw` wrapper scripts are committed without the executable bit. Use `sh mvnw ...`, or use `mvn` directly.
- Frontend without Docker: `cd frontend && python -m http.server 5500`.
- Kubernetes: `./launch_in_k8s.sh` creates the kind cluster, the `banking` namespace, the `banking-secrets` secret from `k8s/.env`, then applies the manifests and port-forwards `fdp-ms-service` to 5500 and 9090.
- Health: `http://localhost:<port>/actuator/health`.

## Configuration

- Each service's `src/main/resources/application.yaml` holds local defaults that point at `localhost` (MySQL `root`/`root`, Kafka `localhost:9092`, Redis `localhost:6379`, `account.service.url=http://localhost:8081`).
- Containers and k8s do not use separate config files. They override these values with Spring env vars, such as `SPRING_DATASOURCE_URL`, `SPRING_KAFKA_BOOTSTRAP_SERVERS`, `SPRING_DATA_REDIS_HOST`, `ACCOUNT_SERVICE_URL`, and `SSLCOMMERZ_STORE_ID`/`SSLCOMMERZ_STORE_PASSWORD`. The README's statement that services "do not read environment variables" is wrong for this reason.
- Credentials: `.env` (repo root, Compose) and `k8s/.env` hold SSLCommerz sandbox values. Do not copy their values into code, docs or commits.
- Kafka uses JSON values with `spring.json.use.type.headers=false`. Consumers deserialize into `Map` unless a typed event record is specified, so payload field names are the contract between services.

## Architecture: the transfer saga

The core flow crosses four services and is split between synchronous calls and Kafka choreography. Read `TransactionService`, `TransactionEventConsumer`, `FraudDetectionService`, and `AccountEventConsumer` together to follow it.

1. `POST /api/v1/transactions/transfer` (transactionService) calls `accountService` synchronously via OpenFeign to debit the sender. The transaction is saved as `PROCESSING`, then `transaction.initiated` is published.
2. `fraudDetectionService` consumes `transaction.initiated` (group `fraud-detection-group`). It runs three Redis-backed rules: velocity (more than 5 transactions per 60s), amount spike (more than 5x the rolling average), and balance ratio (more than 90% of balance, read through Feign). Each rule's threshold is set in its `application.yaml` under `fraud.*`.
   - Clean → publishes `fraud.check.clean`. transactionService then sets `COMPLETED` and publishes `transaction.completed`. accountService credits the receiver.
   - Suspicious → publishes `verification.required`. transactionService generates a 6-digit OTP in Redis (5 minute TTL), sets `PENDING_VERIFICATION`, and publishes `transaction.otp.generated`.
3. `POST /api/v1/transactions/{id}/verify?otp=` completes the flow:
   - Valid OTP → `COMPLETED`, `transaction.completed`.
   - Wrong OTP → publishes `fraud.detected` (accountService blocks the sender), then compensates.
   - Expired OTP (Redis key gone) → compensates.
   - Compensation refunds the sender through `PUT /accounts/{n}/credit`, sets `FLAGGED`, and publishes `transaction.refunded`.

Topics and consumers, for reference:

| Topic | Produced by | Consumed by |
|---|---|---|
| `transaction.initiated` | transactionService | fraudDetectionService |
| `verification.required` | fraudDetectionService | transactionService |
| `fraud.check.clean` | fraudDetectionService | transactionService |
| `transaction.otp.generated` | transactionService | notificationService |
| `transaction.completed` | transactionService | accountService, notificationService |
| `transaction.refunded` | transactionService | notificationService |
| `fraud.detected` | transactionService | accountService, notificationService |
| `payment.completed` / `payment.failed` | paymentService | notificationService |

Notes on the design:

- Services never share a database. Each owns one MySQL schema (`account_db`, `transaction_db`, `payment_db`), created automatically with `ddl-auto=update`.
- Redis holds the OTP keys and fraud counters. The gateway also uses it for rate limiting. Fraud rules read the sender's current balance through accountService, not from their own store.
- paymentService is separate from the saga. It creates SSLCommerz sessions and validates webhooks against the SSLCommerz validation API, then publishes its own events.
- apiGateway routes `/api/v1/accounts/**`, `/transactions/**`, and `/payments/**` to 8081/8082/8083, with per-route Redis token-bucket limits. It does not route to fraud or notification, which have no HTTP endpoints for clients.

## Known issues

- `FraudDetectionEventConsumer` wraps its handler in `catch (Exception e) {}`. A failed evaluation drops the event, and the transaction stays `PROCESSING` forever. Fix this before relying on the saga.
- `fraudDetectionService` uses package `com.example.fraud_detection_service`. All other services use `com.banking.*`. This is inconsistent but works; renaming it touches every class in that service.
- Only `contextLoads` tests exist. Business logic in the saga has no tests.
- `.planning/codebase/CONCERNS.md` lists some issues that are already fixed (the gateway routes, and the OTP alert format string). Treat it as historical.
