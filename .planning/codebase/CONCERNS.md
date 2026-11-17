# Codebase Concerns

**Analysis Date:** 2026-11-18

## Tech Debt

**Missing `@EnableFeignClients` Annotations:**
- Issue: Neither `TransactionServiceApplication.java` (`transactionService/src/main/java/com/banking/transactionService/TransactionServiceApplication.java`) nor `FraudDetectionServiceApplication.java` (`fraudDetectionService/src/main/java/com/example/fraud_detection_service/FraudDetectionServiceApplication.java`) declares `@EnableFeignClients`.
- Why: Omission during initial microservice setup.
- Impact: Spring Cloud OpenFeign does not register `AccountServiceClient` beans. At runtime or during integration testing, application contexts will fail to boot with `NoSuchBeanDefinitionException`.
- Fix approach: Add `@EnableFeignClients` to both application entry points.

**Inconsistent Package Naming:**
- Issue: `fraudDetectionService` uses `com.example.fraud_detection_service` (snake_case in package hierarchy) while all other services use `com.banking.<serviceName>` (`com.banking.accountService`, `com.banking.transactionService`, etc.).
- Why: Scaffolded from a separate Spring Initializr template without namespace alignment.
- Impact: Inconsistent code standards across the monorepo; makes shared library extraction or multi-module parent restructuring cumbersome.
- Fix approach: Refactor package to `com.banking.fraudDetectionService`.

**Empty Configuration & Stubbed Services:**
- Issue:
  - `transactionService/src/main/java/com/banking/transactionService/config/RedisConfig.java` is an empty class declaration without `@Configuration`.
  - `apiGateway/src/main/resources/application.yaml` has no routes, predicate definitions, or port configurations.
  - `paymentService` has only `Payment.java` and `PaymentStatus.java` entities without database connection, repository, service, or controller.
  - `notificationService` has a non-functional alert method and no mail server configuration.
- Why: Early-stage development where skeleton services were created ahead of implementation.
- Impact: Half of the microservices in the repo cannot run meaningfully or route requests.
- Fix approach: Implement Gateway route definitions, finish `paymentService` CRUD/gateway flow, and complete `notificationService`.

## Known Bugs & Logic Flaws

**Critical: Silent Error Swallowing in `FraudDetectionEventConsumer`:**
- Location: `fraudDetectionService/src/main/java/com/example/fraud_detection_service/service/FraudDetectionEventConsumer.java`
- Symptoms: When an error occurs during fraud evaluation (e.g., Feign connection failure, null balance, Redis timeout), the consumer catches `Exception e` and executes an empty catch block.
- Impact: Neither `fraud.check.clean` nor `verification.required` is emitted. The initiating transaction remains permanently stuck in `PROCESSING` status in `transactionService` with no customer feedback or timeout recovery.
- Fix approach: Log the error, handle dead-letter queues (DLQ), and emit an error/compensation event to `transactionService`.

**Critical: Runtime Formatting Exception in `NotificationService`:**
- Location: `notificationService/src/main/java/com/banking/notificationService/service/NotificationService.java`
- Code:
  ```java
  sendAlert(
      accountNumber,
      "TRANSACTION VERIFICATION REQUIRED",
      String.format(
          """
          Suspicious Activity detected on your Account.
          Reason: %s
          A Transaction of %s is pending Verification.
          Your OTP is: %s, valid for 5 minutes.
          If this wasn't you - Ignore this message.
          """
      )
  );
  ```
- Trigger: Consuming any `transaction.otp.generated` event.
- Root cause: `String.format` specifies three `%s` placeholders but supplies zero arguments.
- Impact: Throws `java.util.MissingFormatArgumentException: Format specifier '%s'` on every event consumption.
- Fix approach: Pass `reason`, `amount`, `otp` as parameters to `String.format(...)`.

**Logic Flaw: SAGA Balance Timing in Fraud Detection Check:**
- Location: `fraudDetectionService/src/main/java/com/example/fraud_detection_service/service/FraudDetectionService.java`
- Problem: In `TransactionService.java` (Saga Step 1), the transfer amount is deducted from the sender's balance in `accountService` *before* publishing `transaction.initiated`. When `fraudDetectionService` executes:
  ```java
  BigDecimal senderBalance = accountServiceClient.getBalance(accountNumber);
  ```
  it inspects the post-deduction remaining balance rather than the pre-transaction balance.
- Flaws:
  1. If an account has $1,000 and transfers $900, remaining balance is $100. The check tests `$900 > 0.90 * $100 ($90)` instead of comparing against the original $1,000.
  2. If a customer or attacker drains 100% of an account ($1,000 of $1,000), the remaining balance is `$0.00`. The check `if (senderBalance.compareTo(BigDecimal.ZERO) > 0)` returns `false`, allowing a total account drain to bypass the balance check completely!
