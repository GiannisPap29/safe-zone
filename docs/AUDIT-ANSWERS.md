# Audit questions and answers

Reviewed: 2026-10-22, on branch `andreas-profile-tests-navigation`.

This report describes the current source code and the checks recorded below, including the avatar ownership
fix implemented after the initial review. It is not a claim that every audit scenario has passed.

## Evidence and limits

- Frontend unit tests: **56 passed across 16 files**, using Node.js 24.15.0 during this session.
- Current frontend production build: **passed** during this review.
- Docker Compose configuration: **valid**. The existing development stack has **10 healthy containers**.
- Discovery, Gateway, User, Product and Media services each returned `{"status":"UP"}` from their actual
  internal `/actuator/health` endpoint.
- Read-only checks through `https://localhost`: home `200`, `/profile` SPA fallback `200`, public
  `GET /api/products` `200`, unauthenticated `GET /api/me` `401`.
- These HTTPS checks used `curl -k` for the local self-signed certificate. They demonstrate reachability,
  not browser interaction, certificate trust or a complete TLS security assessment.
- Name editing and real seller avatar upload were manually confirmed by Andreas on 2026-10-19.
- Backend verification after the ownership fix: **114 tests passed** (111 in the full Maven reactor run,
  followed by 3 additional HTTP integration tests). Tests compiled with `release 21` and ran on the available
  IntelliJ Java 25 runtime. The temporary Maven/Java 21 image download stalled and was cancelled.
- Integration tests use temporary MongoDB/Kafka/S3Mock containers. A separate User Service test exercises
  real load-balanced HTTP calls to a local test server; Media's validation endpoint is tested with real JWTs
  and MongoDB. The real application databases and R2 bucket were not changed by these tests.
- The Postman collection was not rerun. Earlier results are documented in [TODO.md](../TODO.md).
- No fresh clone, image rebuild, database mutation, new account, real upload, complete browser flow or mobile
  accessibility audit was performed in this review. Existing containers may serve an older build; rebuild
  before demonstrating the latest frontend.

## 1. Initial Setup & Access

**Audit action:** Download the project and initiate it using Docker. Try accessing the web pages and API
endpoints using a browser and tools like Postman.

**Question:** Does the application run seamlessly, and are you able to interact with its functionalities?

**Answer:** The project provides Docker Compose for the complete application: Discovery, Gateway, three
business services, three MongoDB instances, Kafka and Nginx. Nginx builds and serves Angular and proxies
`/api/` to the Gateway. The running stack and public/protected endpoint smoke checks passed. A fresh-clone
startup and complete browser interaction still need to be demonstrated before answering an unconditional yes.

**Setup:** Fill the git-ignored `.env` with real JWT, MongoDB and R2 values, then run from the repository root:

```bash
docker compose up -d --build --wait
```

Open `https://localhost`. The local certificate is self-signed, so a browser trust exception is needed.
Gateway routing can need extra time after services become healthy because of Eureka discovery caches.
The base Compose file publishes only 443; the development override intentionally exposes extra local ports.

**Evidence:** [README](../README.md), [Compose](../docker-compose.yml), [Nginx Dockerfile](../nginx/Dockerfile),
[Nginx configuration](../nginx/nginx.conf).

**Remaining demonstration:** Start from a clean checkout with the documented setup and verify the latest UI
and API together. A `200` at `/profile` proves the SPA HTML is served, not that a signed-in profile renders.
Likewise, Nginx can return SPA HTML for `/actuator/health`; check the service's actual JSON endpoint.

## 2. User & Product CRUD Operations

**Audit action:** Examine CRUD operations for users, both clients and sellers, and products.

**Question:** Are CRUD operations for users and products correctly implemented, and does each user role have
the appropriate access levels?

**Answer:** Product CRUD is implemented. Reads are public. Create/update/delete require `SELLER`, and the
backend takes the owner from JWT `sub`. Updates/deletes by another seller return `404`. Users can register,
log in, read their own profile and update their name; sellers can also update their avatar.

**Qualification:** This is **not full user CRUD in the literal sense**: there is no account-deletion endpoint,
user administration or email/password update flow. The detailed project brief asks for register/login and
`GET/PUT /me`, which are implemented. Clarify whether the auditor's broader word “CRUD” additionally requires
account deletion before claiming full user CRUD.

**Evidence:** `AuthController`, `UserController` and `UserService` in
[user-service](../ecommerce-platform/user-service/src/main/java/com/ecommerce/userservice/);
`ProductController`, `ProductService` and `SecurityConfig` in
[product-service](../ecommerce-platform/product-service/src/main/java/com/ecommerce/productservice/).

**Remaining demonstration:** Register a client and two sellers. Verify profile persistence, full product CRUD,
client write rejection (`403`), and rejection of seller B updating/deleting seller A's product (`404`).

