# ---- build ----
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B -DskipTests package && cp target/votesaathi-*.jar /src/app.jar

# ---- run ----
FROM eclipse-temurin:17-jre
WORKDIR /app
RUN useradd --system --uid 10001 votesaathi && mkdir -p /app/data && chown votesaathi /app/data
COPY --from=build /src/app.jar /app/app.jar
USER votesaathi
ENV PORT=8080 \
    VOTESAATHI_H2_CONSOLE=false \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
EXPOSE 8080
VOLUME ["/app/data"]
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