- Fix approach: Either include pre-transaction balance in the `TransactionInitiatedEvent` payload, or calculate pre-balance as `currentBalance + amount`.

**Kafka Consumer Group ID Collision:**
- Location: `accountService/src/main/resources/application.yaml`, `transactionService/src/main/resources/application.yaml`, and `fraudDetectionService/src/main/resources/application.yaml`
- Issue: All three services define:
  ```yaml
  spring.kafka.consumer.group-id: account-service-group
  ```
- Impact: If multiple services listen to overlapping topics or if topic subscriptions broaden, Kafka will treat the distinct microservices as instances of the *same* consumer group, causing partition rebalancing conflicts and message starvation.
- Fix approach: Configure distinct group IDs in each service's configuration (`account-service-group`, `transaction-service-group`, `fraud-service-group`).

**Database Password Mismatch:**
- Location: `accountService/src/main/resources/application.yaml` & `transactionService/src/main/resources/application.yaml` vs `docker-compose.yml`
- Issue: `docker-compose.yml` specifies `MYSQL_ROOT_PASSWORD: root`, whereas `application.yaml` specifies `password: ` (blank).
- Impact: Services fail to connect to the Docker MySQL container out-of-the-box unless passwords are synchronized or environment variables are provided.

## Security Considerations

**Unprotected Financial Endpoints (Missing Authentication/Authorization):**
- Risk: There is no security layer (Spring Security / OAuth2 / JWT). Endpoints such as `PUT /api/v1/accounts/{accountNumber}/deduct` and `PUT /api/v1/accounts/{accountNumber}/credit` are exposed directly over HTTP. Anyone with network access can directly manipulate balances.
- Current mitigation: None.
- Recommendations:
  - Isolate internal microservices within a private network or VPC.
  - Route all ingress traffic through `apiGateway` with JWT verification.
  - Implement mutual TLS (mTLS) or shared service-to-service HMAC authentication for Feign client RPC calls.

**Cryptographically Insecure OTP Generation:**
- Location: `transactionService/src/main/java/com/banking/transactionService/service/TransactionEventConsumer.java`
- Code:
  ```java
  String otp = String.format("%06d", (int) (Math.random() * 900000) + 100000);
  ```
- Risk: `Math.random()` uses `java.util.Random` internally, which is pseudo-random and vulnerable to seed prediction. An attacker observing OTP timing can predict future OTP values.
- Current mitigation: None.
- Recommendations: Replace `Math.random()` with `java.security.SecureRandom`.

**Missing Redis Key Delimiters:**
- Location: `TransactionService.java`, `TransactionEventConsumer.java`, `FraudDetectionService.java`
- Code: `"verification:otp" + transactionId`, `"fraud:velocity" + accountNumber`
- Risk: Missing colon separator between prefix and dynamic identifier leads to keys like `verification:otp123` and `fraud:velocity999` rather than canonical Redis hierarchy `verification:otp:123` and `fraud:velocity:999`.

**Lack of Concurrency Control & Database Transactions:**
- Location: `AccountService.java` (`deductBalance`, `creditBalance`)
- Risk: Missing `@Transactional` and optimistic/pessimistic locking (`@Version` or `SELECT ... FOR UPDATE`). Concurrent withdrawal or transfer requests can interleave between balance check and balance mutation, resulting in negative balances and race conditions.
- Recommendations: Add `@Transactional` to `deductBalance` and `creditBalance` in `AccountService`, and implement pessimistic locking (`@Lock(LockModeType.PESSIMISTIC_WRITE)`) on account queries during balance mutations.

## Performance Bottlenecks

**Synchronous HTTP RPC in Asynchronous Saga Entry:**
- Location: `transactionService/src/main/java/com/banking/transactionService/service/TransactionService.java` (`transfer`)
- Problem: The initial transfer initiation synchronously blocks waiting for `accountServiceClient.deductBalance(...)`. If `accountService` experiences latency or downtime, the transaction transfer request hangs.
- Recommendations: Implement resilience patterns using Resilience4j (circuit breaker, retry, timeout fallbacks).

**Redis Moving Average Concurrency:**
- Location: `fraudDetectionService/src/main/java/com/example/fraud_detection_service/service/FraudDetectionService.java` (`isAmountSuspicious`)
- Problem: Reading `avgStr` from Redis, computing a new rolling average in Java, and writing it back is a non-atomic read-modify-write pattern. Rapid concurrent transactions for the same account will overwrite and corrupt the rolling average.
- Recommendations: Use a Redis Lua script or sorted set data structure to maintain transaction histories atomically.

---

*Concerns analysis: 2026-11-18*
*Update after codebase audit and changes*
