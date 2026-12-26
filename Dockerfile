# syntax=docker/dockerfile:1
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY . .
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    mvn -B -ntp -Dmaven.wagon.http.retryHandler.count=5 package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
ARG MODULE
RUN useradd --system --uid 10001 --create-home appuser
COPY --from=build /workspace/${MODULE}/target/*.jar /app/app.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
