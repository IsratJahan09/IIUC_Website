FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace

COPY pom.xml ./
COPY src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app

ENV JAVA_TOOL_OPTIONS="-XX:+UseSerialGC -XX:MaxRAMPercentage=35 -XX:MaxMetaspaceSize=128m -Xss512k"
RUN printf '#!/bin/sh\nexit 101\n' > /usr/sbin/policy-rc.d \
    && apt-get update \
    && DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends mariadb-server \
    && rm -rf /var/lib/apt/lists/* \
    && rm -f /usr/sbin/policy-rc.d
COPY docker/render-memory.cnf /etc/mysql/mariadb.conf.d/99-render-memory.cnf
COPY --from=build /workspace/target/iiuc-ums-0.1.0-SNAPSHOT.jar /app/app.jar
COPY docker/render-entrypoint.sh /usr/local/bin/render-entrypoint.sh
RUN chmod 0755 /usr/local/bin/render-entrypoint.sh

EXPOSE 10000
ENTRYPOINT ["/usr/local/bin/render-entrypoint.sh"]
