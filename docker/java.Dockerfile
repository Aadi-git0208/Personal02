FROM maven:3.9.11-eclipse-temurin-21 AS build
# SERVICE_SRC: path to the Maven module, relative to the build context (project root)
ARG SERVICE_SRC=.
WORKDIR /app
COPY ${SERVICE_SRC}/pom.xml .
COPY ${SERVICE_SRC}/src ./src
RUN mvn -q -DskipTests package

FROM eclipse-temurin:21-jre-jammy
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system app \
    && useradd --system --gid app --no-create-home app
WORKDIR /app
# Copy only the executable fat jar (exclude the .plain.jar produced by Spring Boot Maven plugin)
COPY --from=build /app/target/*-SNAPSHOT.jar /tmp/app-jars/
RUN find /tmp/app-jars -name "*.jar" ! -name "*.plain.jar" -exec cp {} /app/app.jar \; && rm -rf /tmp/app-jars
USER app
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