## 3. Authentication & Role Validation

**Audit action:** Sign up as a client and a seller, then test role-specific functionalities.

**Question:** Does the authentication system work, and do the operations respect the user roles?

**Answer:** Authentication and role enforcement are implemented at both UI and API levels. Login issues an
HS256 JWT with user ID, email, role and a 24-hour expiry. The Gateway and downstream services validate JWTs.
Angular attaches the token through an interceptor, protects seller routes with `roleGuard`, restores stored
sessions and clears expired/rejected sessions. Backend checks remain authoritative even if someone bypasses
the Angular guards.

**Evidence:** [Routes](../frontend/src/app/app.routes.ts),
[guards](../frontend/src/app/core/guards/auth.guards.ts),
[interceptor](../frontend/src/app/core/http/auth.interceptor.ts),
[AuthService](../frontend/src/app/core/services/auth.ts), and each service's `SecurityConfig`.
Frontend auth/guard/interceptor unit tests passed; backend integration tests for invalid/expired tokens,
client write restrictions and avatar ownership passed after the security fix.

**Remaining demonstration:** Sign up and sign in with both roles in a real browser; test direct protected URLs,
logout, refresh, expired tokens and API attempts that bypass the UI.

## 4. Media Upload & Product Association

**Audit action:** As a seller, upload product media and check size/type constraints and association.

**Question:** Can media be uploaded effectively, are constraints enforced, and are products correctly
associated with their media?

**Answer:** The implementation supports this flow. A seller posts multipart `file` plus `productId` to
`/api/media/images`. Media Service checks product ownership through Product Service, validates the declared
type and file signature, stores bytes in R2, and stores metadata in MongoDB. The UI lists images by
`GET /api/media/images?productId=...`. Image reads include content type, caching and ETag handling.

Allowed formats are JPEG, PNG, GIF and WEBP; SVG is deliberately rejected. Spring enforces a 2 MB file limit,
and Angular validates type/size before uploading. UUID storage keys replace client-supplied filenames.

**Qualifications:**

- Product responses contain `imageUrls[]` (since 2026-10-25), linked a moment after each upload by the
  `IMAGE_UPLOADED` / `IMAGE_DELETED` Kafka events; `Media.productId` stays the source of truth.
- Header sniffing checks signatures, not whether an entire image can be decoded safely.
- Product deletion triggers asynchronous image cleanup. If publishing the Kafka event fails, deletion still
  succeeds and the failure is logged; there is no durable outbox ensuring eventual cleanup in that case.

**Evidence:** [MediaService](../ecommerce-platform/media-service/src/main/java/com/ecommerce/mediaservice/service/MediaService.java),
[ImageValidator](../ecommerce-platform/media-service/src/main/java/com/ecommerce/mediaservice/service/ImageValidator.java),
[MediaController](../ecommerce-platform/media-service/src/main/java/com/ecommerce/mediaservice/controller/MediaController.java),
[product image UI](../frontend/src/app/pages/seller/product-images/product-images.ts).

**Remaining demonstration:** Upload a real image for seller A's product, verify its listing and display,
reject another seller's upload/delete, and check normal Kafka cleanup after product deletion.

## 5. Frontend Interaction

**Audit action:** Explore sign-in/up, seller product management, public listing and media upload pages.

**Question:** Are all frontend pages functioning as expected, and is the user experience intuitive?

**Answer:** The required pages and interactions are implemented: home, public products, sign-in, sign-up with
role selection, seller list/create/edit/delete, image preview/upload/removal, and authenticated profile editing.
Loading, empty, error and success feedback are present. Profile name editing and avatar upload have been
manually exercised, and the frontend unit suite/build pass.

**Qualification:** Unit tests and a successful build do not establish that **all** pages are intuitive or work
across screen sizes. Full browser and keyboard checks are still pending. The extra signed-in navigation items
make narrow-screen overflow worth checking, especially for sellers.

**Evidence:** [Angular pages](../frontend/src/app/pages/), [navigation](../frontend/src/app/app.html),
[global styles](../frontend/src/styles.scss).

**Remaining demonstration:** Run the entire client/seller flow on desktop and mobile widths. Check keyboard
focus, field labels, error announcements, double submissions, navigation and page reloads.

## 6. Security

**Audit action:** Check password hashing, input validation, sensitive-data protection and HTTPS.

**Question:** Are the mentioned security practices appropriately enforced?

**Answer:** Several required protections are implemented: BCrypt password hashing, password-free response
DTOs, JWT verification, seller role checks, product/image ownership checks, Bean Validation, MIME/signature
checks, restrictive CORS and Nginx HTTPS/rate limiting. The local `.env` is ignored and untracked; the reviewed
Docker build contexts exclude it. This review is not a repository-wide secret-history or dependency audit.

