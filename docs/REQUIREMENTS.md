# Requirements Baseline

This combines the **project brief** and the **audit questions** into one list. It's the baseline of what must be
implemented. Each requirement has an ID (e.g. `R-USR-01`), and each audit question lists the requirements it
checks.

Status legend: ✅ done · 🟡 partial · ❌ not started

---

## 1. Overview (from the brief)

Build an end-to-end e-commerce platform with **Spring Boot microservices** (backend) and **Angular** (frontend).
Users register as **clients** or **sellers**. Sellers manage products and their media (images). Clients browse
products.

**Learning objectives**

- Design and implement Spring Boot microservices (User, Product, Media)
- Apply asynchronous communication (e.g. Kafka) where appropriate
- Implement JWT or OAuth2 with Spring Security for role-based access
- Enforce secure file uploads with validation and size limits
- Model and persist data in MongoDB
- Build an Angular SPA with routing, guards, interceptors and forms

---

## 2. Requirements

### 2.1 Architecture & infrastructure

| ID | Requirement | Status |
|---|---|---|
| R-ARC-01 | Backend split into at least **3 microservices**: User, Product, Media | ✅ |
| R-ARC-02 | An **API Gateway** routes external traffic and applies cross-cutting filters (CORS, auth propagation, rate limiting if added) | ✅ (rate limiting added in nginx, R-SEC-06) |
| R-ARC-03 | A **Discovery** service (service registry) | ✅ |
| R-ARC-04 | Every service exposes **`/actuator/health`** | ✅ |
| R-ARC-05 | **MongoDB** for persistence | ✅ one MongoDB container per service (ADR-004) |
| R-ARC-06 | Images stored in **object storage**, **not in the database** | ✅ Cloudflare R2 |
| R-ARC-07 | *(optional, recommended)* **Kafka** events such as `PRODUCT_CREATED`, `IMAGE_UPLOADED` (audit, cache invalidation, thumbnails) | ✅ `PRODUCT_CREATED` (audit), `IMAGE_UPLOADED` / `IMAGE_DELETED` (link images to products), `PRODUCT_DELETED` (ADR-006) |
| R-ARC-08 | Runs with **Docker** (Docker Compose encouraged) | ✅ all 10 containers, frontend included, with `docker compose up` |
| R-ARC-09 | **Comprehensive README** with run scripts | ✅ step-by-step Docker run (incl. R2 setup), local run, tests |

### 2.2 Database design

| ID | Requirement | Status |
|---|---|---|
| R-DB-01 | Data model follows the database design (User, Product, Media); see [DATA-MODEL.md](DATA-MODEL.md) | ✅ |

### 2.3 User Service

| ID | Requirement | Status |
|---|---|---|
| R-USR-01 | `POST /auth/register` with role **CLIENT \| SELLER** | ✅ |
| R-USR-02 | `POST /auth/login` → **JWT/OAuth2 token** | ✅ |
| R-USR-03 | `GET /me`: current user's profile | ✅ |
| R-USR-04 | `PUT /me`: update profile; a **seller can upload/update an avatar** (delegated to Media Service) | ✅ |

### 2.4 Product Service

| ID | Requirement | Status |
|---|---|---|
| R-PRD-01 | **Public** `GET /products` (list) | ✅ |
| R-PRD-02 | **Public** `GET /products/{id}` | ✅ |
| R-PRD-03 | **Seller-only** `POST /products` | ✅ |
| R-PRD-04 | **Seller-only** `PUT /products/{id}`, **owner only** | ✅ |
| R-PRD-05 | **Seller-only** `DELETE /products/{id}`, **owner only** | ✅ |
| R-PRD-06 | A product has associated **image URLs**; images are uploaded through Media Service and then linked to the product | ✅ `imageUrls[]` on every product, linked by `IMAGE_UPLOADED` / `IMAGE_DELETED` |

### 2.5 Media Service

| ID | Requirement | Status |
|---|---|---|
| R-MED-01 | **Seller-only** `POST /media/images` | ✅ |
| R-MED-02 | Accept only **`image/*`** MIME types | ✅ |
| R-MED-03 | Maximum file size **2 MB** | ✅ |
| R-MED-04 | `GET /media/images/{id}` serves the image with **proper caching headers** | ✅ |
| R-MED-05 | *(optional)* `DELETE /media/images/{id}`, **seller must own the media** | ✅ |

### 2.6 Authentication & authorization

