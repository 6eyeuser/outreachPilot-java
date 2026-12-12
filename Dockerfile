# Build stage: compile the Spring Boot jar with Java 21.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline || true
COPY src ./src
RUN mvn -B -q -DskipTests package

# Run stage: small JRE image, non-root user, jar only.
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 1001 --home-dir /app app \
    && chown -R app:app /app
COPY --from=build /app/target/outreachpilot-0.1.0.jar /app/app.jar
USER app

# A host injects PORT. Bind all interfaces so the platform proxy can reach the app.
ENV SERVER_ADDRESS=0.0.0.0 \
    PORT=8080
EXPOSE 8080

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
