# Roadmap & Requirement Checklist

Last reviewed: 2026-10-25. Legend: ✅ done · 🟡 partial · ❌ not started

## Done

- ✅ `Product.imageUrls[]` (R-PRD-06, brief: "Associate imageUrls[]"): media-service publishes `IMAGE_UPLOADED` /
  `IMAGE_DELETED`, product-service adds / removes the URL with atomic updates (`PUT` writes only the edited fields).
  `PRODUCT_CREATED` published and logged by media-service (audit). ADR-006 and DATA-MODEL updated.
  Backend 143 tests; Postman 43 requests / 90 assertions on both environments
- ✅ Media management view `/seller/media` ("My images", R-FE-08); listing and "My products" use `imageUrls`.
  Ported from the unmerged `giannis-profile-fixes` branch: responsive nav and home glow on phones, profile name
  field in Material. 59 frontend tests
- ✅ Browser checks (2026-10-25): all 9 pages at 375 / 768 px without horizontal scroll (the seller nav now wraps
  on phones); UI walk-through 19/19 (A1, A3, A5, A8, A9); no 5xx in the logs
- ✅ Profile page and seller avatar upload/update; navigation link and frontend tests (56 passing).
- ✅ Avatar ownership validation: media records store the uploader's JWT subject; User Service validates
  avatar existence/type/ownership through Media Service before saving. The seller JWT is forwarded through
  Eureka REST; invalid associations return 404, outages return 503 without partial profile changes.
  Existing avatars without uploader metadata stay viewable but must be re-uploaded before relinking.