**Avatar ownership gap fixed (2026-10-22):** New uploads record `uploadedBy` from JWT `sub`. Before saving
an avatar, User Service forwards the seller JWT to Media's seller-only validation endpoint through Eureka.
Only existing avatar records with the same uploader are accepted. Missing, unowned, product and legacy
images return 404. Validation failures/outages return 503 without saving any submitted profile fields.
Ownership/service/HTTP/integration tests passed. The old deployed images must be rebuilt to use this fix.

**Issues and qualifications to resolve or state clearly:**

1. **HTTPS terminates at Nginx.** Nginx-to-Gateway and service-to-service requests use HTTP; Kafka is configured
   with PLAINTEXT listeners. Do not describe the current setup as encrypted end-to-end between containers.
   The public certificate is self-signed, not a publicly trusted deployment certificate.
2. **JWTs use localStorage.** This persists login but exposes tokens to JavaScript if an XSS vulnerability occurs.
   Treat this as a security tradeoff, not proof that sensitive data is fully protected.
3. **Old avatars are retained.** Replacing an avatar does not delete the old object, and avatar deletion is
   blocked. This avoids unauthorized deletion with the current model but leaves storage cleanup unresolved.

**Evidence:** [UserService](../ecommerce-platform/user-service/src/main/java/com/ecommerce/userservice/service/UserService.java),
[update DTO](../ecommerce-platform/user-service/src/main/java/com/ecommerce/userservice/dto/UpdateProfileRequest.java),
[Media model](../ecommerce-platform/media-service/src/main/java/com/ecommerce/mediaservice/model/Media.java),
[Compose](../docker-compose.yml), [Nginx](../nginx/nginx.conf), and the services' security configuration.

**Remaining demonstration:** Verify BCrypt hashes privately, ensure no password appears in responses, test
forged/expired tokens and cross-seller writes, and repeat the real avatar flow after rebuilding the services.
Never include actual credentials in this document or in a PR.

## 7. Code Quality and Standards

**Audit action:** Review backend Spring, MongoDB and related annotations.

**Question:** Are Spring Boot, MongoDB and other relevant annotations used correctly throughout?

**Answer:** The reviewed core paths use the expected conventions: `@SpringBootApplication`,
`@RestController`, request mappings, `@Valid`, constraint annotations, `@Service`/`@Component`, `@Configuration`,
`@Bean`, `@Document`, `@Id`, `@Indexed`, `@RestControllerAdvice` and `@KafkaListener`. Backend dependencies use
constructor injection. User email uniqueness has a unique index with automatic index creation enabled.
Each business service has its own database, and DTOs keep password/storage internals out of responses.

**Qualification:** Appropriate annotations do not establish complete correctness. The Kafka delivery and
error-boundary findings elsewhere in this report still apply. Backend tests passed using the available Java 25
runtime with compilation targeting Java 21; the documented/Docker backend runtime remains Java 21.

**Evidence:** [backend modules](../ecommerce-platform/), especially controllers, services, models, repositories,
security configurations and integration tests.

## 8. Frontend Implementation

**Audit action:** Review Angular components, services and modules.

**Question:** Is Angular structured efficiently, and are components, services and modules effectively utilized?

**Answer:** The application uses modern standalone components rather than NgModules. That is a valid Angular
architecture: standalone components declare their own template dependencies. Lazy routes separate pages;
`core` contains typed models, API services, guards, HTTP handling and utilities. Signals hold UI state, Reactive
Forms handle validation, Angular Material provides shared controls, and the interceptor centralizes JWT handling.

The current suite has 56 passing tests, including profile changes and avatar upload/retry. The production
build passes. This supports the structure and tested behavior, rather than proving exhaustive coverage.

**Qualification:** The public product listing makes one image-list request per product. This is acceptable for
a small catalog but should be batched/paginated if the platform grows. Avatar workflows are unit-tested, but
full browser automation and responsive/accessibility checks remain to be completed.

**Evidence:** [core](../frontend/src/app/core/), [pages](../frontend/src/app/pages/),
[app configuration](../frontend/src/app/app.config.ts), [routes](../frontend/src/app/app.routes.ts).

## 9. Error Handling & Edge Cases

**Audit action:** Register an existing email, upload invalid media and exceed the file-size limit.

**Question:** Does the application handle errors gracefully, with useful feedback?

**Answer:** Expected errors have handlers and UI feedback. Duplicate emails return `409`; invalid inputs and
upload validation return `400`; authentication/role failures return `401`/`403`; missing or unowned resources
return `404`. Backend global handlers return structured errors; unexpected failures return a generic handled
`500`, and unavailable storage/dependencies can return a handled `503`. Angular uses inline errors, alerts,
snackbars and retry controls. Avatar retry preserves an already uploaded URL if profile linking fails.

