########### Build ###########
FROM maven:3.9-eclipse-temurin-17-alpine AS fraud-detection-service-build

WORKDIR /app
# the main workdirectory where I will store the files

COPY pom.xml ./
# Copies the Maven wrapper (mvnw) and pom.xml first—before src/—so Docker can cache the dependency download layer. When you change Java code later, Docker won't re-download all Maven dependencies.

RUN mvn dependency:go-offline -B
# (optional, pre-downloads all dependencies listed in pom.xml in a cached Docker layer)
# -B = batch/non-interactive mode

COPY src ./src
# copies source code into the image

RUN mvn package -DskipTests -B
# Compiles the app and packages the Spring Boot executable .jar into /app/target/. -DskipTests keeps the Docker build fast (tests are typically run separately before building the image).

############# Runtime ###############
FROM eclipse-temurin:17-jre-alpine

WORKDIR /app

COPY --from=fraud-detection-service-build /app/target/*.jar app.jar
# Pulls only the built JAR from Stage 1 (apigateway-build) and renames it to app.jar. Source code, Maven, and intermediate build files are left behind.

RUN addgroup -S appgroup && adduser -S appuser -G appgroup
USER appuser
# Runs the Spring Boot process as a non-root user for better container security.

EXPOSE 8084

ENTRYPOINT ["java", "-jar", "app.jar"]
# basically java -jar app.jar in cmd


