FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace

COPY pom.xml ./
COPY src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app

ENV JAVA_TOOL_OPTIONS="-XX:+UseSerialGC -XX:MaxRAMPercentage=60 -Xss512k"
COPY --from=build /workspace/target/iiuc-ums-0.1.0-SNAPSHOT.jar /app/app.jar

EXPOSE 10000
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