**Qualifications:**

- Nginx's total request limit is 3 MB. Requests above it can receive an Nginx `413` HTML response before Spring
  can return the intended JSON `400`. A file slightly above 2 MB can exercise a different path from a very large
  request; test both. The UI's own validation prevents ordinary oversized uploads but does not replace API checks.
- Signature validation rejects a text file renamed to PNG, but does not fully decode an image whose prefix
  looks valid.
- Existing tests cover selected failures, not every database/network outage or browser interaction.

**Evidence:** Global exception handlers in each business service,
[API error mapper](../frontend/src/app/core/http/api-error.ts),
[image utility](../frontend/src/app/core/utils/image-file.ts), [Nginx configuration](../nginx/nginx.conf),
and the backend/frontend test files.

**Remaining demonstration:** In browser and Postman, repeat duplicate-email, invalid MIME, renamed file,
2 MB boundary, above-3 MB request, wrong-role and wrong-owner scenarios, and inspect the user-visible feedback.

## Client profile images

**Question:** Is it correct that a client does not have a profile image?

**Answer:** Yes, for this project's detailed brief: avatar upload/update is required for **sellers**, not
clients. Clients can read their profile and edit their name. The frontend hides avatar controls for `CLIENT`,
and User Service rejects a client's avatar update with `403`. Media upload itself is seller-only.
An optional decorative client initial/icon could be added later, but client avatar upload is not required.

## Recommended next work

1. Rebuild the changed services and demonstrate the now-tested avatar ownership flow in the deployed stack.
2. Agree on the scope of user CRUD and internal TLS with the audit baseline; these are explicit
   differences between the broad wording and the current implementation.
3. Normalize very-large-upload responses if the audit expects JSON `400` for every oversized request.
4. Complete the browser role/ownership/media scenarios and mobile/accessibility checks.
5. Rebuild and repeat the fresh Docker audit; rerun backend integration tests and Postman on that build.
6. Refresh outdated README/requirements/roadmap statements (some still say the seller avatar is pending).

The main feature set is implemented, but an unconditional “yes” to every audit question would overstate the
verification and overlook the documented gaps.

---

## mr-jenk — Jenkins CI/CD audit

Updated 2026-11-14. Every answer below is backed by a real Jenkins run on this machine (build numbers refer to the
multibranch job `buy01`). Plan and details: [MR-JENK.md](MR-JENK.md); requirements and status:
[REQUIREMENTS.md § 5](REQUIREMENTS.md#5-mr-jenk--cicd-requirements-jenkins). The bonus questions (parameterized and
distributed builds) are out of scope (team decision); the pipeline still uses two agents in parallel.

### Functional

| # | Question | Answer | Evidence |
|---|---|---|---|
| J1 | Does the pipeline run successfully from start to finish? | **Yes.** Checkout → Backend ∥ Frontend → Integration tests → Docker images → Deploy → Smoke test → Promote | `main` #8: all stages green in 5.6 min, 278 tests, "deployed #8 (now :stable)"; fresh-clone dry run: new Jenkins, `main` #1 green incl. deploy ([MR-JENK § 20](MR-JENK.md)) |
| J2 | Does Jenkins respond appropriately to build errors? | **Yes.** The failing stage turns red, the parallel stage is aborted (fail-fast), later stages don't run, the build is FAILED and Discord says which stage failed | `ci-failure-check` #1: compile error → Backend FAILED, Frontend aborted, rest skipped, ❌ "failed in Backend" |
| J3 | Are tests run automatically; does the pipeline halt on a test failure? | **Yes.** JUnit/Testcontainers (backend), Vitest (frontend), Newman (after deploy) run in every build; a failing test stops the pipeline before any deployment | `ci-failure-check` #2: `MrJenkFailingTest` → 1 failed test, build FAILED at Backend, nothing deployed |
| J4 | Does a commit + push trigger the pipeline? | **Yes.** The multibranch job scans the zone01 repository every 2 minutes and builds new commits and new branches | `main` #1 started 31 s after the push ("Branch indexing"); new branch `ci-failure-check` got its own job |
| J5 | Automatic deployment after a successful build; rollback strategy? | **Yes.** `main` is deployed with Docker Compose (images tagged with the build number), smoke-tested with Newman and promoted to `:stable`; a failed deploy or smoke test redeploys the last `:stable` automatically | `main` #2 first deployment (Newman 90/90); #3 and #6: smoke test failed on purpose → "deploy #N failed, rolled back to #M", app kept answering 200; #10: a real failure (media-service 503) rolled back to #9 by itself |

