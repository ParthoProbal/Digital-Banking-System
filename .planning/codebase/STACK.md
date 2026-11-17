# Technology Stack

**Analysis Date:** 2026-11-18

## Languages

**Primary:**
- Java 17 - All microservices application code (`accountService`, `apiGateway`, `fraudDetectionService`, `notificationService`, `paymentService`, `transactionService`)

**Secondary:**
- YAML - Application configuration files (`application.yaml` per microservice) and orchestration (`docker-compose.yml`)
- XML - Maven Project Object Model definitions (`pom.xml` per microservice)
- Shell / Batch - Maven wrapper scripts (`mvnw`, `mvnw.cmd`)

## Runtime

**Environment:**
- OpenJDK 17 / Oracle JDK 17 (Java SE 17)
- Multi-container distributed environment (managed via Docker Compose)

**Package Manager & Build Tool:**
- Apache Maven (via Maven Wrapper `mvnw` / `mvnw.cmd` across each service)
- Multi-project mono-repository layout (independent service-level `pom.xml` files)

## Frameworks

**Core:**
- Spring Boot `4.1.1` (`accountService`, `apiGateway`, `notificationService`, `paymentService`, `transactionService`)
- Spring Boot `4.1.2` (`fraudDetectionService`)
- Spring Framework 6.x (MVC, Data JPA, Data Redis, Kafka integration)
- Spring Cloud `2025.1.3` (`apiGateway`, `transactionService`) / `2025.1.4` (`fraudDetectionService`)

**Web & Gateway:**
- `spring-boot-starter-webmvc` - Synchronous REST API layer for `accountService`, `transactionService`, `fraudDetectionService`, `notificationService`, `paymentService`
- `spring-cloud-starter-gateway-server-webmvc` - WebMVC-based API gateway routing (`apiGateway/pom.xml`)
- `spring-cloud-starter-openfeign` - Declarative HTTP client for inter-service RPC (`transactionService`, `fraudDetectionService`)

**Persistence & Data Access:**
- `spring-boot-starter-data-jpa` - Relational data persistence with Hibernate ORM (`accountService`, `paymentService`, `transactionService`)
- `spring-boot-starter-data-redis` - In-memory key-value caching and session state (`transactionService`, `fraudDetectionService`)
- `spring-boot-starter-data-redis-reactive` - Reactive Redis driver (`apiGateway`)
- `mysql-connector-j` - MySQL JDBC driver (`accountService`, `paymentService`, `transactionService`)

**Messaging & Event Streaming:**
- `spring-boot-starter-kafka` - Apache Kafka event publishing and consumption (`accountService`, `fraudDetectionService`, `notificationService`, `paymentService`, `transactionService`)

**Validation & Tooling:**
- `spring-boot-starter-validation` - Jakarta Bean Validation annotations (`accountService`, `paymentService`, `transactionService`)
- `spring-boot-starter-actuator` - Production monitoring and health endpoints (`health`, `info`)
- `org.projectlombok:lombok` - Boilerplate reducer (getters, setters, constructors, builders, logging)

**Testing:**
- JUnit 5 (Jupiter) - Unit and integration test runner (via `spring-boot-starter-test` / module-specific test starters)
- Spring Boot Test context verification (`@SpringBootTest`)

## Key Dependencies

**Critical:**
- `spring-cloud-starter-openfeign` - Powers synchronous RPC between `transactionService` and `accountService` (`transactionService/src/main/java/com/banking/transactionService/client/AccountServiceClient.java`), and between `fraudDetectionService` and `accountService` (`fraudDetectionService/src/main/java/com/example/fraud_detection_service/client/AccountServiceClient.java`).
- `spring-kafka` - Asynchronous event bus driving the distributed Saga pattern (`transaction.initiated`, `transaction.completed`, `fraud.detected`, `verification.required`, `fraud.check.clean`, `transaction.otp.generated`).
- `spring-boot-starter-data-redis` - Handles velocity checking and OTP storage with TTL enforcement (`transactionService`, `fraudDetectionService`).
- `spring-boot-starter-data-jpa` & `mysql-connector-j` - Database persistence for financial accounts and transaction ledger records.

**Infrastructure:**
- `docker-compose.yml` - Orchestrates local dependencies:
  - MySQL 8.0 (Relational storage on port 3306)
  - Redis latest (In-memory cache on port 6379)
  - Apache Kafka 7.4.0 & Confluent Zookeeper 7.4.0 (Event broker on port 9092)

## Configuration

**Environment:**
- Configured via per-service `src/main/resources/application.yaml` files.
- Default ports:
  - `accountService`: `8081`
  - `transactionService`: `8082`
  - `fraudDetectionService`: `8084`
  - `apiGateway`, `notificationService`, `paymentService`: Default `8080` (ports unconfigured)
- Database credentials configured with root user and blank password (`password: `) pointing to `localhost:3306`.
- Kafka bootstrap server pointing to `localhost:9092`.
- Redis host pointing to `localhost:6379`.

**Build:**
- `pom.xml` per microservice defining Java 17 source/target, Lombok annotation processors, and Spring Boot Maven plugin.

## Platform Requirements

**Development:**
- OS: Windows, macOS, or Linux.
- Java Development Kit: JDK 17+.
- Docker & Docker Compose: Required for MySQL, Redis, Zookeeper, and Kafka infrastructure.
- Local memory requirement: Minimum 8 GB RAM (to accommodate 6 microservices + Kafka + MySQL + Redis containers).

**Production:**
- Containerized deployment (Docker / Kubernetes) targeting cloud or on-premise infrastructure.
- Managed database instances (Amazon RDS MySQL / Google Cloud SQL) and managed Kafka (Amazon MSK / Confluent Cloud).

---

*Stack analysis: 2026-11-18*
*Update after major dependency changes*
