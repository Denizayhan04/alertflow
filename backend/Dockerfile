# AlertFlow backend imajı (PRD 12.3). Bağlam: depo kökü.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY backend/pom.xml .
RUN mvn -B -q dependency:go-offline
COPY backend/src ./src
RUN mvn -B -q package -DskipTests && cp target/alertflow-*.jar /tmp/app.jar

FROM eclipse-temurin:21-jre
RUN groupadd --system alertflow && useradd --system --gid alertflow --no-create-home alertflow
WORKDIR /app
COPY --from=build /tmp/app.jar app.jar
USER alertflow
EXPOSE 8080
# PERF-8: yığın 768 MB ile sınırlı; bellek biterse süreç kapanır, compose yeniden başlatır.
ENTRYPOINT ["java", "-Xmx768m", "-XX:+ExitOnOutOfMemoryError", "-jar", "/app/app.jar"]