### Security

| # | Question | Answer | Evidence |
|---|---|---|---|
| J6 | Are permissions set to prevent unauthorized access or changes? | **Yes.** No anonymous access, no sign-up; matrix roles: 2 admins, `developer` (build/cancel), `viewer` (read only); UI only on `127.0.0.1:8090`; controller runs no builds | anonymous `/api/json` → 403, `/signup` → 404, wrong password → 401, developer/viewer `/manage/` → 403 |
| J7 | Is sensitive data secured with Jenkins secrets or environment variables? | **Yes.** Jenkins credentials (`buy01-env` file, `discord-webhook`, `agent-ssh-key`; the zone01 login `gitea-login` was removed on 2026-12-02 — the public GitHub repository needs no credential) filled at start-up from git-ignored files mounted as Docker secrets; used only through `withCredentials`, masked in logs; nothing secret in the repo, `casc.yaml` or the `Jenkinsfile` | Credentials page shows IDs only; log line "Masking supported pattern matches of $DISCORD_WEBHOOK"; scan of the pushed repo found no secret value |

### Code quality and standards

| # | Question | Answer | Evidence |
|---|---|---|---|
| J8 | Is the Jenkinsfile well organized; best practices followed? | **Yes**, see the review in [MR-JENK.md § 18](MR-JENK.md) | Declarative pipeline, one stage per step, per-stage agents, helpers with comments, timeouts, build discarder, no concurrent builds, pinned plugins and images, Jenkins configured as code |
| J9 | Are test reports clear, comprehensive and stored? | **Yes.** JUnit reports of backend unit, integration, frontend and Newman tests on every build's *Test Result* page with history; the last 30 builds are kept | `main` #8: 278 tests; `ci-failure-check` #2 names the failing test and its message |
| J10 | Are notifications triggered on build and deployment events and informative? | **Yes.** One Discord message per build (`#buy01-ci`): result, failed stage, commit/author, test counts, deployment (deployed / rolled back / not deployed), duration, link. Discord instead of email/Slack (ADR-014) | Messages for deployed (#5, #8), rolled back (#6), failed in Backend (`ci-failure-check` #1, #2), fixed (#8, `ci-failure-check` #3) |

### Demo script (about 20 minutes)

Before: Jenkins and the app are running (`docker compose -f jenkins/docker-compose.yml ps`, https://localhost),
the Discord channel is open, and you are signed in at http://localhost:8090.

1. **Setup and security (J6, J7).** Show `jenkins/` (Docker, `casc.yaml`, pinned plugins). Open
   http://localhost:8090 in a private window: login page only. Sign in as `viewer`: no *Manage Jenkins*, no *Build*.
   As an admin: *Manage Jenkins → Credentials* (IDs only), *Nodes* (controller 0 executors, two agents).
2. **Trigger + full run (J1, J4, J5, J9, J10).** Make a small change on `main` (e.g. a line in the README), commit,
   push. Within ~2 minutes `main` starts ("Branch indexing"). Open the build → **Stages**: Backend ∥ Frontend,
   Integration tests, Docker images, Deploy, Smoke test, Promote. Show *Test Result* (~278 tests), the description
   "deployed #N (now :stable)", https://localhost, and the green Discord message.
3. **Build errors and test failures (J2, J3).** On a test branch: push a compile error → wait for the red build
   (Backend failed, Frontend aborted, the rest skipped; Discord ❌). Then push a failing test → red at Backend with
   the test named in *Test Result*. Then remove it → green "passed — fixed". Push one step at a time and wait (or
   click *Scan Multibranch Pipeline Now*): the scan builds only the branch head.
4. **Rollback (J5).** On the last `main` build: *Replay*, add `error('rollback demo')` after `smokeTest()` in the
   Smoke test stage, run. The build deploys, fails the smoke test, and redeploys the last `:stable` build: description
   "deploy #N failed, rolled back to #M", ⚠️ in Discord, https://localhost still works.
5. **Jenkinsfile (J8).** Walk through the `Jenkinsfile`: options, stages, `when { branch 'main' }`, `post` sections,
   helpers (`compose`, `rollback`, `notifyDiscord`).

## safe-zone — SonarQube audit

Updated 2026-12-09. Every answer below is backed by a real run on this machine (Jenkins build numbers refer to the
multibranch job `buy01`; SonarQube values read through the Web API on 2026-12-09). Plan and details:
[SAFE-ZONE.md](SAFE-ZONE.md) (§ 14–19 are the results of each phase); decisions ADR-018 … ADR-021 in
[DECISIONS.md](DECISIONS.md); requirements and status: [REQUIREMENTS.md § 6](REQUIREMENTS.md#6-safe-zone--code-quality-requirements-sonarqube).
Start everything with `./stack.sh setup` ([README](../README.md#set-up-everything-from-a-fresh-clone)).

**The flow in one line:** `git push` → GitHub Actions (our self-hosted runner) → Jenkins builds that commit → tests →
SonarQube analysis of backend ∥ frontend → quality gate `safe-zone` → red gate = build FAILED = GitHub check
`jenkins` red = the pull request can't be merged; green on `main` = deploy.

### Functional

| # | Question | Answer | Evidence |
|---|---|---|---|
| S1 | Is the SonarQube web interface accessible and configured for the project's codebase? | **Yes.** <http://localhost:9000> (this machine only), sign-in required. Two projects: `safe-zone-backend` (Maven, the 5 Spring Boot modules) and `safe-zone-frontend` (Angular), each with test coverage imported (JaCoCo / Vitest lcov) and the gate `safe-zone` | Both projects: gate **OK**, 0 open issues; backend 2 649 lines, coverage 86.6 %; frontend 3 938 lines, coverage 90.3 % |
| S2 | Is SonarQube integrated with GitHub; does every push trigger analysis? | **Yes.** The workflow [`.github/workflows/jenkins.yml`](../.github/workflows/jenkins.yml) runs on **every push**, on a self-hosted runner on our machine; it starts Jenkins for exactly that commit, waits, and reports the result as the check **`jenkins`** on the commit / pull request (stages listed in the job summary) | First run: push of `c10e6b9` → Jenkins `main` #17 started 15 s later → check `jenkins: success`; PR #1 (`bbc8e1f`): check green after 3.3 min ([SAFE-ZONE § 18](SAFE-ZONE.md)) |
| S3 | Is SonarQube set up with Docker and does it analyse code in the CI/CD pipeline? | **Yes.** SonarQube Community Build 26.11 + PostgreSQL 18.7 in Docker ([`sonarqube/`](../sonarqube/README.md)), configured by an idempotent script through the Web API (no clicks in the UI). The `Jenkinsfile` stage **Code analysis** runs on every branch: Backend analysis (Maven scanner) ∥ Frontend analysis (npm scanner), on the Jenkins agents, which reach SonarQube over a Docker network | `main` #15: both analyses passed, then deployed; every build since runs them ([SAFE-ZONE § 17](SAFE-ZONE.md)) |
| S4 | Does the pipeline analyse correctly and **fail** on quality or security issues? | **Yes.** Each scanner runs with `sonar.qualitygate.wait=true`: it waits for the gate and exits non-zero when it is red → the stage fails → no Docker images, no deploy, Discord ❌, GitHub check red | `sonar-gate-check` #2 (commit `00e1659`, `[...prices].sort()` on numbers — compiles and passes every test): **Frontend analysis FAILED**, `QUALITY GATE STATUS: FAILED` on reliability issues = 1 (`typescript:S2871`), later stages skipped |
| S5 | Is there a code review and approval process? | **Yes.** `main` is protected (rules also for admins): changes only through pull requests; the check `jenkins` must be green and the branch up to date; **1 approval from a code owner** who didn't push the last commit ([`CODEOWNERS`](../.github/CODEOWNERS): both team members); a new commit dismisses the approval; conversations resolved; no force push. PR template with an author checklist (gate green, SonarQube issues fixed or explained) | Admin's direct update of `main` → **422** "Changes must be made through a pull request"; PR #1: check green, merge **blocked** "Review required" until the other member approves ([SAFE-ZONE § 19](SAFE-ZONE.md)) |

### Comprehension (what to explain)

**S6 — Setting up SonarQube** ([`sonarqube/`](../sonarqube/README.md), ADR-018):

1. `sonarqube/docker-compose.yml`: two containers, `sonarqube:26.11.0.134175-community` and `postgres:18.7-alpine`
   (SonarQube's embedded H2 database is only for tests). Pinned versions, port `127.0.0.1:9000` only, database not
   published, data in named volumes, DB password as a Docker secret file, health check on `api/system/status`.
2. The host needs `vm.max_map_count` ≥ 524288 (SonarQube's embedded Elasticsearch).
3. `sonarqube/setup.sh` (safe to run again) creates random passwords in the git-ignored `sonarqube/secrets/`, starts
   the stack and configures everything through the **Web API**: replaces `admin/admin`, forces sign-in, makes new
   projects private, removes analysis / project creation / issue changes from ordinary users, creates the two team
   admins and a read-only `viewer`, the projects `safe-zone-backend` / `safe-zone-frontend` with one **project
   analysis token** each, the technical user `jenkins-ci` for branch analyses, and the quality gate `safe-zone`.
   SonarQube has no configuration-as-code, so the script is ours (like JCasC for Jenkins).
4. The code side: JaCoCo in the Maven build (unit + integration coverage merged), `@vitest/coverage-v8` with lcov in the
   frontend, `sonar.*` properties in `ecommerce-platform/pom.xml` and `frontend/sonar-project.properties`.
5. `./stack.sh setup` runs all of this in order (SonarQube → Jenkins → runner).

**S7 — Integration with CI/CD and GitHub** (ADR-019, ADR-020):

- **Jenkins:** plugin `sonar` 2.19.1, configured in `casc.yaml` (server `http://sonarqube:9000`, the three tokens as
  Jenkins credentials read from `sonarqube/secrets/`). Stage *Code analysis* after the tests, so coverage is from the
  same build: backend `./mvnw sonar:sonar`, frontend `npx @sonar/scan`, in parallel, inside `withSonarQubeEnv`.
  `main` analyses into the two main projects; any other branch into its own throw-away project
  `safe-zone-<backend|frontend>-branch-<name>` (Community Build analyses only one branch per project), deleted by
  the next `main` build once the branch is gone.
- **Failing the build:** `sonar.qualitygate.wait=true` — the scanner polls SonarQube until the gate is computed and
  fails when it is red. (No SonarQube → Jenkins webhook is needed, and it works for the two parallel analyses.)
- **GitHub:** the repository is public, Jenkins clones it without a credential and also scans it every 2 minutes. On
  every push GitHub Actions runs our workflow on a **self-hosted runner** in Docker (outbound connection only, no
  port opened to the internet); it uses a Jenkins account with *Read + Build* only to start the build of that exact
  commit and turns Jenkins' result into the check `jenkins`. Safe for a public repo: `push` trigger only (never
  `pull_request` from forks), no checkout, read-only `GITHUB_TOKEN`.
- **Branch protection** requires that check, so a red quality gate blocks the merge.

**S8 — SonarQube's role in code quality:**

- **Static analysis** of every commit: it reads the source (not the running app) with language rules (quality
  profiles: built-in *Sonar way*) and reports **issues** by software quality — *reliability* (bugs), *security*
  (vulnerabilities), *maintainability* (code smells) — plus **security hotspots** (security-sensitive code a person
  must review), **coverage** (from our test reports) and **duplication**.
- The **quality gate** turns that into pass / fail. `safe-zone`: on **all code** no reliability issue, no security
  issue, every hotspot reviewed; on **new code** no new issue, coverage ≥ 80 %, duplication ≤ 3 %, hotspots reviewed.
  The built-in gate checks only new code — our first analysis passed it with 3 vulnerabilities and 8 bugs, which is why
  we added the all-code conditions (Q4).
- **How it improved this project:** the first analysis found 14 findings; all were fixed or reviewed with a written
  reason (S11). Since then every change is checked before it can reach `main`; a **nightly** Jenkins build of `main`
  (02:00, analysis only, no deploy) re-checks the code against the current rules even without a push (R-SQ-06); history
  (*Activity*) shows the trend per project.

### Security

| # | Question | Answer | Evidence |
|---|---|---|---|
| S9 | Are permissions set to prevent unauthorized access to analysis results? | **Yes.** Sign-in required (`sonar.forceAuthentication`), projects private, UI only on `127.0.0.1`. Groups: `sonar-administrators` (the two team admins) administer; `sonar-users` (e.g. `viewer`) only browse and see source — SonarQube's defaults (every user may analyse, create projects, close issues, mark hotspots safe) were removed. Tokens are least-privilege: one **project analysis token** per main project; `jenkins-ci` may only analyse and create projects and administers only the branch projects it created. Secrets only in git-ignored files → Docker secrets → Jenkins credentials (masked in logs) | Anonymous `api/projects/search` → **401** (rechecked 2026-12-09); `viewer`: system info / settings change / create project / create token / accept an issue → **403**; backend token on the frontend project → "not authorized"; default `admin/admin` → 401 ([SAFE-ZONE § 14, § 15](SAFE-ZONE.md)) |

### Code quality and standards

| # | Question | Answer | Evidence |
|---|---|---|---|
| S10 | Are rules configured correctly; are issues identified accurately? | **Yes.** Built-in default quality profiles (*Sonar way core* in Community Build 26: Java 263 rules, TypeScript 199, JavaScript 200, HTML 36, CSS 30), kept as SonarSource maintains them; the custom gate `safe-zone` (7 conditions, the default for every project). Test files are analysed as tests, not as sources; coverage comes from the real test runs. One reviewed exception, kept in the repository: `java:S4502` (CSRF) only in `**/config/SecurityConfig.java`, because the APIs are stateless and use a JWT in the `Authorization` header (no cookies) | First analysis found real problems: 3 × CSRF disabled, an array record compared by reference, a ReDoS-prone regex, 6 ignored navigation promises, a test without assertion, an unlabelled input; the planted `sort()` bug was found at the exact line ([SAFE-ZONE § 15, § 17](SAFE-ZONE.md)) |
| S11 | Are code quality issues addressed and committed to the repository? | **Yes.** All 14 findings fixed in code (with 7 new backend tests) or reviewed with a written reason, committed and pushed to GitHub (`514db65`); re-analysis: 0 bugs, 0 vulnerabilities, 0 code smells, ratings A/A/A/A. New findings go through pull requests (S5) | Commit `514db65` on `main`; both projects 0 open issues on 2026-12-09. Backend duplication 11.8 % is kept by design (per-service copies of `ErrorResponse`, `JsonAuthErrorHandler`, `SecurityConfig`: no shared code between microservices, ADR-003/ADR-004); the gate still limits duplication on **new** code to 3 % ([SAFE-ZONE § 16](SAFE-ZONE.md)) |

### Bonus

| # | Question | Answer |
|---|---|---|
| S12 | Notifications for analysis results? | **Partly, not as a bonus feature:** every Jenkins build already sends a Discord message naming the failed stage (e.g. "failed in Frontend analysis"), and GitHub shows the check result. No SonarQube email / Slack notifications (Q7 not decided) |
| S13 | IDE integration for real-time feedback? | **No** (Q7 not decided) |

### Demo script (about 20 minutes)

Before: `./stack.sh status` shows everything running; you are signed in to Jenkins (<http://localhost:8090>), the
Discord channel and the GitHub repository are open. The other team member is ready to review on GitHub.

1. **Setup (S1, S3, S6).** `./stack.sh status`. Show `sonarqube/docker-compose.yml` and `sonarqube/setup.sh`. Open
   <http://localhost:9000> in a private window: login page only.
2. **Permissions (S9).** Sign in as `viewer`: both projects readable, no *Administration*; an issue's status can't be changed
   (accept / false positive need *Administer Issues*). Anonymous API call → 401:
   `curl -s -o /dev/null -w '%{http_code}\n' http://localhost:9000/api/projects/search`. As a team admin:
   *Administration → Security → Global permissions* and the project permissions.
3. **Rules, results, fixes (S8, S10, S11).** As admin: *Quality Gates → safe-zone* (7 conditions), *Quality
   Profiles* (Sonar way core). Project `safe-zone-backend`: measures, coverage per file, *Activity* (the first
   analysis with issues, then 0). `git show 514db65 --stat` and the CSRF exception in `ecommerce-platform/pom.xml`.
4. **A bad change is stopped (S2, S4, S7).** Create a branch with the planted bug and push it:

   ```bash
   git switch -c demo-gate main
   git checkout 00e1659 -- frontend/src/app/core/utils/price-sort.ts
   git commit -m "demo: sort prices"        # the bug: [...prices].sort() sorts numbers as text
   git push github demo-gate
   ```

   GitHub → *Actions*: workflow CI starts at once; Jenkins builds `demo-gate`: tests green, **Frontend analysis red**
   (`QUALITY GATE STATUS: FAILED`), Docker images / Deploy skipped; Discord ❌. SonarQube: project
   `safe-zone-frontend-branch-demo-gate`, issue `typescript:S2871` at `price-sort.ts:5`, gate failed.
5. **Review and approval (S5).** Open a pull request `demo-gate` → `main`: the template, check `jenkins` red, merge
   blocked. Fix the bug and add a test (otherwise the new file has 0 % coverage and the gate stays red on "coverage on
   new code ≥ 80 %"):

   ```bash
   sed -i 's/\.sort();/.sort((a, b) => a - b);/' frontend/src/app/core/utils/price-sort.ts
   cat > frontend/src/app/core/utils/price-sort.spec.ts <<'TS'
   import { sortedPrices } from './price-sort';

   describe('sortedPrices', () => {
     it('sorts numbers by value, not as text', () => {
       expect(sortedPrices([10, 9, 1])).toEqual([1, 9, 10]);
     });
   });
   TS
   git add frontend/src/app/core/utils/ && git commit -m "demo: sort prices by value" && git push github demo-gate
   ```

   Check green, merge still blocked — **review required**. The other member reviews (code + SonarQube project) and approves; merge → the branch is deleted,
   `main` builds, deploys, and removes the branch's SonarQube projects. (Show also: a direct `git push github main` is
   rejected.)
6. **Questions (S6 – S8).** Explain the flow line at the top of this section with the `Jenkinsfile` stage *Code
   analysis* and `.github/workflows/jenkins.yml` open.

Step 5 changes `main` (a small helper file with its fix). To leave `main` unchanged, close the pull request instead of
merging after the approval, and delete the branch.
