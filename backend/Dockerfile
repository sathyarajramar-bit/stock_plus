# Builds and runs the StockPulse API.
#   docker build -t stockpulse-backend backend
# Tests are not run here: they need a PostgreSQL binary of their own and run in CI (mvn verify).

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
# The dependencies change rarely: resolved in their own layer, they are reused between builds.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q package -DskipTests \
    && cp target/stockpulse-backend-*.jar /application.jar

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 --no-create-home stockpulse
WORKDIR /app
COPY --from=build /application.jar application.jar
USER 10001
EXPOSE 8080
# The heap follows the container's memory limit.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "application.jar"]
