# TODO — remaining work

Everything still to do before the project is complete. Requirement IDs (`R-…`) refer to
[docs/REQUIREMENTS.md](docs/REQUIREMENTS.md); decisions (`ADR-…`) to [docs/DECISIONS.md](docs/DECISIONS.md).
Each item is discussed before it's built (see [CLAUDE.md](CLAUDE.md)).

**Done so far:** discovery, gateway, user-service, product-service, media-service (with Cloudflare R2 and Kafka),
and the Angular marketplace, including authentication, seller product/image management and profile/avatar editing.
Backend flows and seller avatar upload have been checked manually; the complete UI audit is still pending.

## Work log

### 2026-10-22 — Andreas

- Added "My Profile" to the navigation for signed-in clients and sellers.
- Added profile service tests for `GET /api/me` and name/avatar updates through `PUT /api/me`.
- Added Profile page tests for loading account details, rejecting blank names, trimming names before saving,
  hiding avatar controls from clients, rejecting invalid/oversized files, uploading avatars and retrying a failed
  profile update without uploading the same image again.
- Added a direct `MediaService.uploadAvatar()` HTTP test: multipart file, no `productId`, browser-managed
  content type and the returned media URL.
- Verified 56 frontend tests with Node.js 24.15.0; the production build passed before this test-only update.
- Closed the avatar association gap: uploads record `uploadedBy` from JWT `sub`; Media Service exposes a
  seller-only validation endpoint; User Service forwards the seller JWT and validates existence, avatar type
  and ownership before changing any profile fields. Invalid associations return 404, validation outages 503.
- Added HTTP-client, service and integration tests, including real load-balanced HTTP token relay and
  database checks proving rejected requests do not save partial profile changes. All 114 backend tests passed
  (111 in the full reactor run plus 3 additional HTTP integration tests); compiled for Java 21, run on IntelliJ's
  Java 25 runtime because the temporary Maven/Java 21 image download stalled. No real R2 uploads or live
  application database changes were made by these tests.
- Updated the API, data model, architecture, roadmap and audit report. Existing avatars remain readable;
  legacy avatars without uploader metadata must be re-uploaded before being linked again.
- Remaining: complete UI end-to-end/mobile checks,
  refresh the requirements checklist and repeat the full Docker audit.

### 2026-10-19 — Andreas

- Added the authenticated `/profile` page, profile loading and validated name editing.
- Added seller avatar selection, preview, cancel, file type/2 MB validation and upload through Media Service,
  followed by `PUT /api/me` to save the returned image URL.
- Added upload progress/error feedback and reuse of an uploaded URL when profile linking needs a retry.
- Manually verified name editing and real avatar upload after configuring private R2 values in the git-ignored `.env`.
- Production build passed; merged in PR #9. Tests and the navigation link were left for the next session.

### 2026-10-12 — Andreas

- Reviewed the changes merged in PRs #2 and #3 and verified the complete Maven reactor with `mvn test`:
  all six modules build successfully, but there are no automated tests yet.
- Created the local, git-ignored `.env` from `.env.example` and configured a new shared JWT secret.
- Started MongoDB, discovery, user-service, product-service and gateway locally.
- Manually verified through the gateway:
  - public `GET /api/products` returns `200`;
  - seller login returns `200` and a fresh JWT;
  - authenticated seller `POST /api/products` returns `201` and persists the product.
- Added `spring-boot-starter-actuator` to discovery and verified
  `GET http://localhost:8761/actuator/health` returns `{"status":"UP"}`.
- Added a new root `docker-compose.yml` defining separate `mongo-users`, `mongo-products` and `mongo-media`
  containers (MongoDB 8.2), persistent volumes and health checks.
- Updated `.env.example` and the local `.env` with ports 27017, 27018 and 27019 for the three databases.
- Preserved the existing `ecommerce-platform/docker-compose.yml` and its Docker volume; stopped its old single
  MongoDB container without deleting any data.
- **Stopping point:** the three new MongoDB containers have not been started or verified yet. Media Service/R2
  setup was intentionally postponed because the Cloudflare R2 credentials are not currently available.

---

## 1. Docker Compose (ADR-001, ADR-004) — R-ARC-08

