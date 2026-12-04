FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY . .
RUN mvn -B -f parent/pom.xml -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /workspace/services/user-ms/target/user-ms-0.0.1-SNAPSHOT.jar /app/user-ms.jar
COPY --from=build /workspace/services/property-ms/target/property-ms-0.0.1-SNAPSHOT.jar /app/property-ms.jar
COPY --from=build /workspace/services/rental-ms/target/rental-ms-0.0.1-SNAPSHOT.jar /app/rental-ms.jar
COPY --from=build /workspace/services/payment-ms/target/payment-ms-0.0.1-SNAPSHOT.jar /app/payment-ms.jar
COPY --from=build /workspace/services/communication-ms/target/communication-ms-0.0.1-SNAPSHOT.jar /app/communication-ms.jar
COPY --from=build /workspace/services/discovery/target/disovery-0.0.1-SNAPSHOT.jar /app/discovery.jar
COPY --from=build /workspace/services/config-server/target/config-server-0.0.1-SNAPSHOT.jar /app/config-server.jar
COPY --from=build /workspace/services/gateway/target/gateway-0.0.1-SNAPSHOT.jar /app/gateway.jar
USER 10001