- ✅ Java version aligned to 21 (poms + IDE) — [ADR-010](DECISIONS.md#adr-010--java-version)
- ✅ Root `.gitignore` covering Maven, Node/Angular, IDE, secrets and OS files
- ✅ Structural documentation (`README.md`, `docs/`), including the [requirements baseline](REQUIREMENTS.md)
- ✅ Data model agreed (User, Product, Media) — [DATA-MODEL.md](DATA-MODEL.md)
- ✅ All architecture decisions agreed (ADR-001 … ADR-011) — [DECISIONS.md](DECISIONS.md)
- ✅ `User.avatarUrl` renamed to `avatar` (code)
- ✅ Gateway: own name/port (8080), JWT validation (Spring resource server), route to user-service (commit `d6185b4`)
- ✅ `common-security` removed; `JwtService` moved into user-service (ADR-003)
- ✅ JWT: user-service signs explicitly with HS256; secret read from `JWT_SECRET` (same as the gateway)
- ✅ Secrets in a git-ignored `.env` at the repo root, documented in `.env.example`; no committed defaults
- ✅ `GatewayApplication.java` moved to `com/ecommerce/gateway/`, matching its package
- ✅ user-service finished (step 1):
  - security paths fixed (leading `/`), `/error` and `/actuator/health` public
  - global exception handler: JSON errors with 400 / 401 / 403 / 404 / 405 / 409, no unhandled 500s
  - unique index on email; emails stored lower-case (case-insensitive uniqueness)
  - JWT `sub` = userId, with `email` and `role` claims; `JwtService` only creates tokens
  - JWT validation (Spring resource server) and `GET/PUT /api/me` (avatar for sellers only)
  - actuator added
- ✅ Root pom is parent + aggregator (ADR-002): versions defined once, `mvn package` builds everything
- ✅ Shared Java formatter (`eclipse-formatter.xml`, `format.sh`, Ctrl+Shift+I)
- ✅ media-service (port 8083): upload (SELLER; product image with ownership check through product-service, or
  avatar), ADR-011 validation (allow-list, magic bytes, ≤ 2 MB, UUID names), public serving with cache headers +
  ETag/304, `?productId=` listing, owner-only delete (avatars can't be deleted), consumes `PRODUCT_DELETED`,
  files in R2 through the S3 API; 503 when storage or product-service is down; gateway route `/api/media/**`
- ✅ All services: a body with the wrong `Content-Type` returns 400 (was 500)
- ✅ product-service (port 8082): public reads (`?userId=` filter), SELLER-only writes, owner checks (404 when not
  owned), validation, JSON errors incl. 401/403, publishes `PRODUCT_DELETED` to Kafka (delete still succeeds if
  Kafka is down); gateway route `/api/products/**` with public `GET`
- ✅ Gateway: Eureka address from `EUREKA_URL` (also user-service); 401/403 returned as JSON
  `{ status, message, timestamp }`, like the services' errors
- ✅ Root `docker-compose.yml` with `mongo-users`, `mongo-products`, `mongo-media` (`mongo:8.2`, volumes,
  healthchecks; local ports 27017 / 27018 / 27019) — PR #4 (Andreas)
- ✅ discovery: actuator, `GET /actuator/health` — PR #4 (Andreas)
- ✅ Old `ecommerce-platform/docker-compose.yml` (single `mongo:8.0`) removed; the root file replaces it
- ✅ One Dockerfile per service (`ecommerce-platform/<module>/Dockerfile`, build context `ecommerce-platform/`):
  multi-stage Maven 3.9 + JDK 21 → `eclipse-temurin:21-jre-alpine`, runs as a non-root user
- ✅ `kafka` container in the root `docker-compose.yml` (`apache/kafka:4.0.0`, KRaft single node, volume,
  healthcheck): `kafka:9092` inside Docker, `localhost:9092` for local runs
- ✅ `docker-compose.dev.yml`: publishes the MongoDB and Kafka ports for local runs; the main file publishes none
- ✅ The 5 Spring services in the root `docker-compose.yml`: values from `.env` (Mongo URIs built from
  `MONGO_ROOT_*`, missing secrets stop `docker compose` with an error), Eureka registers container IPs;
  tested end to end through the gateway (register, login, product, upload to R2, Kafka cleanup)
- ✅ Compose start-up order by health: Mongo / Kafka → discovery → services → gateway (`/actuator/health`
  healthchecks, `depends_on: service_healthy`); `docker compose up --wait` returns when all 9 are healthy
- ✅ MongoDB containers: no `admin:admin` fallback; `MONGO_ROOT_*` must be set in `.env` (R-SEC-07)
- ✅ `nginx` container (ADR-008): HTTPS on 443 with a self-signed certificate created on first start (volume
  `nginx_certs`, never committed), TLS 1.2/1.3, HSTS, `/api/` → gateway, 3 MB body limit, serves the Angular app;
  the only published port. Tested: register, login, products, JSON errors over `https://localhost`
- ✅ Backend unit tests (JUnit 5 + Mockito + AssertJ, 57 tests, no Docker needed; `mvn test` in `ecommerce-platform/`):
  - user-service (13): `AuthService`, `UserService`, `JwtService`
  - product-service (12): `ProductService` (ownership → 404, owner from token), `ProductEventPublisher` (Kafka down)
  - media-service (32): `ImageValidator`, `MediaService` (ownership, avatars, cleanup), `ProductDeletedListener`
- ✅ Backend integration tests (`@SpringBootTest` + MockMvc + Testcontainers, 30 tests, need Docker): each service
  against real MongoDB (`mongo:8.2`), Kafka (`apache/kafka:4.0.0`) and, for media-service, S3Mock in place of R2;
  status codes, JSON errors, security (401/403/404), `PRODUCT_DELETED` produced and consumed, upload limits.
  Testcontainers 1.21.4 (from Spring Boot 3.5.16; 1.21.3 doesn't work with Docker Engine 29+)
- ✅ Postman (`postman/`): collection with every endpoint (5 folders: auth, products, media, errors & security,
  delete → Kafka cleanup), tests on every response, `local` and `docker` environments, sample upload files;
  42 requests / 85 assertions pass with Newman on both environments
- ✅ user-service: 401/403 from the security filters are JSON (`{ status, message, timestamp }` + `WWW-Authenticate`),
  like product-service and media-service, also when it's called directly
- ✅ Rate limiting (R-SEC-06) in nginx, per client IP: `/api/auth/` 10 requests/min, `POST /api/media/images`
  30/min, both with a burst of 20; over the limit → `429 {"status":429,"message":…}`. Reads aren't limited.
  Local runs on :8080 skip nginx, so they aren't limited
- ✅ Maven Wrapper (`ecommerce-platform/mvnw`, Maven 3.9.11, ADR-002): no Maven install needed; docs and
  `format.sh` use `./mvnw`
- ✅ README: step-by-step Docker run for the auditor (incl. getting the R2 values), local run, tests
- ✅ REQUIREMENTS final pass (backend): every audit question the API can answer is ready; audit dry run on a clean
  copy passed (see TODO §6)
- ✅ Spring Boot 3.5.6 → 3.5.16 and Spring Cloud 2025.0.0 → 2025.0.3 (latest patches); the Testcontainers
  override was removed (Boot now brings 1.21.4). 87 tests and the Postman collection pass
- ✅ Frontend started (PR #6, Andreas): Angular 22, standalone components and signals, lazy routes, home page,
  public product listing; `ng serve` proxies `/api` to the gateway. Then: Angular Material 22 (violet theme),
  product images in the listing (`MediaService`), 7 Vitest unit tests
- ✅ Frontend sign-in and sign-up (`/login`, `/register`): Material outline fields, Reactive Forms with inline
  errors, role tiles (client / seller), server errors (401 / 409 / 429 / 5xx) in an alert, snackbar on success;
  `AuthService` (session kept in memory for now). 16 frontend unit tests
- ✅ [docs/DESIGN.md](DESIGN.md): the Market design system (adapted from the fintech-style analysis), with a
  Motion section; tokens in `frontend/src/styles.scss`; route view transitions, page entrances, staggered cards,
  hover and press feedback, `prefers-reduced-motion` support
- ✅ Frontend session: token in `localStorage` (restored on reload, dropped when expired), HTTP interceptor
  (adds the token; 401 → sign out and back to sign-in; 403 → snackbar), guards (`authGuard`, `roleGuard`,
  `guestGuard`), account + sign-out in the nav. 28 frontend unit tests
- ✅ Frontend in Docker: `nginx/Dockerfile` builds the Angular app (Node 24 stage) and serves it on
  https://localhost; SPA fallback, `index.html` not cached, hashed assets cached a year
- ✅ Fixed: sign-up from the app on https://localhost got 403 — the gateway's CORS list only had
  `http://localhost:4200`. Compose now sets `CORS_ALLOWED_ORIGINS=https://localhost,http://localhost:4200`
  (other origins still get 403). Postman/curl send no `Origin`, so only a real browser showed it
- ✅ Seller dashboard: `/seller/products` lists the seller's products (edit, delete with confirmation);
  `/seller/products/new` and `/seller/products/:id/edit` share one Reactive Form with the backend's rules
  (name required ≤ 100, description ≤ 1000, price > 0, whole quantity ≥ 0); sellers only. 36 frontend tests
- ✅ Product images in the seller dashboard: "Images" section on the edit page — choose a file, local preview,
  upload or cancel; grid with the cover badge on the first image; remove with confirmation. Type (JPEG / PNG /
  GIF / WEBP) and size (≤ 2 MB) checked in the browser first; failures (wrong type, too big, invalid content,
  storage down, forbidden) in a snackbar. A new product opens its edit page to add images. 45 frontend tests
- ✅ Gateway (step 2): route `/api/auth/**`, `/api/me` → user-service (ADR-007); CORS for the Angular dev server
  (`CORS_ALLOWED_ORIGINS`, default `http://localhost:4200`), handled before the JWT check so preflight works

## Still open

The full list of remaining work is in [TODO.md](../TODO.md).

## Known issues in existing code (to fix)

- The Angular CLI needs Node.js ≥ 22.22.3 (or ≥ 24.15); 22.22.0 is refused.
- In Docker, a service can be healthy ~30 s before the gateway can route to it (Eureka caches); until then the
  gateway returns 503.

## Decisions agreed but not yet applied

- ADR-001: create `frontend/`.
- ADR-008: nginx runs as its own `nginx` container for now; it serves the Angular build once it exists.

## Requirement checklist (from the brief)

| Area | Status |
|---|---|
| User Service: register/login | ✅ |
| User Service: `GET/PUT /api/me`, avatar | ✅ |
| Product Service | ✅ (+ `imageUrls[]`; `PRODUCT_CREATED`, `PRODUCT_DELETED` published to Kafka) |
| Media Service (+ Cloudflare R2) | ✅ (tested against the real R2 bucket) |
| Gateway routing / CORS / JWT validation | ✅ |
| Kafka (`PRODUCT_CREATED`, `PRODUCT_DELETED`, `IMAGE_UPLOADED`, `IMAGE_DELETED`) | ✅ producers, consumers and broker container |
| Angular app (standalone + Material) | ✅ all pages incl. My images; responsive; UI walk-through passed |
| Docker Compose (10 containers) + README | ✅ 10 containers incl. the Angular app (built in the nginx image); dry run passed (backend) |
| HTTPS (nginx, self-signed) | ✅ |

---

## mr-jenk — Jenkins CI/CD (started 2026-11-13)

Plan: [MR-JENK.md](MR-JENK.md). Requirements: [REQUIREMENTS.md § 5](REQUIREMENTS.md#5-mr-jenk--cicd-requirements-jenkins).
Checklist: [TODO.md § 8](../TODO.md).

### mr-jenk — Done

- ✅ Analysis of the project for CI/CD (2026-11-13): build/test commands, report formats, Docker deployment, gaps
- ✅ Proposed decisions ADR-012 … ADR-017 recorded
- ✅ Agreed (2026-11-13): Gitea + polling (ADR-013), Discord notifications (ADR-014), local-server deployment
- ✅ Root `README.md` restored from buy-01, with an mr-jenk section
- ✅ All open questions answered (2026-11-13): demo on our machine with a reproducible Jenkins, Jenkins in Docker
  (ADR-012), read-only Gitea token, multibranch (deploy only `main`), one environment first (ADR-016), real R2
  bucket, Vitest kept (ADR-017), admin per member + demo accounts, `#buy01-ci` channel
- ✅ ADR-015 rollback design accepted (2026-11-13): phase 0 complete, all mr-jenk ADRs Accepted
- ✅ Phase 2 + 3 (2026-11-14): `Jenkinsfile` + multibranch job `buy01`; a push to `main` started build #1 after
  31 s; SUCCESS in 2.8 min with 188 tests (backend unit, frontend Vitest, integration with Testcontainers)
- ✅ Phase 1 (2026-11-13): Jenkins 2.580.2 LTS in Docker (`jenkins/`), configured as code; two SSH agents
  (backend with Docker, frontend with Node 24.15.0); users and matrix permissions; credentials from secret files.
  Verified with curl (anonymous 403, roles, agents online, 0 executors on the controller)

### mr-jenk — Status

| Area | Status |
|---|---|
| Jenkins setup (Docker, plugins, JCasC) | ✅ phase 1 |
| Pipeline: checkout, build, backend + frontend tests, reports | ✅ 188 tests per build; compile error and failing test stop it (2026-11-14) |
| Automatic trigger on push | ✅ push → build after 31 s (branch scan, 2026-11-14) |
| Deployment + rollback | ✅ deploy (`main` #2, Newman 90/90) and automatic rollback (#3 → #2) |
| Notifications | ✅ Discord: deployed, rolled back, failed in *stage*, fixed |
| Permissions and secrets | ✅ roles + no anonymous access; credentials masked in the pipeline |
| Jenkinsfile review, audit answers, README setup | ✅ phase 7 (2026-11-14) |
| Dry run from a fresh clone | ✅ passed: new Jenkins, `main` #1 deployed, Newman 90/90 (2026-11-14) |

### mr-jenk — Known issues found in the analysis

- ~~The root `README.md` was empty (0 bytes)~~ — restored from buy-01 on 2026-11-13.
- Discord replaces the brief's "email or Slack" (ADR-014): explain it to the auditor.
- Compose images have no version tag, so there is no previous image to roll back to (ADR-015).
- The local Node.js is 22.22.0; the Angular CLI refuses it (needs ≥ 22.22.3). CI runs the frontend in Node 24.15.0.
- Frontend tests produce no JUnit XML yet; the brief hints Karma/Jasmine while the project uses Vitest (ADR-017).
- The repository is on Gitea (zone01): a webhook can't reach a Jenkins behind NAT; polling is the baseline (ADR-013).
- Jenkins' default port 8080 is the gateway's dev port; Jenkins uses 8090 (only on 127.0.0.1).
- Harmless warning on each Jenkins start: `User$AllUsers#scanAll … duplicates one seen earlier` (JCasC users).
- Fixed (2026-11-14): after `docker compose down` + `up` the agents had new SSH host keys and stayed offline; the
  host keys are now kept in volumes.
- Fixed (2026-11-14): `main` #10 smoke test hit a 503 from media-service right after deploy (Eureka delay); the wait
  before the smoke test now checks product-, media- and user-service.
- Fixed (2026-11-14): checkout retries, empty frontend JUnit file skipped, Pipeline Graph View shows skipped stages
  as skipped (the classic Stage View still paints them red — use the **Stages** view for the demo).
- The Jenkins deployment (`buy01-production`) and a manual `docker compose up` share container names and port 443:
  only one can run at a time.
- ~~Jenkins cloned the private zone01 repo with a team member's zone01 login (`gitea-login`)~~ — removed 2026-12-02:
  the source is the public GitHub repository, cloned without a credential (ADR-019).

---

## safe-zone — SonarQube code quality (started 2026-11-23)

Plan: [SAFE-ZONE.md](SAFE-ZONE.md). Requirements: [REQUIREMENTS.md § 6](REQUIREMENTS.md#6-safe-zone--code-quality-requirements-sonarqube).
Checklist: [TODO.md § 9](../TODO.md).

### safe-zone — Done

- ✅ Analysis of the project for the safe-zone brief and audit (2026-11-23); plan, requirements R-SQ-01 … R-SQ-12,
  audit S1 … S13 and proposed ADR-018 … ADR-022 documented. No code or configuration changed.
- ✅ GitHub is the main repository (2026-12-02, ADR-019): Jenkins scans `GiannisPap29/safe-zone` without a credential;
  the zone01 login (`gitea-login`) was removed from Jenkins.
- ✅ Phase 1 (2026-12-02): SonarQube Community Build 26.11 + PostgreSQL 18.7 in Docker (`sonarqube/`), configured by
  `setup.sh`: admin password replaced, sign-in required, private projects, team admins + read-only viewer, projects
  and project-scoped analysis tokens. Permission checks passed (anonymous 401, viewer 403 on every change).
- ✅ Phase 2 (2026-12-02): JaCoCo (backend, unit + integration merged) and Vitest coverage (frontend); first analysis:
  backend 1 bug, 3 vulnerabilities (CSRF), 12 % duplication; frontend 7 bugs (unhandled promises). Both gates "OK"
  because the default gate checks only new code (Q4).
- ✅ Phase 6 (2026-12-02, before phase 3): all 14 findings fixed or reviewed — CSRF kept (stateless JWT API) with a
  reviewed exception in the pom; record array equality, linear regexes, ignored navigation promises, a test
  assertion, an input label; 7 new backend tests. Both projects: 0 bugs, 0 vulnerabilities, 0 code smells, ratings A.
- 🟡 Phase 3 (2026-12-02): gate `safe-zone` (default); *Code analysis* stage (backend ∥ frontend) with
  `sonar.qualitygate.wait`; per-branch projects by the technical user `jenkins-ci`, cleaned up by `main` builds;
  Jenkins plugin `sonar` 2.19.1, 3 token credentials, agents on the SonarQube network. A planted bug fails the gate.
  Nightly analysis of `main` at 02:00 (2026-12-09, no deploy): first run after the merge.

### safe-zone — Status

| Area | Status |
|---|---|
| SonarQube in Docker, configured, secured | ✅ phase 1 (2026-12-02) |
| Coverage reports (JaCoCo, Vitest lcov) | ✅ phase 2: backend 86 %, frontend 90 % (2026-12-02) |
| Analysis + quality gate in Jenkins (fails the build) | ✅ `main` #15 green + deployed; `sonar-gate-check` #2 red at Frontend analysis (planted bug), nothing deployed (2026-12-03); `main` #16 deleted the branch's projects (2026-12-09) |
| GitHub integration (analysis on every push) | ✅ phase 4 (2026-12-09): every push runs the check `jenkins` on GitHub (self-hosted runner → Jenkins); first push green, Jenkins started 15 s after it |
| Review and approval process | 🟡 phase 5: `main` protected (2026-12-09), direct pushes refused; demo PR once `aandrik23` accepts the invitation |
| Issues fixed and committed | ✅ phase 6: 0 issues in both projects (2026-12-02) |
| Bonus: notifications, IDE | ❌ phase 7, needs Q7 |
| One entry point, set-up from a fresh clone | 🟡 phase 8: `stack.sh` + README section (2026-12-09); dry run from a real fresh clone left |
| Audit answers and demo script | ✅ phase 8: [AUDIT-ANSWERS → safe-zone](AUDIT-ANSWERS.md#safe-zone--sonarqube-audit) (2026-12-09) |

### safe-zone — Known issues found in the analysis

- ~~The brief names GitHub; the repository is on zone01 Gitea~~ — 2026-12-02: GitHub is the main repository (ADR-019).
- SonarQube Community Build analyses only the main branch (no PR analysis or decoration); PRs need their own
  throw-away project keys (ADR-020).
- ~~No coverage reports yet~~ — JaCoCo and Vitest coverage added (phase 2).
- The default quality gate checks only new code, so the first analysis passed despite 3 vulnerabilities and 8 bugs → custom `safe-zone` gate in phase 3 (Q4 agreed).
- Backend duplication 11.8 % is by design (no shared code between services, ADR-003/ADR-004); the gate checks duplication on new code only.
- gateway and discovery have no tests: their code counts as uncovered.
- An empty `~/.docker/config.json` breaks Testcontainers locally (see DEVELOPMENT.md).
- Jenkins needs SonarQube's Docker network: start SonarQube (`./sonarqube/setup.sh`) **before** Jenkins.
- Start order: SonarQube → Jenkins → GitHub runner (each joins the previous one's Docker network).
- `casc.yaml` is baked into the Jenkins image: after changing it, `docker compose -f jenkins/docker-compose.yml up -d --build`.
- `jenkins/secrets/viewer_password` was empty and got a new random password on 2026-12-09 (read it from the file).
- Keep a test branch on GitHub until Jenkins has built it (scan every 2 minutes), and keep the machine awake during a
  build: a sleep stalled `sonar-gate-check` #1 for 34 minutes and broke its GitHub fetch.
- `java` is not on `agent-frontend`'s PATH (only `JAVA_HOME`); the frontend analysis adds it.
- ~~The Jenkins job and the README point at the old repository `aandriko/mr-jenk.git`~~ — now GitHub (2026-12-02).
- RAM is tight (SonarQube + Elasticsearch ~2 GB on top of the app and Jenkins): stop unrelated containers.
- ~~Branch protection on private GitHub repositories may need GitHub Pro~~ — the repo is public.
- Port 5432 is in use on the host: PostgreSQL for SonarQube must not be published (it isn't).
- SonarQube's default permissions are too open (every signed-in user can analyse, create projects, change issues and
  review hotspots); `setup.sh` removes them — don't re-grant them in the UI.
