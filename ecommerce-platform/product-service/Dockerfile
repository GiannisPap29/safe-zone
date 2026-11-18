# Build context: ecommerce-platform/ (the module needs the parent pom).
#   docker build -f product-service/Dockerfile -t buy01-product-service .

# ---- Build: Maven + JDK 21 ------------------------------------
FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /build

# Maven reads every module's pom in the reactor, so all of them are copied.
COPY pom.xml .
COPY discovery/pom.xml discovery/
COPY gateway/pom.xml gateway/
COPY user-service/pom.xml user-service/
COPY product-service/pom.xml product-service/
COPY media-service/pom.xml media-service/

COPY product-service/src product-service/src
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -pl product-service -am package -DskipTests

# ---- Runtime: JRE 21 only, non-root ---------------------------
FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S app && adduser -S app -G app
WORKDIR /app
COPY --from=build /build/product-service/target/product-service-*.jar app.jar
USER app
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
