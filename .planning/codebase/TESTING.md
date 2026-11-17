# Testing Patterns

**Analysis Date:** 2026-11-18

## Test Framework

**Runner & Assertion Library:**
- JUnit 5 (Jupiter) via Spring Boot starter test dependencies (`@SpringBootTest`, `@Test`).
- Assertions via standard `org.junit.jupiter.api.Assertions` and `org.assertj.core.api.Assertions` (available via Spring Boot test starter).

**Maven Test Commands:**
```bash
# Run tests for a specific service
cd accountService && ./mvnw test
cd transactionService && ./mvnw test
cd fraudDetectionService && ./mvnw test

# Run a specific test class
./mvnw test -Dtest=AccountServiceApplicationTests

# Run without executing tests (build verification)
./mvnw clean package -DskipTests
```

## Current Test File Organization

**Location & Layout:**
- Test classes mirror the package structure under `src/test/java/`:
```
accountService/
  src/test/java/com/banking/accountService/
    └── AccountServiceApplicationTests.java
apiGateway/
  src/test/java/com/banking/apiGateway/
    └── ApiGatewayApplicationTests.java
fraudDetectionService/
  src/test/java/com/example/fraud_detection_service/
    └── FraudDetectionServiceApplicationTests.java
notificationService/
  src/test/java/com/banking/notificationService/
    └── NotificationServiceApplicationTests.java
paymentService/
  src/test/java/com/banking/paymentService/
    └── PaymentServiceApplicationTests.java
transactionService/
  src/test/java/com/banking/transactionService/
    └── TransactionServiceApplicationTests.java
```

## Test Structure & Current State

**Existing Tests:**
- All 6 microservices contain only the default Spring Boot initial context test:
  ```java
  package com.banking.accountService;

  import org.junit.jupiter.api.Test;
  import org.springframework.boot.test.context.SpringBootTest;

  @SpringBootTest
  class AccountServiceApplicationTests {

      @Test
      void contextLoads() {
      }

  }
  ```

**Coverage Gaps:**
- **No Unit Tests:** Zero unit tests for business logic in `AccountService`, `TransactionService`, or `FraudDetectionService`.
- **No Mockito Isolation:** Neither Mockito (`@Mock`, `@InjectMocks`) nor Spring Web slice tests (`@WebMvcTest`) are implemented for controllers (`AccountController`, `TransactionController`).
- **No Saga Integration Tests:** Distributed Saga flows (`transfer` -> `deductBalance` -> `checkTransaction` -> `verifyOTP` -> `completeTransaction` / `compensateTransaction`) have no automated test coverage.
- **No Embedded Test Infrastructure:** Context tests rely on live external connections (MySQL on port 3306, Redis on port 6379, Kafka on port 9092). Running `./mvnw test` in isolation will fail with connection refused errors unless external containers or Testcontainers / embedded brokers are provisioned.

## Recommended Test Implementation Patterns

**Unit Testing Services with Mockito:**
```java
@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @InjectMocks
    private AccountService accountService;

    @Test
    void deductBalance_insufficientFunds_throwsException() {
        Account account = new Account();
        account.setBalance(new BigDecimal("100.00"));
        account.setStatus(AccountStatus.ACTIVE);

        when(accountRepository.findByAccountNumber("12345"))
            .thenReturn(Optional.of(account));

        assertThrows(RuntimeException.class, () ->
            accountService.deductBalance("12345", new BigDecimal("500.00"))
        );
    }
}
```

**Controller Testing with `@WebMvcTest`:**
```java
@WebMvcTest(AccountController.class)
class AccountControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AccountService accountService;

    @Test
    void getAccount_returnsOk() throws Exception {
        AccountResponse response = new AccountResponse();
        response.setAccountNumber("123456789012");

        when(accountService.getAccount("123456789012")).thenReturn(response);

        mockMvc.perform(get("/api/v1/accounts/123456789012"))
            .andExpect(status().isOk());
    }
}
```

**Fraud Detection Rules Testing:**
```java
@ExtendWith(MockitoExtension.class)
class FraudDetectionServiceTest {

    @Mock
    private AccountServiceClient accountServiceClient;
    @Mock
    private RedisTemplate<String, String> redisTemplate;
    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    @InjectMocks
    private FraudDetectionService fraudDetectionService;

    // Test velocity check boundary (>5 in 60s)
    // Test abnormal spike check (>5x rolling avg)
    // Test balance depletion check (>90% current balance)
}
```

---

*Testing analysis: 2026-11-18*
*Update after test suite changes*
