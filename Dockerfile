# syntax=docker/dockerfile:1

# ---- Build: compile and package the executable WAR (embedded Tomcat + JSP) ----
# Official Maven image (same Maven version as the wrapper), so the build doesn't download Maven itself
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml ./
# Download dependencies in their own layer so code changes don't re-download them
RUN mvn -B -q dependency:go-offline
# The frontend-maven-plugin builds the React app (frontend/) into the WAR during package
COPY frontend frontend
COPY src src
RUN mvn -B -q package -DskipTests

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
