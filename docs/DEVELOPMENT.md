# Development Guide

## Toolchain

| Tool | Version | Notes |
|---|---|---|
| JDK | **21 (LTS)** | See [ADR-010](DECISIONS.md#adr-010--java-version). IntelliJ: *Project SDK = 21, language level 21*. |
| Maven | 3.9.11 | Via the Maven Wrapper (`ecommerce-platform/mvnw`): downloaded on first use, no install needed |
| Spring Boot | 3.5.16 | Last 3.5.x patch; free (OSS) support for 3.5.x ended 2026-06-30 |
| Spring Cloud | 2025.0.3 | Matches Boot 3.5.x |
| jjwt | 0.12.6 | |
| MongoDB | 8.2 (Docker) | `8.0` doesn't start on Linux kernel 6.19+ |
| Docker | with Compose v2 | |
| Node.js | **≥ 22.22.3** or **≥ 24.15** | For `frontend/` (Angular 22). Angular CLI refuses older versions, e.g. 22.22.0 |
| Angular / Angular Material | 22 | `frontend/package.json` |

Check your setup:

```bash
java -version     # must report 21
docker compose version
```

## Ports

The full list of services and ports (local and Docker, current and planned) is in the
[README → Services & ports](../README.md#services--ports).

The main `docker-compose.yml` publishes no ports (only nginx on 443, later). For local runs, add
`docker-compose.dev.yml`, which publishes MongoDB (27017 / 27018 / 27019), Kafka (9092), Eureka (8761) and the
gateway (8080):

```bash
# infrastructure only (services with ./mvnw spring-boot:run)
docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d mongo-users mongo-products mongo-media kafka

# everything in Docker
docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d --build
```

Inside Docker, compose builds the MongoDB URIs from `MONGO_ROOT_USERNAME` / `MONGO_ROOT_PASSWORD` (host
`mongo-users`, `mongo-products`, `mongo-media`); the `*_MONGODB_URI` values in `.env` are only for local runs.

## Build

One command builds every module ([ADR-002](DECISIONS.md#adr-002--maven-build-structure)):

```bash
cd ecommerce-platform
./mvnw package               # all modules
./mvnw package -pl gateway   # one module only
```

## Tests

| Kind | Where | Needs |
|---|---|---|
| Unit (JUnit 5, Mockito, AssertJ) | `src/test/.../service`, `security`, `event` | nothing |
| Integration (`@SpringBootTest`, MockMvc, Testcontainers) | `src/test/.../integration/*IntegrationTest` | Docker running |
| Frontend unit (Vitest, `ng test`) | `frontend/src/**/*.spec.ts`; run `npm test -- --watch=false` in `frontend/` | Node.js ≥ 22.22.3 |

```bash
cd ecommerce-platform
./mvnw test                                        # everything (~1 minute)
./mvnw test -pl media-service                      # one module
./mvnw test -Dtest='!*IntegrationTest' -Dsurefire.failIfNoSpecifiedTests=false   # unit tests only, no Docker
```

- Integration tests start their own containers (`mongo:8.2`, `apache/kafka:4.0.0`, `adobe/s3mock:4.9.1`) and
  remove them afterwards. They never read `.env` values that matter: every setting they need is given in the test.
- media-service is tested against S3Mock (same S3 API as Cloudflare R2), so tests never touch the real bucket.
- Testcontainers 1.21.4 comes with Spring Boot 3.5.16. Older versions (1.21.3 and earlier) fail on Docker Engine
  29+ ("client version 1.32 is too old").

`./mvnw` (Windows: `mvnw.cmd`) runs the Maven version pinned in `.mvn/wrapper/maven-wrapper.properties`
(3.9.11, the same as the Docker build), so everyone builds with the same Maven. A locally installed `mvn` works too.

`ecommerce-platform/pom.xml` is the **parent** of every module (it inherits `spring-boot-starter-parent`) and the
**aggregator** of the build. Versions are defined there once (`java.version`, `spring-cloud.version`,
`jjwt.version`, plus the Spring Cloud BOM); modules declare their dependencies **without versions**.
A new module adds `<parent>` = `com.ecommerce:ecommerce-platform:1.0.0` and is listed in the root `<modules>`.

## Configuration & secrets

All secrets live in **one `.env` file at the repo root**. It is git-ignored and never committed.
[`.env.example`](../.env.example) (committed) lists every variable, with placeholder values.

```bash
cp .env.example .env          # then edit .env
openssl rand -base64 32       # generates a value for JWT_SECRET
```

| Variable | Used by | Purpose |
|---|---|---|
| `JWT_SECRET` | gateway, all services | Signs (user-service) and validates (gateway, services) JWTs, HS256, ≥ 32 bytes |
| `MONGO_ROOT_USERNAME`, `MONGO_ROOT_PASSWORD` | `docker-compose.yml` | Root user of the three MongoDB containers |
| `USERS_MONGODB_URI` | user-service | Connection string of `users_db` (must use the credentials above) |
| `PRODUCTS_MONGODB_URI` | product-service | Connection string of `products_db` |
| `MEDIA_MONGODB_URI` | media-service | Connection string of `media_db` |
| `R2_ENDPOINT`, `R2_ACCESS_KEY_ID`, `R2_SECRET_ACCESS_KEY`, `R2_BUCKET` | media-service | Cloudflare R2 (S3 API); endpoint without the bucket name |
| `KAFKA_BOOTSTRAP_SERVERS`, `EUREKA_URL`, `CORS_ALLOWED_ORIGINS`, `R2_REGION` | optional | Have local defaults; see `.env.example` |

**How services read it.** Each service's `application.properties` imports the file:

```properties
spring.config.import=optional:file:.env[.properties],optional:file:../.env[.properties],optional:file:../../.env[.properties]
```

- The three paths cover the possible working directories (repo root, `ecommerce-platform/`, a module folder).
- `optional:` = skipped when the file is absent (e.g. inside Docker, where Compose passes environment variables).
- Real environment variables **always take precedence** over the file.
- There are **no default values** for secrets: if a variable is missing, the service fails at startup instead of
  silently using a public value.

## Code formatting

All Java code uses one shared Eclipse formatter profile:
[`ecommerce-platform/eclipse-formatter.xml`](../ecommerce-platform/eclipse-formatter.xml) (Eclipse defaults,
4 spaces, 120 columns, hand-written line breaks and `//` comments kept).

- **VS Code:** `Ctrl+Shift+I` (Format Document) uses this profile automatically, via
  [`.vscode/settings.json`](../.vscode/settings.json) (needs the Red Hat "Language Support for Java" extension).
- **Command line** (all modules, same result as the IDE):

  ```bash
  ecommerce-platform/format.sh
  ```

**Rule:** format every changed `.java` file before committing.

## Git hygiene

- The root [`.gitignore`](../.gitignore) ignores `target/`, `node_modules/`, `dist/`, `.angular/`, IDE folders
  (`.idea/`, `*.iml`), `.env` files, keys/keystores and OS files.
- `target/` and `.idea/` were committed in the first commits and later removed from the index (PR #1). When you
  check out one of those old commits, git shows your local build output as "modified"; run
  `git restore ecommerce-platform/` before switching back or pulling.

## mr-jenk — Commands the CI pipeline will run

What the Jenkins pipeline runs ([`Jenkinsfile`](../Jenkinsfile), [MR-JENK.md](MR-JENK.md)); they work locally the same way.

| Step | Command (directory) | Report |
|---|---|---|
| Backend unit tests + jars | `./mvnw -B -Dtest='!*IntegrationTest' -Dsurefire.failIfNoSpecifiedTests=false package` (`ecommerce-platform/`) | `*/target/surefire-reports/TEST-*.xml` |
| Backend integration tests | `./mvnw -B test -Dtest='*IntegrationTest' -Dsurefire.failIfNoSpecifiedTests=false` (needs Docker) | same |
| Frontend tests | `npm ci && npx ng test --watch=false --coverage --reporters=junit --reporters=default --output-file=test-results/junit.xml` (`frontend/`, Node ≥ 22.22.3; CI uses 24.15.0) | `frontend/test-results/junit.xml`, `frontend/coverage/frontend/lcov.info` (git-ignored) |
| Frontend build | `npx ng build` (`frontend/`) | `frontend/dist/` |
| Images + deploy | `docker compose up -d --build --wait` (repo root) | container health |
| Smoke test | `npx newman run postman/buy-01.postman_collection.json -e postman/docker.postman_environment.json --working-dir postman --insecure -r cli,junit` | Newman JUnit XML |
| Code analysis (safe-zone) | backend `./mvnw sonar:sonar`, frontend `npx @sonar/scan@5.1.0 -Dsonar.scanner.skipJreProvisioning=true`, both with `-Dsonar.qualitygate.wait=true` (see *Coverage and SonarQube analysis* below) | SonarQube projects; red gate = non-zero exit |

Jenkins itself listens on **127.0.0.1:8090**, because 8080 is the gateway's port in `docker-compose.dev.yml`.
Start / stop: [jenkins/README.md](../jenkins/README.md) (`docker compose -f jenkins/docker-compose.yml …`).

## safe-zone — Coverage and SonarQube analysis

Plan: [SAFE-ZONE.md](SAFE-ZONE.md). SonarQube runs on <http://localhost:9000> ([sonarqube/README.md](../sonarqube/README.md)).

| Step | Command (directory) | Report |
|---|---|---|
| Backend coverage | JaCoCo runs with every Maven test run (root `pom.xml`); it **appends**, so `package` (unit) then `test -Dtest='*IntegrationTest'` without `clean` gives one report of both | `*/target/site/jacoco/jacoco.xml` (+ `index.html`) |
| Frontend coverage | `npx ng test --watch=false --coverage` (`frontend/`; reporters `lcov` + `text-summary` in `angular.json`) | `frontend/coverage/frontend/lcov.info` (git-ignored) |
| Backend analysis | `SONAR_TOKEN=$(cat ../sonarqube/secrets/token_safe-zone-backend) SONAR_HOST_URL=http://localhost:9000 ./mvnw -B sonar:sonar` (`ecommerce-platform/`, after the tests) | project `safe-zone-backend` |
| Frontend analysis | `SONAR_TOKEN=$(cat ../sonarqube/secrets/token_safe-zone-frontend) docker run --rm -u "$(id -u):$(id -g)" --network safe-zone-sonarqube -e SONAR_TOKEN -e SONAR_HOST_URL=http://sonarqube:9000 -v "$PWD":/usr/src sonarsource/sonar-scanner-cli:12.5.0.4351_8.5.0` (`frontend/`, after the coverage run; settings in `frontend/sonar-project.properties`) | project `safe-zone-frontend` |

The token is passed as an environment variable set from its file, never typed on the command line.

**Testcontainers and `~/.docker/config.json`:** if that file is empty or not valid JSON, the Docker CLI still works but
some integration tests fail with *"Failed to parse docker configuration file"*. Fix the file (`{}` is valid) or run
Maven with `DOCKER_CONFIG` pointing to a folder that holds a valid `config.json`.
