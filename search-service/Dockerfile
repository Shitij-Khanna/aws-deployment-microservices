# Multi-stage build: compiles and runs the unit tests inside Docker, so no JDK or Maven is needed on the host.
FROM maven:3.9-eclipse-temurin-25-alpine AS build

# Optional root CA of a TLS-inspecting proxy, put in certs/ locally (never committed). Build stage only: it lets Maven verify
# downloads behind such a proxy and is not part of the final image. The folder is empty on a normal network.
COPY certs/ /certs/
RUN for f in /certs/*.crt; do [ -e "$f" ] || continue; \
      keytool -importcert -noprompt -trustcacerts -cacerts -storepass changeit -alias "corp-$(basename "$f")" -file "$f"; \
    done

WORKDIR /build
COPY pom.xml .
# a hung download fails the build after 20 minutes instead of retrying for hours
RUN timeout 1200 mvn -B -ntp dependency:go-offline
COPY src src
RUN timeout 1200 mvn -B -ntp package

FROM eclipse-temurin:25-jre-alpine
RUN addgroup -S app && adduser -S app -G app
WORKDIR /app
COPY --from=build /build/target/app.jar app.jar
USER app
# 8080 = application traffic (ALB / gateway), 8081 = actuator (probes only, never routed)
EXPOSE 8080 8081
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