| ID | Requirement | Status |
|---|---|---|
| R-AUTH-01 | Spring Security with **JWT or OAuth2** at the gateway, **propagated downstream** | ✅ |
| R-AUTH-02 | Roles: **CLIENT** (browse) and **SELLER** (manage own products and media). **ADMIN** optional (moderation) | ✅ (no ADMIN) |
| R-AUTH-03 | **Ownership checks** in Product and Media: `sellerId == auth.subject` | ✅ |
| R-AUTH-04 | Product GETs are public; **every write operation requires auth and a role check** | ✅ |

### 2.7 Error handling & validation

| ID | Requirement | Status |
|---|---|---|
| R-ERR-01 | **400** for invalid input, invalid file type, or file too large | ✅ |
| R-ERR-02 | **401 / 403** for unauthenticated / unauthorized | ✅ |
| R-ERR-03 | **404** when a product or media item is missing or not owned | ✅ |
| R-ERR-04 | **No unhandled 5xx**: global exception handlers | ✅ |
| R-ERR-05 | Graceful handling of edge cases: **existing email**, **invalid media format**, **oversized media** | ✅ |

### 2.8 Security measures

| ID | Requirement | Status |
|---|---|---|
| R-SEC-01 | **HTTPS** end-to-end (e.g. Let's Encrypt) | ✅ nginx on 443 with a self-signed certificate (ADR-008) |
| R-SEC-02 | Passwords **hashed and salted with BCrypt**, **never exposed** | ✅ |
| R-SEC-03 | Input validation: validate **filenames and MIME types**; **sniff the file header** to verify content; reject non-image payloads | ✅ |
| R-SEC-04 | Access control: **only the creating seller** can modify or delete a product or its images | ✅ |
| R-SEC-05 | **CORS** enforced at the gateway (allowed origins and headers) | ✅ |
| R-SEC-06 | *(optional)* **Rate limiting** at the gateway for auth and media endpoints | ✅ in nginx (the HTTPS entry point), per IP: `/api/auth/` 10/min, image uploads 30/min, burst 20; JSON 429 |
| R-SEC-07 | **Sensitive data protected** (no passwords or secrets exposed) | ✅ secrets only in `.env` (compose stops if one is missing), passwords hashed and never returned |

### 2.9 Frontend (Angular)

| ID | Requirement | Status |
|---|---|---|
| R-FE-01 | **Sign-in** page | ✅ `/login` |
| R-FE-02 | **Sign-up** page with **role selection** | ✅ `/register`, client / seller tiles |
| R-FE-03 | Sellers can **upload/update their avatar** | ✅ `/profile`, preview/validation/upload; backend verifies uploader before linking |
| R-FE-04 | **Seller dashboard**: create, edit and delete products | ✅ `/seller/products` |
| R-FE-05 | Dashboard: **attach images** to products with **preview** and **remove** | ✅ |
| R-FE-06 | Dashboard: **validation messages** (price > 0, required fields) | ✅ |
| R-FE-07 | **Public product listing**: simple grid or list (no search or filter required) | ✅ grid with each product's first image |
| R-FE-08 | **Media management view**: upload and manage images for the seller's products | ✅ `/seller/media` ("My images"): every product of the seller with its images (upload, preview, remove); also on each product's edit page |
| R-FE-09 | Enforce **file type and size in the UI** before calling the API | ✅ |
| R-FE-10 | **Route guards**: `AuthGuard`, `RoleGuard` | ✅ `authGuard`, `roleGuard`, `guestGuard` |
| R-FE-11 | **HTTP interceptors**: attach the token, handle 401/403 | ✅ `authInterceptor` |
| R-FE-12 | **Reactive Forms** | ✅ sign-in, sign-up, product form |
| R-FE-13 | **Angular Material or Bootstrap**, **responsive** UI | ✅ Angular Material; every page checked at 375 px and 768 px with no horizontal scroll (2026-10-25) |
| R-FE-14 | **Inline form errors**; **toast/snackbar** for upload failures, oversized files and forbidden actions | ✅ |
| R-FE-15 | Well-structured Angular code: components, services and modules used effectively | ✅ standalone components; `core/` (services, guards, interceptor, models, utils); `pages/` per feature; `shared/` styles; lazy routes; 59 Vitest tests |

### 2.10 Code quality

| ID | Requirement | Status |
|---|---|---|
| R-CQ-01 | Correct use of **Spring Boot, MongoDB and related annotations** throughout | ✅ backend (`@Document`, `@Indexed`, Bean Validation, `@RestControllerAdvice`, constructor injection); frontend pending |
| R-CQ-02 | **Clean service boundaries** | ✅ one database per service, no shared code, REST through Eureka + Kafka events (ADR-004, ADR-006) |

---

## 3. Audit questions → requirements

| # | Audit question | What the auditor does | Requirements checked | Ready? |
|---|---|---|---|---|
| A1 | **Initial setup & access:** does the application run seamlessly, and can you interact with its features? | Starts the project with Docker, opens the web pages, calls the API with Postman | R-ARC-08, R-ARC-09, R-ARC-02, R-ARC-03, R-ARC-04 | ✅ `docker compose up`, every page on https://localhost, Postman |
| A2 | **User & Product CRUD:** are CRUD operations for users and products correct, and does each role have the right access? | Tests CRUD for client, seller and products | R-USR-01…04, R-PRD-01…05, R-AUTH-02, R-AUTH-04 | ✅ Postman folders 1–2 |
| A3 | **Authentication & role validation:** does auth work, and do operations respect seller vs client? | Signs up as a client and as a seller, then tests each role's features | R-USR-01, R-USR-02, R-AUTH-01…04 | ✅ Postman folders 1, 4 (API); UI walk-through (seller / client / signed out) |
| A4 | **Media upload & product association:** can media be uploaded, are the constraints enforced, and are products linked to their media? | As a seller, uploads media for a product, testing size and type limits | R-MED-01…05, R-PRD-06, R-SEC-03 | ✅ Postman folders 3–5; products list their `imageUrls` |
| A5 | **Frontend interaction:** do all pages work, and is the UX intuitive? | Explores sign-in/up, the seller product page, the product listing and the media upload page | R-FE-01…09, R-FE-13, R-FE-14 | ✅ UI walk-through: sign-up/in, dashboard, product images, My images, listing, profile |
| A6 | **Security:** are the security practices enforced? | Checks hashed passwords, input validation, sensitive-data protection and HTTPS | R-SEC-01…07, R-AUTH-03 | ✅ BCrypt, validation, `.env` secrets, HTTPS on 443 |
| A7 | **Code quality & standards:** are Spring Boot, MongoDB and other annotations used correctly? | Reviews the backend code | R-CQ-01, R-CQ-02 | ✅ backend |
| A8 | **Frontend implementation:** is the Angular code well structured? | Reviews components, services and modules | R-FE-10…12, R-FE-15 | ✅ see R-FE-10…12, R-FE-15 |
| A9 | **Error handling & edge cases:** does the app handle errors gracefully, with useful feedback? | Registers with an existing email, uploads an invalid format, exceeds the size limit | R-ERR-01…05, R-FE-14 | ✅ API (Postman folder 4); UI: existing email, wrong password, form errors, SVG and > 2 MB refused in the browser, fake PNG refused by the server |

---

Every audit question is ready: the API with the Postman collection ([postman/README.md](../postman/README.md)), the
web app with the UI walk-through of 2026-10-25 (see [TODO.md](../TODO.md) §6).

---

## 4. Evaluation criteria (from the brief)

| Criterion | What is evaluated |
|---|---|
| ⚙️ Functionality | The role flow works; sellers can CRUD products and images; clients can browse |
| 🔐 Security | JWT/OAuth2, password hashing, ownership enforcement, CORS |
| 🧩 Architecture | Clean service boundaries; gateway and discovery configured; optional Kafka events |
| 🚫 Reliability | Proper error handling (no unhandled 5xx); health checks |
| 🎨 UX | Angular app is responsive; guards and interceptors implemented; clear validation |

---

## 5. mr-jenk — CI/CD requirements (Jenkins)

Added 2026-11-13 from the mr-jenk brief and its audit. Only the mandatory part: the optional bonus (parameterized and
distributed builds) is out of scope (team decision 2026-11-14). Plan: [MR-JENK.md](MR-JENK.md); decisions ADR-012 … ADR-017.
Status legend as above.

### 5.1 Requirements

| ID | Requirement | Status |
|---|---|---|
| R-CI-01 | Jenkins installed and configured (official image or Docker); build agents if necessary | ✅ `jenkins/`: Jenkins 2.580.2 LTS in Docker, JCasC, 2 SSH agents (2026-11-13) |
| R-CI-02 | A Jenkins job fetches the source code from the Git repository | ✅ multibranch job `buy01` checks out zone01 on each agent (2026-11-14) |
| R-CI-03 | A new commit triggers a build automatically | ✅ push → build after 31 s (branch scan every 2 minutes) |
| R-CI-04 | Backend tests (JUnit) run automatically in the pipeline | ✅ 86 unit + 43 integration tests in build #1 |
| R-CI-05 | Frontend tests run automatically (brief hints Jasmine/Karma; the project keeps Vitest, ADR-017 Accepted) | ✅ 59 Vitest tests with a JUnit report in build #1 |
| R-CI-06 | The pipeline fails when a test fails; a failure in any stage stops the pipeline | ✅ compile error and failing test each stopped the pipeline at Backend (`ci-failure-check` #1, #2) |
| R-CI-07 | Automatic deployment after a successful build (local server, AWS, Heroku …) | ✅ `main` #2 deployed automatically to https://localhost, smoke test 90/90 |
| R-CI-08 | Rollback strategy when a deployment fails | ✅ failed smoke test in #3 → automatic redeploy of `:stable` (#2), app kept running |
| R-CI-09 | Email or Slack notifications that clearly show build **and** deployment results | ✅ Discord message on every build: deployed (#5) and rolled back (#6) sent; Discord instead of email/Slack (ADR-014) |
| R-CI-10 | Jenkins permissions prevent unauthorized access or changes | ✅ no anonymous access, no sign-up, matrix roles admin / developer / viewer (verified 2026-11-13) |
| R-CI-11 | Sensitive data (API keys, passwords) in Jenkins credentials / environment variables, never in the repo | ✅ credentials store (`buy01-env` file, `discord-webhook`, `agent-ssh-key`; `gitea-login` removed 2026-12-02, the GitHub repo needs none) filled from git-ignored files; used via `withCredentials`, masked in the logs ("Masking supported pattern matches of $DISCORD_WEBHOOK") |
| R-CI-12 | Jenkinsfile well organized and readable, following best practices | ✅ reviewed (MR-JENK § 18): declarative, per-stage agents, helpers, limits, secrets only via `withCredentials` |
| R-CI-13 | Test reports clear, complete and stored for future reference | ✅ JUnit reports of all 3 test stages per build, 30 builds kept |

### 5.2 mr-jenk audit questions → requirements

| # | Audit question | Requirements | Ready? |
|---|---|---|---|
| J1 | Does the pipeline start and run successfully from start to finish? | R-CI-01, R-CI-02, R-CI-07 | ✅ |
| J2 | Does Jenkins respond appropriately to (intentional) build errors? | R-CI-06, R-CI-09 | ✅ |
| J3 | Are tests run automatically, and does the pipeline halt on a test failure? | R-CI-04, R-CI-05, R-CI-06 | ✅ |
| J4 | Does a new commit and push trigger the pipeline automatically? | R-CI-03 | ✅ |
| J5 | Is the application deployed automatically after a successful build, with a rollback strategy? | R-CI-07, R-CI-08 | ✅ |
| J6 | Are dashboard permissions set to prevent unauthorized access or changes? | R-CI-10 | ✅ |
| J7 | Is sensitive data secured with Jenkins secrets or environment variables? | R-CI-11 | ✅ |
| J8 | Is the Jenkinsfile well organized and understandable; are best practices followed? | R-CI-12 | ✅ |
| J9 | Are test reports clear, comprehensive and stored for future reference? | R-CI-13 | ✅ |
| J10 | Are notifications triggered on build and deployment events, and are they informative? | R-CI-09 | ✅ |

### 5.3 mr-jenk evaluation criteria (from the brief)

| Criterion | What is evaluated |
|---|---|
| ⚙️ Automation | Automatic code fetching and build triggering |
| 🧪 Testing integration | Automated tests and correct handling of failures |
| 🚀 Deployment | Reliable, repeatable deployment |
| 🔔 Notifications | Accurate, timely build and deployment updates |
| 🧩 Pipeline quality | Clear structure, proper stage configuration, maintainability |

---

## 6. safe-zone — Code quality requirements (SonarQube)

Added 2026-11-23 from the safe-zone brief and its audit. Plan: [SAFE-ZONE.md](SAFE-ZONE.md); proposed decisions
ADR-018 … ADR-022. Status legend as above. Nothing is built yet.

### 6.1 Requirements

| ID | Requirement | Status |
|---|---|---|
| R-SQ-01 | SonarQube runs locally in Docker (official image) | ✅ Community Build 26.11 + PostgreSQL 18.7 in `sonarqube/` (2026-12-02) |
| R-SQ-02 | SonarQube web interface accessible and configured for the project's codebase (backend + frontend) | ✅ http://localhost:9000; `safe-zone-backend` (Maven scanner, JaCoCo) and `safe-zone-frontend` (CLI scanner, Vitest lcov) analysed (2026-12-02) |
| R-SQ-03 | SonarQube integrated with the **GitHub** repository; analysis triggered on **every push** (webhooks or GitHub Actions) | ✅ GitHub Actions workflow `jenkins` on a self-hosted runner triggers Jenkins (tests + SonarQube gate) on every push and reports the result as a check: push `c10e6b9` → check `jenkins: success`, Jenkins `main` #17 15 s after the push (2026-12-09, SAFE-ZONE § 18) |
| R-SQ-04 | Code analysis automated in the CI/CD pipeline | ✅ *Code analysis* stage (backend ∥ frontend, every branch): `main` #15 analysed both projects, gate passed, then deployed (2026-12-03) |
| R-SQ-05 | The pipeline **fails** when SonarQube detects code quality or security issues (quality gate) | ✅ branch `sonar-gate-check` #2 (2026-12-03): planted bug → Frontend analysis FAILED on the gate, nothing after it ran |
| R-SQ-06 | SonarQube runs regularly (continuous monitoring) | 🟡 every push + nightly Jenkins build of `main` at 02:00 (no deploy); first nightly run after the merge (SAFE-ZONE § 20) |
| R-SQ-07 | Code review and approval process: changes reviewed and approved by a team member before merge | 🟡 `CODEOWNERS`, PR template and branch protection (1 code-owner approval, check `jenkins`, rules for admins) applied 2026-12-09, direct pushes to `main` refused; demo PR once the second member joins (SAFE-ZONE § 19) |
| R-SQ-08 | SonarQube permissions and access controls prevent unauthorized access to analysis results | ✅ sign-in required, private projects, read-only viewer, project-scoped tokens; checked with curl (SAFE-ZONE § 14) |
| R-SQ-09 | SonarQube rules (quality profiles, quality gate) configured correctly; issues identified accurately | ✅ Sonar way profiles found real issues (SAFE-ZONE § 15); gate `safe-zone` on all code + new code (§ 17) |
| R-SQ-10 | Code quality issues found by SonarQube are fixed and committed to the repository | ✅ all 14 findings fixed or reviewed (2026-12-02, SAFE-ZONE § 16); both projects 0 issues; reaches GitHub with the next push |
| R-SQ-11 | *(bonus)* Email or Slack notifications for analysis results | ❌ in scope? (Q7) |
| R-SQ-12 | *(bonus)* SonarQube integrated with the IDE for real-time feedback | ❌ in scope? (Q7) |

### 6.2 safe-zone audit questions → requirements

| # | Audit question | Requirements | Ready? |
|---|---|---|---|
| S1 | Is the SonarQube web interface accessible and configured for the project's codebase? | R-SQ-01, R-SQ-02 | ✅ both projects analysed |
| S2 | Is SonarQube integrated with GitHub, and does it trigger analysis on every push? | R-SQ-03 | ✅ |
| S3 | Is SonarQube configured correctly with Docker, and does it analyse code during the CI/CD pipeline? | R-SQ-01, R-SQ-04 | ✅ `main` #15 |
| S4 | Does the CI/CD pipeline analyse code correctly and fail on quality or security issues? | R-SQ-04, R-SQ-05 | ✅ `sonar-gate-check` #2 |
| S5 | Is there a code review and approval process? | R-SQ-07 | 🟡 `main` protected; PR #1 waits for the second member's approval |
| S6 | *Comprehension:* can the student explain the steps to set up SonarQube? | R-SQ-01, R-SQ-02 | ✅ answer + demo in [AUDIT-ANSWERS → safe-zone](AUDIT-ANSWERS.md#safe-zone--sonarqube-audit) |
| S7 | *Comprehension:* can the student describe the integration with CI/CD and GitHub? | R-SQ-03, R-SQ-04 | ✅ answer + demo in AUDIT-ANSWERS |
| S8 | *Comprehension:* can the student explain SonarQube's role in code analysis and quality improvement? | R-SQ-05, R-SQ-09, R-SQ-10 | ✅ answer + demo in AUDIT-ANSWERS |
| S9 | Are permissions set to prevent unauthorized access to analysis results? | R-SQ-08 | ✅ |
| S10 | Are rules configured correctly, and are issues identified accurately? | R-SQ-09 | ✅ |
| S11 | Are code quality issues addressed and committed to the repository? | R-SQ-10 | ✅ fixes in `514db65` on `main` |
| S12 | *(bonus)* Are notifications in place for analysis results? | R-SQ-11 | ❌ |
| S13 | *(bonus)* Are IDE integrations in place for real-time feedback? | R-SQ-12 | ❌ |

### 6.3 safe-zone assessment criteria (from the brief)

| Criterion | What is evaluated |
|---|---|
| Setup | SonarQube set up and configured with Docker |
| Integration | SonarQube integrated with the GitHub repository and the CI/CD pipeline |
| Analysis | Code quality and security issues detected effectively |
| Process | Code review and approval implemented |
