# Coding Conventions

**Analysis Date:** 2026-11-18

## Naming Patterns

**Files & Classes:**
- Spring Boot Application entry points: `<ServiceName>Application.java` (e.g., `AccountServiceApplication.java`, `TransactionServiceApplication.java`).
- Controllers: `<Domain>Controller.java` (e.g., `AccountController.java`, `TransactionController.java`).
- Services: `<Domain>Service.java` (e.g., `AccountService.java`, `TransactionService.java`, `FraudDetectionService.java`).
- Consumers: `<Domain>EventConsumer.java` (e.g., `AccountEventConsumer.java`, `TransactionEventConsumer.java`, `FraudDetectionEventConsumer.java`).
- OpenFeign Clients: `<TargetService>Client.java` (e.g., `AccountServiceClient.java`).
- Repositories: `<Entity>Repository.java` (e.g., `AccountRepository.java`, `TransactionRepository.java`).
- DTOs: `<Action><Entity>Request.java` (e.g., `CreateAccountRequest.java`, `TransferRequest.java`) and `<Entity>Response.java` (e.g., `AccountResponse.java`, `TransactionResponse.java`).
- Events: `<Domain><Action>Event.java` (e.g., `TransactionInitiatedEvent.java`, `TransactionCompletedEvent.java`).
- Enums: PascalCase status and classification enums (e.g., `AccountStatus.java`, `AccountType.java`, `TransactionStatus.java`, `PaymentStatus.java`).

**Methods & Functions:**
- Spring Controller endpoints: Descriptive verbs matching actions (`createAccount`, `getAccount`, `getBalance`, `blockAccount`, `deductBalance`, `creditBalance`, `transfer`, `verifyOTP`).
- Service business logic: Descriptive camelCase verbs (`deductBalance`, `creditBalance`, `checkTransaction`, `isVelocityExceeded`, `compensateTransaction`).
- DTO Mapping: Helper method named `mapToResponse(Entity entity)` within the service class.

**Variables & Constants:**
- Variables and class fields: `camelCase` (e.g., `accountNumber`, `senderAccountNumber`, `receiverAccountNumber`, `amount`).
- Static final constants and Kafka topic names: `UPPER_SNAKE_CASE` (e.g., `TRANSACTION_INITIATED_TOPIC = "transaction.initiated"`, `VERIFICATION_REQUIRED_TOPIC = "verification.required"`). Note typo in codebase: `OTP_EXPITY_MINUTES` in `TransactionEventConsumer.java`.
- Cache key names: String concatenation format (e.g., `"verification:otp" + transactionId`, `"fraud:velocity" + accountNumber`).

**Package Naming:**
- Standard: `com.banking.<serviceName>` (used by `accountService`, `apiGateway`, `notificationService`, `paymentService`, `transactionService`).
- Divergence: `com.example.fraud_detection_service` in `fraudDetectionService`.

## Code Style & Formatting

**Dependency Injection:**
- Constructor injection using Lombok's `@RequiredArgsConstructor` on classes with `private final` dependencies:
  ```java
  @Service
  @Slf4j
  @RequiredArgsConstructor
  public class AccountService {
      private final AccountRepository accountRepository;
      // ...
  }
  ```
- No `@Autowired` annotations used on fields.

**Model & Entity Definitions:**
- Entities use Jakarta Persistence annotations with Lombok:
  ```java
  @Entity
  @Table(name = "accounts")
  @Data
  @NoArgsConstructor
  @AllArgsConstructor
  public class Account {
      @Id
      @GeneratedValue(strategy = GenerationType.UUID)
      private String id;
      // ...
  }
  ```
- Primary keys consistently use `UUID` strings (`GenerationType.UUID`).
- Financial amounts consistently use `java.math.BigDecimal` with database precision/scale:
  ```java
  @Column(nullable = false, precision = 15, scale = 2)
  private BigDecimal balance;
  ```
- Timestamps managed via Hibernate annotations `@CreationTimestamp` and `@UpdateTimestamp`.

**DTO & Input Validation:**
- Controllers apply `@Valid @RequestBody` to incoming DTO payloads.
- DTO fields decorated with Jakarta Bean Validation annotations:
  - `@NotBlank(message = "...")` for required textual inputs.
  - `@Email(message = "...")` for email addresses.
  - `@Positive(message = "...")` for monetary amounts.
  - `@NotNull(message = "...")` for enumerated or object references.

**DTO Mapping Pattern:**
- Manual imperative mapper methods defined inside the service class:
  ```java
  private AccountResponse mapToResponse(Account account) {
      AccountResponse response = new AccountResponse();
      response.setId(account.getId());
      response.setAccountNumber(account.getAccountNumber());
      // ...
      return response;
  }
  ```

**Logging:**
- Standardized on `@Slf4j` via Lombok.
- Parameterized log formatting using `{}` placeholders:
  ```java
  log.info("Deducting Balance {} from account {}", amount, accountNumber);
  log.error("Error Crediting Account: {}", e.getMessage());
  ```

## Error Handling Patterns

**Service Layer:**
- Business and validation failures throw generic `RuntimeException`:
  ```java
  Account account = accountRepository.findByAccountNumber(accountNumber)
          .orElseThrow(() -> new RuntimeException("Account Not Found"));
  ```
- Insufficient balance or inactive account checks throw:
  ```java
  if (account.getBalance().compareTo(amount) < 0) {
      throw new RuntimeException("Insufficient Funds for account " + accountNumber);
  }
  ```

**Controller Layer:**
- No custom `@ControllerAdvice` or `@ExceptionHandler` classes currently implemented.
- Exceptions bubble to Spring Boot default JSON error format (`/error`).

**Kafka Consumer Layer:**
- Consumer handlers wrap execution in broad `try/catch (Exception e)` blocks:
  ```java
  @KafkaListener(topics = "transaction.completed")
  public void consumeTransactionCompleted(@Payload Map<String, Object> payload) {
      try {
          // business logic
      } catch (Exception e) {
          log.error("Error Crediting Account: {}", e.getMessage());
      }
  }
  ```
- Note: In `fraudDetectionService/src/main/java/com/example/fraud_detection_service/service/FraudDetectionEventConsumer.java`, the catch block is empty and silently discards errors.

---

*Conventions analysis: 2026-11-18*
*Update after codebase style changes*
