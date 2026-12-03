FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY . .
RUN mvn -B -f parent/pom.xml -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /workspace/user-ms/target/user-ms-0.0.1-SNAPSHOT.jar /app/user-ms.jar
COPY --from=build /workspace/property-ms/target/property-ms-0.0.1-SNAPSHOT.jar /app/property-ms.jar
COPY --from=build /workspace/rental-ms/target/rental-ms-0.0.1-SNAPSHOT.jar /app/rental-ms.jar
COPY --from=build /workspace/payment-ms/target/payment-ms-0.0.1-SNAPSHOT.jar /app/payment-ms.jar
USER 10001