- [x] `docker-compose.yml` at the repo root; remove `ecommerce-platform/docker-compose.yml`
- [x] One Dockerfile per service (multi-stage: Maven build → JRE 21 runtime image)
- [x] Three MongoDB containers: `mongo-users`, `mongo-products`, `mongo-media`, with **`mongo:8.2`**
      (`8.0` doesn't start on Linux kernel 6.19+) and a named volume each
- [x] `kafka` container (KRaft, single broker, ADR-006)
- [x] Pass `EUREKA_URL`, `*_MONGODB_URI`, `KAFKA_BOOTSTRAP_SERVERS`, `JWT_SECRET`, `R2_*` from `.env`
      (Mongo URIs built from `MONGO_ROOT_USERNAME` / `MONGO_ROOT_PASSWORD`)
- [x] MongoDB credentials from `.env`, not hard-coded `admin:admin` (R-SEC-07)
- [x] Healthchecks and `depends_on` so services start in the right order
- [x] Eureka inside Docker: services register with a reachable address (e.g. `eureka.instance.prefer-ip-address`)
- [x] No published ports except nginx (443) (ADR-003, ADR-008); local-dev ports are in `docker-compose.dev.yml`
- [x] Discuss the `.env` values each container needs and document them in `.env.example`

## 2. HTTPS & nginx (ADR-008) — R-SEC-01

- [x] `nginx` container (`nginx/`): forwards `/api/**` to the gateway and serves the Angular build (Section 7)
- [x] Self-signed certificate (generated on first start into the `nginx_certs` volume, never committed); only
      port 443 published
- [x] Redirect HTTP to HTTPS (or document that only 443 is used): only 443, documented in the README

## 3. Testing

### Unit tests (JUnit 5 + Mockito)
- [x] user-service: `AuthService` (register, duplicate email, login), `UserService` (profile, avatar rules),
      `JwtService` (claims, expiry), `MediaClient` (JWT relay, exact 204 contract, errors/timeouts) — 25 tests
- [x] product-service: `ProductService` (ownership → 404, create uses token's userId), `ProductEventPublisher`
      (Kafka failure doesn't throw) — 12 tests
- [x] media-service: `ImageValidator` (each format, renamed/empty/SVG files), `MediaService` (ownership, avatar
      validation/delete rules, legacy avatars, product cleanup), `ProductDeletedListener` (malformed events ignored) — 37 tests
- [x] Angular: services, guards, interceptor, form validation and profile/avatar flows — 56 tests pass
      with Node.js 24.15.0
- [x] Direct HTTP test for `MediaService.uploadAvatar()`: multipart file, no `productId`, returned media URL

### Integration tests (`@SpringBootTest` + MockMvc + Testcontainers)
- [x] Each service against a real MongoDB container: endpoints, status codes, JSON error bodies
- [x] Security: no token → 401, wrong role → 403, other seller → 404
- [x] Kafka (2026-10-25): `PRODUCT_CREATED` (audit log in media-service); `IMAGE_UPLOADED` / `IMAGE_DELETED`
      from media-service keep `Product.imageUrls` in sync (unit + integration tests on both sides)
- [x] Kafka: `PRODUCT_DELETED` published by product-service and consumed by media-service (each side tested
      against a real Kafka container)
- [x] media-service storage against an S3-compatible test container (e.g. Adobe S3Mock)
- [x] User Service's real load-balanced HTTP calls relay the JWT; rejected/unavailable validation prevents saving
- 40 integration tests: user-service 15 (12 MongoDB + 3 HTTP wiring), product-service 10, media-service 15

### End-to-end tests
- [ ] Choose the tool (e.g. Playwright for the UI; Newman for API flows)
- [ ] Flows against the full Docker Compose stack: sign up (client and seller), sign in, seller creates a product
      and uploads images, client browses, seller deletes the product → its images are gone
- [ ] Error flows: existing email, invalid file type, file over 2 MB, forbidden actions

## 4. Postman

- [x] Collection `postman/buy-01.postman_collection.json`: every endpoint, grouped by service, with example
      bodies; the login request saves the token into a variable automatically
- [x] Negative requests: 400 / 401 / 403 / 404 / 409 cases for the audit
- [x] Environments in `postman/`: `local` (gateway on `http://localhost:8080`) and `docker`
      (`https://localhost`, self-signed certificate)
- [x] No secrets in the exported files
- 43 requests, 90 assertions; passes with Newman on both environments (2026-10-25) (see [postman/README.md](postman/README.md))

## 5. Backend leftovers

- [x] Avatar association verifies uploader, existence and avatar type before any profile mutation;
      gateway and media validation endpoint enforce SELLER, with no client-supplied owner ID
- [x] user-service: JSON 401/403 from the security filters, like product-service and media-service
- [x] *(optional)* Rate limiting at the gateway for auth and media endpoints (R-SEC-06): in nginx, per IP;
      login/register 10/min, uploads 30/min, each with a burst of 20; over the limit → JSON 429
- [x] *(optional)* Maven Wrapper `mvnw` (ADR-002): Maven 3.9.11, the same as the Docker build

## 6. Documentation & audit

- [x] README: run everything with Docker Compose, step by step (R-ARC-09)
- [x] README: how the auditor provides the Cloudflare R2 values (ADR-005)
- [x] README: how to run the tests and import the Postman files
- [x] Final pass over [docs/REQUIREMENTS.md](docs/REQUIREMENTS.md): audit questions A1–A9 — backend ones ✅;
      A1 (web pages), A5, A8 and the UI parts of A3/A9 wait for the frontend
- [x] Audit dry run (2026-10-14, backend): copy of the repo without `.env`/`target/`, `.env` filled only from the
      README, `docker compose build --no-cache` (67 s) + `up --wait` (54 s), all 10 containers healthy;
      A1 health endpoints UP; Postman 42 requests / 85 assertions pass; A6 BCrypt hashes in MongoDB, TLS 1.3 (1.1
      refused), only 443 published, no secrets in the images; A9 2.5 MB upload → JSON 400, no 5xx in the logs
- [x] UI walk-through with the frontend (2026-10-25, Playwright script against https://localhost; working copy,
      not a fresh clone): 19/19 steps pass — A1 pages open; A3 seller vs client (seller links hidden, `/seller/**`
      blocked for clients, no avatar for clients, `/profile` needs sign-in); A5 sign-up → sign-in, create product,
      image upload with preview and cover, My images, listing with image (`imageUrls`), avatar, delete; A9 existing
      email, wrong password, form errors, SVG and > 2 MB refused in the browser, fake PNG refused by the server.
      No 5xx in the logs
- [ ] Refresh `docs/REQUIREMENTS.md` and the roadmap to reflect the completed frontend/profile work;
      mark UI audit results only after verification

## 7. Frontend — Angular (ADR-009) — R-FE-01…15 (last)

- [x] Create `frontend/` (standalone components, feature folders, Angular Material) — PR #6 (Andreas): Angular 22,
      home page, `core/` + `pages/`; Angular Material 22 added afterwards (violet theme, matches the design)
- [x] Sign-in page; sign-up page with role selection (R-FE-01, R-FE-02): Material forms, inline errors, server
      errors (401 / 409 / 429) in an alert, design and motion from [docs/DESIGN.md](docs/DESIGN.md)
- [x] Keep the session: token in `localStorage`, restored on reload, dropped when expired; sign out; the nav shows
      the email and role
- [x] Public product listing, grid or list, with product images (R-FE-07): first image of each product
      (`GET /api/media/images?productId=`), the product's initial when it has none
- [x] Seller dashboard: create, edit and delete own products (`GET /api/products?userId=`) (R-FE-04):
      `/seller/products` (list, edit, delete with confirmation), `/seller/products/new` and `/:id/edit` (form);
      sellers only (`roleGuard`); "My products" in the nav for sellers
- [x] Attach images to products with preview and remove (R-FE-05): "Images" section on the product's edit page
      (a new product opens its edit page right after it's created)
- [x] Media management view (R-FE-08): `/seller/media` ("My images" in the nav for sellers) — every product of
      the seller with its images; upload with preview, remove
- [x] Product listing and "My products" show the cover from `product.imageUrls` (one request instead of one per
      product)
- [x] Profile page at `/profile`, protected by `authGuard`: load account details and update the name;
      "My Profile" navigation link for signed-in users
- [x] Seller avatar upload/update: preview, validate, upload, then `PUT /api/me` (R-FE-03);
      real R2 upload verified manually; retry reuses the uploaded URL when profile linking fails
- [x] Reactive Forms with inline validation messages (price > 0, required fields) (R-FE-06, R-FE-12)
- [x] Check file type (JPEG/PNG/GIF/WEBP) and size (≤ 2 MB) in the UI before uploading (R-FE-09)
- [x] Route guards: `AuthGuard`, `RoleGuard` (R-FE-10) — `authGuard`, `roleGuard(...)`, `guestGuard` (sign-in/up); applied to seller pages when they exist
- [x] HTTP interceptor: attach the token; handle 401 (to sign-in) and 403 (R-FE-11) — 401 signs out and returns after sign-in; 403 shows a snackbar
- [x] Snackbar for upload failures, oversized files and forbidden actions (R-FE-14)
- [x] Responsive layout (R-FE-13): all 9 pages checked at 375 px and 768 px, no horizontal scroll; on phones the
      nav links move to their own row and wrap
- [x] Serve the Angular build from nginx: Node 24 build stage in `nginx/Dockerfile` (context = repo root), SPA
      fallback so routes work on reload, `index.html` not cached, hashed JS/CSS cached for a year

---

## 8. mr-jenk — Jenkins CI/CD (ADR-012 … ADR-017) — R-CI-01…13 (no bonus)

Plan and reasoning: [docs/MR-JENK.md](docs/MR-JENK.md). Each item is discussed before it's built.

### Work log

#### 2026-11-13 — mr-jenk analysis

- Analysed the project for the Jenkins brief and audit: Maven Wrapper build, ~113 backend `@Test` methods
  (unit + Testcontainers) with Surefire XML, 59 Vitest frontend tests (no JUnit XML yet), 10-container Docker
  Compose stack with health checks, Postman collection usable as a post-deploy smoke test.
- Found: empty root `README.md`; untagged images (no rollback target); fixed container names; Gitea remote
  behind which webhooks can't reach a local Jenkins; local Node 22.22.0 too old for the Angular CLI.
- Documented the plan (docs/MR-JENK.md), requirements R-CI-01…15 and audit J1…J12, proposed ADR-012 … ADR-017.
  No code or configuration was changed.
- Restored the root `README.md` from buy-01 and added an mr-jenk section.
- Agreed: Gitea (zone01) with polling instead of GitHub, deployment on a local server, Discord notifications.
  Open questions Q1 … Q9 listed in docs/MR-JENK.md § 11.
- Team agreed with every recommendation for Q1 … Q9: ADR-012, ADR-016 and ADR-017 Accepted; multibranch with
  deploy only from `main`; one environment first. Only the ADR-015 rollback design is left to agree.
  Implementation not started.
- ADR-015 rollback design accepted: phase 0 complete.
- **Phase 1 built and verified:** `jenkins/` with the controller (Jenkins 2.580.2 LTS, 13 pinned plugins, JCasC),
  two SSH agents and `setup.sh` (random passwords, agent SSH key, placeholders for the Gitea token and the Discord
  webhook, all in the git-ignored `jenkins/secrets/`). Checked: anonymous 403, no sign-up, admins can manage,
  developer/viewer can't, both agents online, controller 0 executors, 4 credentials, only 127.0.0.1:8090 published.
  `.gitignore` now ignores `jenkins/secrets/`. No pipeline job yet (phase 2).

#### 2026-11-14 — mr-jenk

- zone01's Gitea doesn't let students create access tokens. GitHub was considered and rejected (two remotes,
  still polling).
- First conclusion "the repo can be cloned anonymously" was **wrong** (the check used the saved git login). The
  repo is private and zone01 has no SSH, so no deploy key either. Jenkins uses a zone01 login instead:
  credential `gitea-login` (`GITEA_USERNAME` + `jenkins/secrets/gitea_password`). ADR-013 correction.
- Verified: `git ls-remote` of `main` works with only the secret file (no saved login, no VS Code helper) and
  from inside `agent-backend`; Jenkins lists `gitea-login` as `gpapadopoulos/******`; both agents online.
- Admin accounts set to `gpapadopoulos` and `aandriko`.
- **Phase 2 written:** root `Jenkinsfile` (declarative, `agent none`; parallel Backend unit tests on `maven` and
  Frontend tests + build on `node`, then Integration tests on `docker`; JUnit reports per stage; 30 builds kept,
  45 min timeout, no concurrent builds, fail fast) and the multibranch job `buy01` in `casc.yaml` (Job DSL, Git
  source with `gitea-login`, scan every 2 minutes). Validated with Jenkins' linter; the first scan reached zone01
  and found `main` without a `Jenkinsfile` (not pushed yet). `.gitignore`: `test-results/`.
- **First run after the push:** started automatically 31 s after the push (branch scan); build #1 SUCCESS, 2.8 min,
  188 tests (backend unit 86, frontend 59, integration 43), 0 failures; Testcontainers works from inside the agent.
- Jenkins passwords changed by the team (the 4 files in `jenkins/secrets/`); restart + login check OK.
- **Phase 4 written:** compose images tagged `${IMAGE_TAG:-latest}`; `Jenkinsfile` stages Docker images, Deploy,
  Smoke test, Promote (main only) with automatic rollback to `:stable` (or `compose down` when there is no stable
  build yet); app health wait and Newman 6.2.1 run in throw-away `node:24.15.0` containers on the host network.
  Linted OK; wait helper and `:stable` lookup dry-tested.
- **First deployment:** `main` #2 (push-triggered) SUCCESS in 5.5 min — all 8 stages green, 10 containers healthy,
  Newman 90/90 assertions, images `:2` promoted to `:stable`; https://localhost answers 200.
- **Rollback demonstrated:** Replay of #2 with a smoke test that fails on purpose → #3 FAILURE, "deploy #3 failed,
  rolled back to #2"; containers back on `:stable`, app 200. Fixed before the test: the stable build number now
  comes from a `:stable-<build>` marker tag (image IDs are identical for identical code); `:stable-2` added by hand.
- **Phase 5:** Discord webhook from the team (test message 204); `notifyDiscord()` in the pipeline `post`. #4 (push)
  deployed with the marker fix (`:stable-4`); Jenkins restarted to load the webhook; Replay #5 → deployed + Discord
  message; Replay #6 with a failing smoke test → "deploy #6 failed, rolled back to #5" + Discord message.
- `main` #7 (push of phase 5): all tests green, then **Docker images** failed on a one-off DNS error
  (`Could not resolve host: platform.zone01.gr`) during the stage's checkout; nothing deployed, ❌ message sent.
- **Failure checks** on branch `ci-failure-check` (pushed step by step, scan started by hand each time):
  #1 compile error → FAILURE at Backend; #2 failing test → FAILURE at Backend, 1 failed test; #3 → SUCCESS,
  deploy stages skipped by the `main` rule. A first attempt with all pushes inside one scan interval was never built.
- **Bonus dropped** (team decision): no build parameters, no staging environment, no manual rollback by
  parameter; phase 6 removed, ADR-016 withdrawn, bonus rows removed from REQUIREMENTS. The two agents stay (ADR-012).
- **Fixes from the checks:** checkout with retries in every stage (no default checkout), empty single-file JUnit
  reports skipped, Pipeline Graph View plugin added (skipped stages shown as skipped). Linted OK; plugin active.
- **`main` #10 failed** (smoke test: media-service 503, the gateway didn't see it in Eureka yet) and rolled back
  to #9 by itself. Fix: the wait before the smoke test checks product-, media- and user-service through nginx;
  `main` #11 SUCCESS.
- **Dry run from a fresh clone** (`8ce30ef`): README steps, Jenkins with new empty volumes (Compose project
  `buy01-jenkins-dryrun`): no wizard, anonymous 403, agents online, 4 credentials, `main` #1 SUCCESS with deploy and
  Newman 90/90, Discord message. Dry-run stack removed, team Jenkins restored (MR-JENK § 20).
- **Found by the dry run:** after `down` + `up` the agents got new SSH host keys and Jenkins refused them (agents
  offline, `main` #12 waiting). Fix: `/etc/ssh` of each agent in a named volume; fingerprints same after `down` + `up`.

### Phase 0 — Decisions and prerequisites
- [x] Restore the root `README.md` (content from buy-01) and add an mr-jenk section (2026-11-13)
- [x] ADR-013 trigger: Gitea + poll every 2 minutes (2026-11-13)
- [x] ADR-014 notifications: Discord webhook (2026-11-13)
- [x] Deployment target: local server (2026-11-13)
- [x] Answer the open questions Q1 … Q9 in [docs/MR-JENK.md § 11](docs/MR-JENK.md) (2026-11-13: all recommendations)
- [x] ADR-012 (Jenkins in Docker, agents, security), ADR-016 (one environment first), ADR-017 (keep Vitest) Accepted
- [x] ADR-015 rollback design (image tags `:<build>` / `:stable`, automatic rollback) Accepted (2026-11-13)

### Phase 1 — Jenkins (R-CI-01, R-CI-10, R-CI-11)
- [x] `jenkins/` folder: controller `Dockerfile` (`jenkins/jenkins:2.580.2-lts-jdk21`), `plugins.txt` (pinned),
      `casc.yaml`, `docker-compose.yml` (UI on `127.0.0.1:8090`), `setup.sh`, `.env.example`, README (2026-11-13)
- [x] Two SSH agents: `agent-backend` (JDK 21 + Docker CLI/Compose + host socket) and `agent-frontend`
      (Node 24.15.0); both online
- [x] Users and matrix permissions: one `admin` per team member, demo `developer` and `viewer`; no anonymous
      access, no sign-up; passwords from secrets, not in `casc.yaml` (verified with curl: 403 / 404 / 401 / 200)
- [x] Credentials: `buy01-env` secret file, `discord-webhook` (secret text), `agent-ssh-key`;
      documented in [jenkins/README.md](jenkins/README.md). `gitea-token` replaced by `gitea-login` (2026-11-14, zone01 login)
- [x] Team: real admin user names in `jenkins/.env` (gpapadopoulos, aandriko)
- [x] Team: `GITEA_USERNAME` (gpapadopoulos) in `jenkins/.env` + zone01 password in `jenkins/secrets/gitea_password` (2026-11-14)
- [x] Team: Discord webhook URL in `jenkins/secrets/discord_webhook` (2026-11-14)
- [x] Controller with 0 executors

### Phase 2 — Pipeline: build and tests (R-CI-02, R-CI-04…06, R-CI-12, R-CI-13)
- [x] `Jenkinsfile` (declarative) at the repo root; **Multibranch Pipeline** job `buy01` created by JCasC + Job DSL
      (2026-11-14; Jenkins' declarative linter: "successfully validated"; the job's first scan reached zone01)
- [ ] Every branch builds and tests; image/deploy/smoke/promote stages only on `main`
- [x] Backend: unit tests (`clean package`), then integration tests (Testcontainers) on the Docker agent — written
- [x] Frontend: `npm ci`, `ng test --watch=false --reporters=junit --reporters=default --output-file=…`, `ng build` — written
- [x] `junit` in each stage's `post { always }`; build discarder keeps 30 builds; no jar archiving (size)
- [x] **First real run** (2026-11-14): `main` build #1 SUCCESS in 2.8 min — Backend 111 s ∥ Frontend 37 s, then
      Integration tests 54 s (Testcontainers from `agent-backend` works); 188 tests, 0 failed, reports in Jenkins
- [x] Check: a broken compile and a failing test each stop the pipeline (branch `ci-failure-check`, 2026-11-14):
      #1 compile error → Backend FAILED, Frontend aborted, rest skipped; #2 failing test → Backend FAILED (1 failed),
      rest skipped; #3 fixed → SUCCESS, deploy stages skipped (not `main`)

### Phase 3 — Trigger (R-CI-03)
- [x] ~~Read-only Gitea access token~~ / ~~deploy key~~ — not possible on zone01 (no tokens, no SSH)
- [x] HTTPS checkout with the `gitea-login` credential (zone01 login); clone tested from `agent-backend` (2026-11-14)
- [ ] Checkout by the real pipeline job (phase 2)
- [x] Multibranch periodic scan every 2 minutes (`periodicFolderTrigger`, configured in `casc.yaml`)
- [x] A push starts a build: commit `6ea0698` pushed 06:34:50, build #1 started 06:35:21 by "Branch indexing" (31 s)
- [x] A new branch gets its own build (`ci-failure-check` #1, "Branch indexing")

### Phase 4 — Deployment and rollback (R-CI-07, R-CI-08)
- [x] `docker-compose.yml`: `image: buy01-<service>:${IMAGE_TAG:-latest}` for the 6 built images (2026-11-14)
- [x] `Jenkinsfile` (main only): Docker images `:<build>` → Deploy (`up -d --wait`) → Smoke test (Newman) → Promote
      `:stable`; rollback in `post { failure }` of Deploy and Smoke test — written + validated, not run yet
- [x] Deploy with `docker compose up -d --wait` (one environment, `buy01-production`, real R2 bucket); wait for
      the gateway; Newman smoke test with JUnit output — `main` #2 SUCCESS: 90/90 assertions, "deployed #2 (now :stable)"
- [x] Success → tag `:stable` (#2)
- [x] Failure → redeploy `:stable`, re-check: Replay #3 (smoke test failed on purpose) → "deploy #3 failed, rolled
      back to #2", app healthy on `:stable` (2026-11-14). Notification: phase 5
- [x] Check: a runtime-only break triggers the rollback and the previous version keeps working (Replay #3)

### Phase 5 — Notifications (R-CI-09)
- [x] Discord: channel + webhook created by the team, stored as the `discord-webhook` credential; direct test
      message delivered (HTTP 204), 2026-11-14
- [x] `Jenkinsfile` `post { always { notifyDiscord() } }` (Discord Notifier `discordSend`): title with ✅/❌/⚠️/⏹,
      colour by result, failed stage, commit, test totals, deployment line (deployed / rolled back / not deployed),
      duration, build link — written + validated
- [x] Check: deployed (#5) and rollback (#6) messages sent to Discord (2026-11-14)
- [x] Check: ❌ "failed in Backend" (#1, #2) and "passed — fixed" (#3) messages sent (2026-11-14)
- [x] Fix: `recordTests()` skips a single report file that is missing or empty (the fake `junit.xml.[empty]` failure)
- [x] Fix: `skipDefaultCheckout()` + `checkoutCode()` in each stage: `checkout scm` with 3 attempts, 10 s apart;
      Promote no longer checks out (only re-tags images)
- [x] Pipeline Graph View plugin `1053.v9df19e6ceed2` (pinned): build page → **Stages**; `ci-failure-check` #1 shows
      Integration tests … Promote as *skipped* (Stage View paints them red)
- [x] Fixes pushed: `main` #8 SUCCESS (5.6 min), "deployed #8 (now :stable)", 278 tests (188 + 90 Newman
      assertions), 6 checkouts, Discord "deployed — fixed"; image cleanup keeps builds 3–6, 8 + `:stable`

### Phase 7 — Audit
- [x] Jenkinsfile review (MR-JENK § 18); fixed: the smoke test's workspace volume is now looked up, not hard-coded
- [x] README (start Jenkins step by step, where to look) and AUDIT-ANSWERS (J1 … J10 answers + demo script)
- [x] README: "mr-jenk — Set up from a fresh clone": every file and value (`.env`, `jenkins/.env`, `jenkins/secrets/*`),
      what `setup.sh` generates (passwords, agent SSH key — no own SSH key needed), checks before starting
- [x] Dry run from a fresh clone: J1…J10 in [docs/REQUIREMENTS.md § 5](docs/REQUIREMENTS.md) — passed
      2026-11-14 ([MR-JENK § 20](docs/MR-JENK.md))

---

## 9. safe-zone — SonarQube code quality (ADR-018 … ADR-022) — R-SQ-01…12

Plan and reasoning: [docs/SAFE-ZONE.md](docs/SAFE-ZONE.md). Each item is discussed before it's built.

### Work log

#### 2026-11-23 — safe-zone analysis

- Analysed the project for the safe-zone brief and audit: existing Jenkins pipeline (where analysis + quality gate
  fit), backend/frontend test setup, Git hosting, host resources, Jenkins job configuration.
- Found: brief requires GitHub but the repo is on zone01; Community Build analyses only `main`; no coverage
  reports; Jenkins job and README still point at `aandriko/mr-jenk.git`; RAM tight; port 5432 taken.
- Documented the plan (docs/SAFE-ZONE.md), requirements R-SQ-01…12 and audit S1…S13, proposed ADR-018 … ADR-022.
  Open questions Q1 … Q8 in docs/SAFE-ZONE.md § 13. **No code or configuration was changed.**

#### 2026-12-02 — safe-zone phase 0

- Q1: staying on zone01 only was considered, then dropped because the audit asks for a GitHub repository.
  **GitHub is the main repository** (option A, ADR-019 Accepted): https://github.com/GiannisPap29/safe-zone (public).
- Git history checked before the first public push: no secret file ever committed, only `.env.example` placeholders.
- Jenkins job `buy01` (`casc.yaml`) now scans the GitHub repository without a credential; README clone step updated.
  Not yet run in Jenkins (the repository on GitHub is still empty).
- Removed the `gitea-login` credential (zone01 password) from Jenkins: casc, compose, `setup.sh`, READMEs.
- **Phase 1 built and verified:** `sonarqube/` (SonarQube Community Build 26.11 + PostgreSQL 18.7, `setup.sh` via
  the Web API). Found and fixed: SonarQube's default permissions let any signed-in user analyse, create projects,
  change issues and review hotspots; project tokens need *Execute Analysis* per project. Details: SAFE-ZONE § 14.
- **Phase 2 built and verified:** JaCoCo in the root pom (unit + integration merged: user-service 57 % → 96 % lines),
  Vitest coverage (88.7 % lines), `frontend/sonar-project.properties`; first analysis of both projects: backend
  3 vulnerabilities (CSRF disabled), 1 bug, 12 % duplication; frontend 7 bugs (unhandled promises). Gates "OK"
  because the default gate checks only new code → Q4. Details: SAFE-ZONE § 15.
- Q4 agreed: custom gate `safe-zone` (all code: no bugs / vulnerabilities, hotspots reviewed; new code: Sonar way);
  findings fixed first, then the gate in Jenkins.
- **Phase 6 done:** 13 findings fixed, CSRF ×3 reviewed as safe (stateless JWT in the Authorization header) and kept
  with a comment + a scoped rule exception in the root pom; duplication kept by design (ADR-003/004). 7 new backend
  tests. Re-analysis: both projects 0 issues, ratings A. Details: SAFE-ZONE § 16.
- Q3 agreed: one throw-away SonarQube project per non-`main` branch.
- **Phase 3 built:** gate `safe-zone` (7 conditions, default), technical user `jenkins-ci`, Jenkins plugin `sonar`
  2.19.1 + 3 token credentials, agents on the SonarQube network, *Code analysis* stage with `qualitygate.wait`.
  Checked by hand: a planted bug fails the gate (scanner exit 3); npm scanner on the agent passes; clean-up deletes
  stale branch projects and keeps live ones; `jenkins-ci` can't delete `main`'s project; linter OK. Found: `java` not
  on `agent-frontend`'s PATH. Real pipeline run after the push. Details: SAFE-ZONE § 17.

#### 2026-12-09 — safe-zone phases 3 (end) and 4

- `sonar-gate-check` #2: planted sort bug → Frontend analysis failed on the gate, nothing deployed (#1 invalid: the
  machine slept). `main` #16 deleted the branch's SonarQube projects. Phase 3 done (nightly run left).
- Q5 agreed: option A. **Phase 4 built:** Jenkins account `github-actions`, `github-runner/` (runner online),
  workflow `jenkins`; tested in the container for a green and a red build. Found: `casc.yaml` changes need
  `--build`; runner uid 1001 can't read uid-1000 secret files (fixed with sudo); `viewer_password` was empty and was
  regenerated. Details: SAFE-ZONE § 18.

### Phase 0 — Decisions and prerequisites
- [x] Q1 source host: GitHub main, zone01 for submission (ADR-019 Accepted, 2026-12-02)
- [x] Q2 visibility: public (2026-12-02)
- [x] Point the Jenkins job (`casc.yaml`) and the README clone step at GitHub (2026-12-02)
- [x] Team: first push of `main` to GitHub; add `aandriko` as a collaborator
- [ ] Restart Jenkins and check that the scan finds `main` on GitHub and builds it
- [x] Removed the `gitea-login` credential: `casc.yaml`, compose secret + env, `setup.sh`, `.env.example`, both READMEs (2026-12-02)
- [ ] Answer Q3 … Q8 ([docs/SAFE-ZONE.md § 13](docs/SAFE-ZONE.md)); ADR-018, ADR-020 … ADR-022 Accepted

### Phase 1 — SonarQube in Docker (R-SQ-01, R-SQ-02, R-SQ-08)
- [x] `sonarqube/`: `docker-compose.yml` (`sonarqube:26.11.0.134175-community` + `postgres:18.7-alpine`,
      `127.0.0.1:9000`, network `safe-zone-sonarqube` for Jenkins), `.env.example`, README; secrets in git-ignored
      `sonarqube/secrets/` (2026-12-02)
- [x] `setup.sh` (idempotent): admin password, force authentication, private projects, `sonar-users` read only,
      team admins + `viewer`, projects, one analysis token per project. Quality gate → phase 2/3, webhook → phase 3
- [x] Checks: anonymous 401, `viewer` 403 on settings / projects / tokens, token can't read the other project,
      only `127.0.0.1:9000` published, data kept after `down` + `up`; memory ~2 GB (SAFE-ZONE § 14)
- [x] Check after the first analysis: `viewer` can't change an issue (403); a token can't analyse the other project

### Phase 2 — Coverage and first analysis (R-SQ-02, R-SQ-09)
- [x] JaCoCo XML for unit + integration tests (backend), merged across the two Maven runs (2026-12-02)
- [x] Vitest coverage `lcov` (frontend): `@vitest/coverage-v8` 4.1.11, `coverageReporters` in `angular.json`
- [x] First analysis of `safe-zone-backend` and `safe-zone-frontend` (SAFE-ZONE § 15); findings → phase 6

### Phase 3 — Jenkins (R-SQ-04, R-SQ-05, R-SQ-06)
- [x] Gate `safe-zone` (default) + technical user `jenkins-ci` in `sonarqube/setup.sh` (2026-12-02)
- [x] Plugin `sonar:2.19.1`, installation `sonarqube` + 3 token credentials in `casc.yaml`; agents on `safe-zone-sonarqube`
- [x] Stage *Code analysis* (backend ∥ frontend) with `sonar.qualitygate.wait`, before *Docker images*; per-branch
      projects + clean-up on `main`; linted; each piece checked by hand (SAFE-ZONE § 17)
- [x] Team: commit + push to GitHub; `main` #15 SUCCESS: both analyses, gate PASSED, deployed; tokens masked (2026-12-03)
- [x] Check on a test branch: `sonar-gate-check` #2 — planted sort bug (S2871) → Frontend analysis red, nothing after
      it ran, Discord ❌ (2026-12-03; #1 invalid: machine asleep, GitHub fetch failed)
- [x] Delete the branch → `main` #16 deleted both `…-branch-sonar-gate-check` projects, then deployed (2026-12-09)
- [x] Nightly analysis of `main` (2026-12-09): timer 02:00 Athens time, tests + analysis, no deploy; linter OK,
      next run computed by Jenkins (SAFE-ZONE § 20)
- [ ] Check the first nightly build after the merge (cause "Started by timer", deploy stages skipped)

### Phase 4 — GitHub (R-SQ-03) — Q5 option A: Actions triggers Jenkins
- [x] Jenkins technical account `github-actions` (Read + Build) in `casc.yaml`; password via `jenkins/setup.sh` (2026-12-09)
- [x] `github-runner/`: official runner image in Docker, `setup.sh` (Jenkins API token, registration, fork-approval
      policy), runner `safe-zone-local` online; registration survives `down` + `up`
- [x] `.github/workflows/jenkins.yml`: on push → Jenkins scan → wait for the build of that commit → check `jenkins`;
      script tested in the runner container (main #16 → exit 0, sonar-gate-check #2 → exit 1)
- [x] Team: commit + push `c10e6b9`; workflow CI on `safe-zone-local` → Jenkins `main` #17 (15 s after the push) → check `jenkins: success` (2026-12-09)

### Phase 5 — Review and approval (R-SQ-07) — rules also for admins
- [x] `.github/CODEOWNERS`, `.github/pull_request_template.md`, `.github/branch-protection.json` (2026-12-09)
- [x] Team: push them to `main` (the last direct push, `bd41e2d`, 2026-12-09)
- [ ] Andreas: accept the collaborator invitation (GitHub `aandrik23`, pending since 2026-12-03)
- [x] Apply the protection + `delete_branch_on_merge` (2026-12-09, before Andreas joined — team decision); read back
      OK; an admin update of `main` through the API is refused (422 "Changes must be made through a pull request")
- [ ] Check: direct push to `main` refused; PR blocked until `jenkins` is green and the other member approves;
      a new commit dismisses the approval; merge → Jenkins deploys `main`

### Phase 6 — Fix the findings (R-SQ-10) — done before phase 3 (team decision)
- [x] 14 findings fixed or reviewed; reviewed CSRF exception in the root pom (SAFE-ZONE § 16, 2026-12-02)
- [x] 7 new backend tests (`UpdateProfileRequestTest`, `StoredImageTest`); all tests + build pass; re-analysis 0 issues
- [ ] Later findings: fixed through pull requests (phase 5 process)

### Phase 7 — Bonus (R-SQ-11, R-SQ-12) — only if Q7 = yes
- [ ] Quality-gate line in the Discord message; SonarQube email notifications (optional)
- [ ] SonarQube for IDE in connected mode; `.vscode/extensions.json` recommendation

### Phase 8 — Audit
- [x] `stack.sh` at the repo root (2026-12-09): `setup` / `start` / `stop` / `status` of SonarQube → Jenkins → runner →
      app, each in its own Compose project; tested here: `setup` twice (no changes), `stop` + `start` (53 s, app
      healthy ~60 s later), a simulated fresh clone (stops once and lists the 4 admin names to set)
- [x] README: "Set up everything from a fresh clone" with `stack.sh` (replaces the mr-jenk set-up steps); banner,
      tech stack and layout updated
- [x] AUDIT-ANSWERS S1 … S13 + demo script (2026-12-09): answers with evidence, comprehension notes S6 – S8, a
      20-minute demo (planted `sort()` bug → gate red → PR blocked → fix + test → approval)
- [ ] Dry run from a real fresh clone (new volumes) with the README steps
