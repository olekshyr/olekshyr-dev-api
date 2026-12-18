# Two stages: build the jar with the Maven wrapper on a full JDK, then run it on a JRE.
# Any container host can build it, e.g. Railway or Render (docs/deploy.md).

FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace

# Dependencies first, so a code-only change reuses this layer
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -q dependency:resolve

# Tests, Spotless and SpotBugs run in CI (verify); the image build only packages
COPY src/ src/
RUN ./mvnw -B -q package -DskipTests && cp target/api-*.jar app.jar

FROM eclipse-temurin:25-jre
RUN groupadd --system app && useradd --system --gid app --no-create-home app
WORKDIR /app
COPY --from=build /workspace/app.jar app.jar
USER app

# The prod profile reads every setting from env vars; PORT comes from the host (default 8080).
# MaxRAMPercentage sizes the heap from the container's memory limit.
ENV SPRING_PROFILES_ACTIVE=prod \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -Duser.timezone=UTC"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
