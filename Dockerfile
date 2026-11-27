# syntax=docker/dockerfile:1

# ---- Build: compile and package the executable WAR (embedded Tomcat + JSP) ----
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY mvnw pom.xml ./
COPY .mvn .mvn
# Download dependencies in their own layer so code changes don't re-download them
RUN ./mvnw -B -q dependency:go-offline
COPY src src
RUN ./mvnw -B -q package -DskipTests

# ---- Run: small JRE image, non-root user ----
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN groupadd --system app && useradd --system --gid app --uid 10001 app
COPY --from=build /workspace/target/*.war app.war
USER app
EXPOSE 8080
# Size the heap from the container's memory limit (free hosting tiers are ~512 MB)
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.war"]
