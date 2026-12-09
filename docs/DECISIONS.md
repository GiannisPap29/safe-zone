# Architecture Decision Records

Each ADR records **one** decision: the context, the options and (once agreed) the outcome.
Status values: `Proposed` (under discussion), `Accepted`, `Superseded`.

Decisions are made one at a time and recorded here.

| ADR | Title | Status |
|---|---|---|
| [001](#adr-001--monorepo-layout) | Monorepo layout | Accepted |
| [002](#adr-002--maven-build-structure) | Maven build structure | Accepted |
| [003](#adr-003--authentication--token-propagation) | Authentication & token propagation | Accepted |
| [004](#adr-004--database-per-service) | Database per service | Accepted |
| [005](#adr-005--image-storage) | Image storage | Accepted |
| [006](#adr-006--asynchronous-events-kafka) | Asynchronous events (Kafka) | Accepted |
| [007](#adr-007--api-path-convention) | API path convention | Accepted |
| [008](#adr-008--https) | HTTPS | Accepted |
| [009](#adr-009--angular-app-structure) | Angular app structure | Accepted |
| [010](#adr-010--java-version) | Java version | Accepted |
| [011](#adr-011--image-upload-validation) | Image upload validation | Accepted |
| [012](#adr-012--mr-jenk-jenkins-hosting-agents-and-security) | mr-jenk: Jenkins hosting, agents and security | Accepted |
| [013](#adr-013--mr-jenk-build-trigger) | mr-jenk: build trigger | Accepted |
| [014](#adr-014--mr-jenk-notifications) | mr-jenk: notifications | Accepted |
| [015](#adr-015--mr-jenk-deployment-and-rollback) | mr-jenk: deployment and rollback | Accepted |
| [016](#adr-016--mr-jenk-environments-and-build-parameters) | mr-jenk: environments and build parameters | Withdrawn |
| [017](#adr-017--mr-jenk-frontend-test-runner-in-ci) | mr-jenk: frontend test runner in CI | Accepted |
| [018](#adr-018--safe-zone-sonarqube-hosting-and-security) | safe-zone: SonarQube hosting and security | Accepted |
| [019](#adr-019--safe-zone-source-host-and-github-integration) | safe-zone: source host and GitHub integration | Accepted |
| [020](#adr-020--safe-zone-analysis-in-the-pipeline-and-quality-gate) | safe-zone: analysis in the pipeline and quality gate | Accepted |
| [021](#adr-021--safe-zone-code-review-and-approval) | safe-zone: code review and approval | Accepted |
| [022](#adr-022--safe-zone-notifications-and-ide-bonus) | safe-zone: notifications and IDE (bonus) | Proposed |

---

## ADR-001 — Monorepo layout

**Status: Accepted (2026-10-10). Not applied yet.**

**Context.** The repo root is `buy-01/`. All backend code lives in `ecommerce-platform/`, with
`docker-compose.yml` inside it. The front end needs a place.

**Decision.** Keep `ecommerce-platform/` as the backend folder name (no rename). Add `frontend/` next to it, and
put `docker-compose.yml` at the repo root, because it runs both backend and frontend.

```
buy-01/
├── docs/                 # documentation
├── ecommerce-platform/   # backend (Maven modules), name unchanged
├── frontend/             # Angular app (created later)
└── docker-compose.yml    # runs everything (moved up from ecommerce-platform/)
```

---

## ADR-002 — Maven build structure

**Context.** `ecommerce-platform/pom.xml` is an aggregator only. Each module separately inherits
`spring-boot-starter-parent` and repeats the Java version and the Spring Cloud BOM.
The aggregator lists `product-service` and `media-service`, which don't exist yet, so `mvn package` there fails.

**Status: Accepted (2026-10-10). Applied (2026-10-10).** **The root pom becomes both parent and aggregator.**

**Design.**

- `ecommerce-platform/pom.xml` inherits `spring-boot-starter-parent` and defines all versions **once**:
  `java.version` (21), `spring-cloud.version`, `jjwt.version`.
- It also holds the shared `<dependencyManagement>`: the Spring Cloud BOM, jjwt.
- Every module declares `<parent>` = the root pom and lists only the dependencies it needs, **without versions**.
- `<modules>` lists only modules that exist (product-service and media-service are added when they're created).
- One command builds everything:
  `mvn package` in `ecommerce-platform/`.

**Added later (2026-10-14).** The Maven Wrapper (`mvnw`, Maven 3.9.11, the same version as the Docker build), so
nobody needs Maven installed and everyone builds with the same version.

**Rejected.** Keeping the separate parents: versions repeated in every module, and the build stays manual.

---

## ADR-003 — Authentication & token propagation

**Status: Accepted (2026-10-10).** **Option B: the gateway and every service validate the JWT.**

**Context.** The brief asks for JWT/OAuth2 "at the gateway and propagated downstream", plus ownership checks
`sellerId == auth.subject`.

**Who does what:**

| Job | Where | How |
|---|---|---|
| **Login**: check the password, create the token | **user-service** | BCrypt check, then sign the JWT. Only user-service has the users DB and password hashes |
| **Validate the token** on every protected request | **gateway** (first) **+ each service** (again) | Verify the signature and expiry with the shared secret. Invalid or missing → **401** |
| **Permissions**: role and ownership | **each service** | e.g. product-service: role must be SELLER, and `product.userId` must equal the token's user → otherwise **403/404** |

**Propagation.** The gateway forwards the `Authorization: Bearer <token>` header unchanged to the service.

**Implementation (updated 2026-10-10).** No shared library: `common-security` was **removed**.

- **Token creation**: only user-service, with jjwt (`JwtService` now lives in user-service).
- **Token validation**: every validator (gateway, user-service, product-service, media-service) uses Spring's
  built-in **OAuth2 resource server** (`spring-boot-starter-oauth2-resource-server`), configured with the shared
  `JWT_SECRET` and HS256. Each service has its own small `SecurityConfig`. The gateway already works this way.

Why: no shared jar to build first, independent services, standard Spring code, and the same approach everywhere.
Cost: a similar `SecurityConfig` (~30 lines) in each service.

| | A. Gateway only | **B. Gateway + every service** ✅ | C. OAuth2 server (Keycloak) |
|---|---|---|---|
| Gateway checks JWT | ✅ | ✅ | ✅ |
| Services check JWT | ❌ trust `X-User-Id` header | ✅ verify the same JWT | ✅ resource servers |
| Safe if a service is called directly | ❌ | ✅ | ✅ |
| Complexity | low | low-medium | high |

**Why B.** A request that bypasses the gateway still needs a valid token. The extra work is small, because the code
is shared. It's stronger security for a quality result, even though the project runs locally (re-confirmed
2026-10-10 after discussing option A).

**Also (defense in depth).** In `docker-compose.yml`, only `frontend` (nginx, HTTPS 443; see ADR-008) publishes
a port. The gateway, the services, the MongoDBs and Kafka are reachable only inside the Docker network.

**Token content: Accepted (2026-10-10).**

| Claim | Value |
|---|---|
| `sub` | **userId** (was the email in the existing code; to be changed) |
| `email` | the user's email |
| `role` | `CLIENT` or `SELLER` |
| `iat` / `exp` | issued-at / expiry (24 h) |

The ownership check is therefore a direct comparison: `product.userId == token.sub` (the brief's
`sellerId == auth.subject`).

---

## ADR-004 — Database per service

**Status: Accepted (2026-10-08).** **One MongoDB container per service**: fully independent databases.

| Service | MongoDB container | Database | Collection |
|---|---|---|---|
| user-service | `mongo-users` | `users_db` | `users` |
| product-service | `mongo-products` | `products_db` | `products` |
| media-service | `mongo-media` | `media_db` | `media` (metadata only; image files are stored outside MongoDB) |

**Rules.**

- A service connects **only** to its own MongoDB container. No service reads another service's database.
- Cross-service data goes through APIs (or Kafka events), never through a shared database.
- Each container has its own Docker volume, so the data survives restarts.

**Why.** Physical isolation: if one database fails, only its service is affected. Credentials are separate, and the
service boundaries are clear and easy to demonstrate.

**Rejected.**

- One container with a separate database per service: the data is separated, but all services share one server.
- One shared database: no real separation between services.

**Cost.** Three MongoDB containers instead of one (more RAM, more Docker Compose config). This is acceptable for
a local project.

---

## ADR-005 — Image storage

**Status: Accepted (2026-10-08).** **Cloudflare R2** (S3-compatible object storage). The bucket will be created later.

**Constraint from the brief.** "Images stored in object storage (not in DB)." R2 meets this literally.

**Design.**

- media-service uploads, reads and deletes image files in an R2 bucket through the **S3 API**.
- `Media.imagePath` holds the file's key in the bucket. MongoDB (`media_db`) stores only the metadata.
- Images are served to the browser through `GET /media/images/{id}` (media-service), as the brief requires.
- No storage container in Docker Compose: R2 is an external service.

**Free tier (per month):** 10 GB storage, 1 M write operations, 10 M read operations, free egress. That is far
more than this project needs ([R2 pricing](https://developers.cloudflare.com/r2/pricing/)).

**Consequences to handle.**

- **Credentials:** the R2 account id, access key and secret key come from environment variables (`.env`, which is
  git-ignored). They are **never committed**. A committed `.env.example` lists the variable names.
- **Audit (A1: "download the project and run it with docker"):** the auditor needs R2 credentials to upload
  images. The README must explain how to provide them (e.g. how to create a free R2 bucket, or credentials
  handed over privately).
- Needs internet access to upload and serve images.

**Rejected.**

- Docker volume: simplest and offline, but not "object storage" in the literal sense.
- MinIO: no official Docker images since Oct 2025; repository archived Apr 2026.
- GridFS: violates "not in DB".

---

## ADR-006 — Asynchronous events (Kafka)

**Status: Accepted (2026-10-08).** **REST + Kafka.**

**Context.** Kafka is optional in the brief ("optional but recommended"; the learning objective is "asynchronous
communication where appropriate"). The audit questions don't mention it.

**Decision.** Services communicate in two ways:

| Type | Used for | Example |
|---|---|---|
| **REST** (synchronous, found through Eureka) | When the caller needs an answer right away | media-service asks product-service who owns a product (ownership check on image delete) |
| **Kafka** (asynchronous events) | When something happened and other services should react, without the caller waiting | product-service publishes `PRODUCT_DELETED` → media-service deletes that product's Media items and image files |

**Kafka setup.** A single broker in **KRaft mode** (no ZooKeeper), as one container.

**Events** (`PRODUCT_DELETED` agreed 2026-10-08; the other three added 2026-10-25):

| Event (topic) | Producer | Consumer | Reaction |
|---|---|---|---|
| `PRODUCT_DELETED { productId }` (`product-deleted`) | product-service | media-service | Delete all Media items with that `productId`, plus their image files |
| `PRODUCT_CREATED { productId, userId }` (`product-created`) | product-service | media-service | Audit log line only |
| `IMAGE_UPLOADED { mediaId, productId, userId, url }` (`image-uploaded`) | media-service, after every upload | product-service | For a product image: add `url` to `Product.imageUrls` (`$addToSet`) |
| `IMAGE_DELETED { mediaId, productId, userId, url }` (`image-deleted`) | media-service, after `DELETE /api/media/images/{id}` | product-service | Remove `url` from `Product.imageUrls` (`$pull`) |

Payloads are plain JSON strings, keyed by the product id (an avatar event by its media id), so the events of one
product stay in order. Publishing never fails the request: if Kafka is down, the failure is logged. Avatars
(no `productId`) are ignored by product-service.

**When it's built** (agreed 2026-10-10): product-service publishes `PRODUCT_DELETED` from the start, before
media-service exists. If Kafka is unreachable, the product is still deleted and the failure is logged; the
delete never fails because of Kafka.

**Why `imageUrls` is filled by events** (agreed 2026-10-25): the brief says images are "uploaded via Media
Service then linked here" (Product Service, `imageUrls[]`). The upload already tells media-service everything, so
it announces the image and product-service links it; the client never sends image URLs to product-service. Both
sides change `imageUrls` with single atomic updates, and `PUT /api/products/{id}` writes only the edited fields,
so an edit can't drop a URL linked at the same moment. Links are eventually consistent (a moment after the upload).

`PRODUCT_CREATED` is one of the brief's examples; nothing depends on it, it's only logged (audit).

**Rejected.**

- REST only: simpler, but no asynchronous communication.
- RabbitMQ: works too, but the brief names Kafka.
- Redis Pub/Sub: messages are lost if the consumer is down.

---

## ADR-007 — API path convention

**Context.** The existing code uses `/api/auth/register` and `/api/auth/login`. The brief writes `/auth/...`,
`/me`, `/products`, `/media/images`.

**Status: Accepted (2026-10-10).** **The brief's paths with `/api` in front, owned by each service.** The gateway
forwards them unchanged (no rewriting).

| Service | Method & path | Access |
|---|---|---|
| user-service | `POST /api/auth/register` | public |
| user-service | `POST /api/auth/login` | public |
| user-service | `GET /api/me`, `PUT /api/me` | authenticated |
| product-service | `GET /api/products` (optional filter `?userId={id}`), `GET /api/products/{id}` | public |
| product-service | `POST /api/products`, `PUT /api/products/{id}`, `DELETE /api/products/{id}` | SELLER, owner only |
| media-service | `POST /api/media/images` | SELLER |
| media-service | `GET /api/media/images/{id}`, `GET /api/media/images?productId={id}` (a product's images) | public |
| media-service | `DELETE /api/media/images/{id}` | SELLER, owner only |

**Gateway routing:**

| Path | Routed to |
|---|---|
| `/api/auth/**`, `/api/me` | user-service |
| `/api/products/**` | product-service |
| `/api/media/**` | media-service |

**Seller's own products** (agreed 2026-10-10): `GET /api/products?userId={id}`, a filter on the existing path,
not a new endpoint. The seller dashboard calls it with the logged-in user's id.

**Why.** `/api/...` = data and other paths = Angular pages, so the two never collide. It matches the existing code
(`/api/auth/...`), and the gateway routing stays simple.

**Rejected.**

- `/api` only at the gateway (it strips the prefix): needs rewriting and a change to the existing code.
- No prefix: API and page URLs collide (e.g. `/products`).

---

## ADR-008 — HTTPS

**Status: Accepted (2026-10-10).** **nginx (the `frontend` container) is the single HTTPS entry point.**

**Context.** The brief asks for HTTPS end-to-end (e.g. Let's Encrypt). The project runs locally, and Let's Encrypt
can't issue certificates for `localhost`, so a **self-signed certificate** is used. The browser shows a one-time
warning, which the README explains.

**Design.**

- nginx serves the Angular app **and** forwards `/api/...` to the gateway.
- Everything goes through `https://localhost` (pages) and `https://localhost/api/...` (API).
- Only nginx publishes a port (443). The gateway is not exposed either.

**Scope: what is encrypted.**

| Hop | Encrypted? |
|---|---|
| Browser / Postman → nginx | ✅ HTTPS |
| nginx → gateway → services → MongoDB / Kafka (inside the Docker network) | ❌ plain, on the private network |

This is "TLS terminated at the edge". Every connection from outside is HTTPS, but strictly speaking this is
**not** full end-to-end encryption. **Decided (2026-10-10): keep it simple.** No TLS inside the Docker network. The
private network isn't reachable from outside (only nginx publishes a port). The README explains this choice to the
auditor.

**Rejected.** A separate certificate on the gateway and on the frontend: two configs, two published ports.

---

## ADR-009 — Angular app structure

**Context.** The audit asks how "components, services and modules" are used.

**Code organisation: Accepted (2026-10-10).** **Standalone components** (the current Angular default),
organised by feature folders:

```
src/app/
├── core/        services (auth, API), guards, interceptors
├── shared/      reusable components (e.g. image preview)
└── features/
    ├── auth/        sign-in, sign-up
    ├── products/    public product grid
    ├── seller/      dashboard (product create/edit/delete)
    ├── media/       image management
    └── profile/     avatar
```

The README explains that standalone components are the modern replacement for NgModules (this covers the audit's
wording "modules").

**Rejected.** Classic NgModules per feature: the older style, with more boilerplate.

**UI library: Accepted (2026-10-10).** **Angular Material.** It has a built-in snackbar (`MatSnackBar`) for
upload, size and forbidden errors, and built-in inline form errors (`<mat-error>`) that work with Reactive Forms.
The layout is made responsive with CSS grid/flex.

**Rejected.** Bootstrap: it would need an extra library (`ng-bootstrap`) for Angular-friendly toasts, and the form
errors would have to be wired by hand.

---

## ADR-010 — Java version

**Status: Accepted (2026-10-08).**

**Decision.** Java **21 (LTS)** for all modules and the IDE.

**Why.** JDK 21 is the only JDK installed on the dev machine, and Spring Boot 3.5 supports it. The IntelliJ
project previously pointed at a non-existent "26" SDK; it is now aligned to 21.

**How.**

- The Spring Boot parent turns `java.version` into `maven.compiler.release=21`.
- Root pom (parent of all modules, ADR-002): `<java.version>21</java.version>`, inherited by every module.
- `.idea/misc.xml`: project SDK `21`, language level `JDK_21`.

---

## ADR-011 — Image upload validation

**Status: Accepted (2026-10-08).**

**From the brief.** `POST /media/images` is seller-only and accepts `image/*` up to 2 MB. Validate filenames and MIME
types, sniff the file header to verify the content, and reject non-images. The UI checks type and size before
calling the API. A wrong type or a file that's too large returns **400**.

**Allowed types (allow-list):** **JPEG, PNG, GIF, WEBP**. Everything else is rejected, **including SVG**: an SVG
is XML that can contain JavaScript (XSS risk).

**Maximum size:** 2 MB (Spring `2MB` = 2,097,152 bytes).

**Checks, in order:**

| # | Where | Check | If it fails |
|---|---|---|---|
| 1 | Angular | `file.type` is in the allow-list and `file.size` ≤ 2 MB, checked **before** calling the API | inline error / snackbar; no request sent |
| 2 | media-service | Spring multipart limit `max-file-size=2MB` | 400 |
| 3 | media-service | File isn't empty | 400 |
| 4 | media-service | Declared `Content-Type` is in the allow-list | 400 |
| 5 | media-service | **Magic bytes** (the file's first bytes) match the allowed format, so the content really is an image | 400 |
| 6 | media-service | The uploaded filename is **never used** for storage; a generated id (UUID) is used instead | – |

**Magic bytes:**

| Format | First bytes |
|---|---|
| JPEG | `FF D8 FF` |
| PNG | `89 50 4E 47 0D 0A 1A 0A` |
| GIF | `47 49 46 38` ("GIF8") |
| WEBP | `52 49 46 46` ("RIFF") … `57 45 42 50` ("WEBP") at byte 8 |

**Why several layers.** The UI check is only for user experience (Postman bypasses it). The `Content-Type` header
is set by the client and can lie. Only the magic-byte check verifies the real content.

---

## ADR-012 — mr-jenk: Jenkins hosting, agents and security

**Status: Accepted (2026-11-13): option A.** Details: [MR-JENK.md § 3 and § 7](MR-JENK.md).

**Context.** mr-jenk needs a Jenkins that builds, tests and deploys buy-01. The tests need Docker
(Testcontainers) and the deployment is Docker Compose on this machine. The audit downloads the project, so the
Jenkins setup must be reproducible, and it checks permissions and secret handling.

**Options.**

| Option | For | Against |
|---|---|---|
| A. Jenkins in Docker (`jenkins/jenkins:2.580.2-jdk21` + plugins + JCasC), agents in containers, host Docker socket on the build agent | Reproducible from the repo (`jenkins/` folder), matches the rest of the project, easy distributed builds | Socket access is root-equivalent on the host |
| B. Jenkins installed on the host (apt/war) | Simple first start | Manual setup, hard to reproduce for the auditor |
| C. Docker-in-Docker (`docker:dind`, Jenkins docs) | Isolated from host containers | Deploy lands inside the dind engine, not on the host; Testcontainers networking is harder; privileged container |

**Proposal.** Option A. Controller with 0 executors, UI on port 8090 (8080 is the gateway's dev port); two
inbound agents (`agent-backend`: JDK 21 + Docker CLI + socket; `agent-frontend`: Node 24.15.0). Security:
own user database without sign-up, no anonymous access, matrix authorization (`admin`, `developer`, `viewer`),
secrets only in the Jenkins credentials store, workspace cleaned after each build.

**Outcome (2026-11-13).** Option A as proposed. We demo on our own machine, but Jenkins is fully defined in the
repo (`jenkins/`: image, plugins, JCasC) so it also starts from a fresh clone. Accounts: one `admin` per team
member, plus demo `developer` and `viewer` accounts for the permissions check.

**Addendum (2026-11-13, phase 1 built).** The agents are **SSH agents** (`jenkins/ssh-agent` image, started by the
controller with the `agent-ssh-key` credential) instead of inbound agents: an inbound agent needs a secret that
only exists after the controller has started, SSH needs only a key pair generated by `jenkins/setup.sh`, and port
50000 isn't needed. Secrets are files in the git-ignored `jenkins/secrets/`, mounted by Compose in `/run/secrets/`
and read by `casc.yaml`; they never appear as environment variables. See [jenkins/README.md](../jenkins/README.md).

---

## ADR-013 — mr-jenk: build trigger

**Status: Accepted (2026-11-13): Gitea + Poll SCM.**

**Context.** The repository is on Gitea at `platform.zone01.gr`, not GitHub. A push webhook must reach Jenkins
over the internet; a Jenkins on a laptop behind NAT can't be reached without a tunnel, and we may not have
webhook rights on the zone01 repository.

**Options.** A. Poll SCM every 2 minutes (`pollSCM('H/2 * * * *')`). B. Gitea webhook (Gitea plugin) through a
public tunnel. C. Both: webhook when available, polling as the fallback.

**Proposal.** A as the baseline (always works, a push starts a build within ~2 minutes); add B (option C) only if
the team gets webhook rights and agrees on a tunnel.

**Outcome (2026-11-13).** The source stays on **Gitea (zone01)**; no GitHub mirror (the brief names GitHub only as
an example). Jenkins checks out over HTTPS with a Gitea access token stored as a Jenkins credential and polls the
repository every 2 minutes (option A). A webhook (option C) stays possible later, but isn't planned.

**Addendum (2026-11-13).** The job is a **Multibranch Pipeline**: every branch is built and tested, only `main` is
deployed. The "every 2 minutes" check is the multibranch **periodic scan**, which also discovers new branches. The
Gitea token is a **read-only** token of one team member (`gitea-token` credential).

**Addendum (2026-11-14): no token.** zone01's Gitea doesn't let students create access tokens. Moving to GitHub was
considered and rejected (two remotes to keep in sync, and the push trigger would still be polling).

**Correction (2026-11-14): zone01 login.** The first check that the repository can be cloned anonymously was wrong:
it had silently used the login saved on the developer's machine (`credential.helper store`). Without it the clone
fails; the repository is **private**. A read-only deploy key isn't possible either: zone01 offers no SSH (the
Clone menu shows only HTTPS and Tea CLI, and no port answers as an SSH server). Jenkins therefore clones over HTTPS
with a team member's **zone01 login**: credential `gitea-login` (user name from `jenkins/.env`, password from the
git-ignored `jenkins/secrets/gitea_password`). Accepted risk: Jenkins holds a personal school password, stored
encrypted, masked in logs and usable only through jobs that the two admins control.

**Addendum (2026-12-02): source moved to GitHub** (safe-zone, [ADR-019](#adr-019--safe-zone-source-host-and-github-integration)).
The job scans the public GitHub repository without a credential; polling every 2 minutes stays (GitHub can't reach a
local Jenkins). The `gitea-login` credential (zone01 password) was removed from Jenkins the same day.

---

## ADR-014 — mr-jenk: notifications

**Status: Accepted (2026-11-13): Discord.** Details: [MR-JENK.md § 8](MR-JENK.md).

**Options.** A. Email (Email Extension plugin, SMTP credentials in Jenkins). B. Slack (Slack Notification plugin,
bot token). C. Both.

**Proposal.** A first (no extra workspace needed; Mailpit for a local demo, a real SMTP account for the team),
B as an option. Messages on failure, fixed, deployment success and deployment failure with rollback; they name
the failed stage, the commit, the test summary and the deployed or restored image tag.

**Outcome (2026-11-13).** **Discord**, because the team already has a Discord server: a channel **webhook** (free,
no bot, no subscription). The webhook URL is a secret (anyone holding it can post), so it is stored as a Jenkins
*Secret text* credential and never committed. Sent with the Discord Notifier plugin (`discordSend`) or, without a
plugin, a `curl` POST of a JSON embed; the choice is made when phase 5 is built. Message content stays as in the
proposal (colour by result).

**Risk accepted.** The brief says "email or Slack". Discord is the same kind of team-chat notification, which
is what the audit checks ("are notifications triggered … are they informative?"); we explain the choice in the
README. Email can be added later with the Email Extension plugin if an auditor insists.

---

## ADR-015 — mr-jenk: deployment and rollback

**Status: Accepted (2026-11-13): local server, image tags `:<build>` / `:stable`, automatic rollback.** Details: [MR-JENK.md § 5](MR-JENK.md).

**Context.** The brief allows "a local server". Images today have no tag (`image: buy01-gateway`), so a new build
replaces the previous image and there is nothing to roll back to.

**Proposal.**

- Deploy to this machine with Docker Compose (`docker compose up -d --wait`, which already waits for every health
  check).
- Tag images per build: `docker-compose.yml` uses `image: buy01-<service>:${IMAGE_TAG:-latest}` (a small change
  to an existing file; `latest` keeps today's manual `docker compose up` working).
- After the deploy, a smoke test (Newman with the Postman `docker` environment). Success → tag the images
  `:stable`. Failure → redeploy `:stable` automatically, re-run the smoke test, mark the build FAILED and notify.
- Volumes are never removed by the pipeline. (A manual rollback with a `ROLLBACK_TO` parameter was planned; dropped
  with the bonus part, see ADR-016.)

**Agreed so far (2026-11-13).** Deployment target: this machine (local server), not AWS/Heroku. Only `main` is
deployed. CI deployments use the real Cloudflare R2 bucket; the smoke test removes the images it uploads.

**Outcome (2026-11-13).** The rollback design is accepted as proposed: images tagged with the build number,
re-tagged `:stable` after a passing smoke test, automatic redeploy of `:stable` when the deploy or the smoke test
fails. `docker-compose.yml` gets `image: buy01-<service>:${IMAGE_TAG:-latest}`
in phase 4.

---

## ADR-016 — mr-jenk: environments and build parameters

**Status: Withdrawn (2026-11-14).** Parameterized builds and extra environments were the brief's optional bonus. The
team decided not to do the bonus part, so this decision no longer applies: one environment (`buy01-production`,
port 443), no build parameters, no manual rollback by parameter (the automatic rollback of ADR-015 covers the
requirement). The number is kept so links stay valid.

---

## ADR-017 — mr-jenk: frontend test runner in CI

**Status: Accepted (2026-11-13): option A, keep Vitest.**

**Context.** The mr-jenk brief hints "Jasmine/Karma for Angular". The frontend (Angular 22) already uses
**Vitest** through `@angular/build:unit-test` (Angular's current default) with 59 tests.

**Options.** A. Keep Vitest; produce a JUnit XML report with the builder's `reporters` / `outputFile` options.
B. Switch to Karma + Jasmine (`@angular/build:karma`): rewrite the test setup, needs a headless Chrome on the agent.

**Proposal.** A. The brief's wording is a hint, not a requirement; Vitest gives the same result (automatic tests,
failing build on a failing test, JUnit report) without rewriting working tests or adding a browser to the agent.

---

## ADR-018 — safe-zone: SonarQube hosting and security

**Status: Accepted (2026-12-02), built in phase 1.** Details: [SAFE-ZONE.md § 3, § 8, § 14](SAFE-ZONE.md).

**Context.** The brief asks for SonarQube in Docker on the local machine. Community Build is free; the embedded H2
database is for trials only. SonarQube has no configuration-as-code, and starts with `admin` / `admin`.

**Options.** A. `docker run sonarqube` with H2. B. Own compose project `sonarqube/` with SonarQube Community Build +
PostgreSQL, configured by a Web API script. C. Add SonarQube to `jenkins/docker-compose.yml`.

**Proposal.** B: pinned images, UI on `127.0.0.1:9000` only, PostgreSQL not published, a shared Docker network with
Jenkins (scanner → `sonarqube:9000`, webhook → Jenkins). An idempotent `sonarqube/setup.sh` sets the admin password
from a git-ignored secret, *Force user authentication*, private projects, users (one admin per team member + demo
`viewer`), the quality gate, the Jenkins webhook (with secret) and per-project analysis tokens.

**Outcome (2026-12-02).** Option B as proposed: `sonarqube:26.11.0.134175-community` + `postgres:18.7-alpine`,
compose project `safe-zone-sonarqube`. Added while building: SonarQube's defaults let every signed-in user analyse,
create projects, change issues and review hotspots; `setup.sh` takes these four permissions away from `sonar-users`
(admins keep them, analysis per project for `sonar-administrators`). The quality gate (ADR-020) and the Jenkins webhook
(phase 3) are added later.

---

## ADR-019 — safe-zone: source host and GitHub integration

**Status: Accepted (2026-12-02): option A, GitHub is the main repository.** Revisits ADR-013 (Gitea only). Details: [SAFE-ZONE.md § 5](SAFE-ZONE.md).

**Context.** The safe-zone brief and audit ask explicitly for **GitHub** integration (webhooks or GitHub Actions,
analysis on every push) and a review/approval process. The repository is on zone01 Gitea (private, no tokens, no SSH).
A local SonarQube can't be reached by GitHub-hosted runners, and GitHub webhooks can't reach a local Jenkins.

**Options.** A. GitHub primary: PRs, reviews and branch protection on GitHub; GitHub Actions on a **self-hosted
runner** on this machine; Jenkins polls GitHub with a read-only token; zone01 receives `main` for submission.
B. zone01 primary, GitHub mirror with Actions. C. zone01 only, Gitea branch protection.

**Proposal.** A. It answers the GitHub audit questions literally, the runner needs no public URL, and Jenkins no longer
needs a personal zone01 password (the accepted risk of ADR-013). Open: private repo + Student Pack (branch protection
on private repos needs Pro — to verify) or public repo.

**Outcome (2026-12-02).** Option **A**. Staying on zone01 only (C) was considered first and dropped because the audit
asks for a GitHub repository. Repository: **https://github.com/GiannisPap29/safe-zone**, **public** (branch protection
and required reviews are free on public repos; the git history was checked: no secret was ever committed, only the
`change-me` placeholders of `.env.example`). Work goes through pull requests on GitHub; zone01
(`gpapadopoulos/safe-zone`) receives `main` for submission. The Jenkins job `buy01` scans the GitHub repository every
2 minutes over HTTPS **without a credential** (public repo; plain Git, so no GitHub API rate limit). The branch source
id `buy01-zone01-gitea` is kept so the branch jobs keep their history.

**Addendum (2026-12-09): GitHub Actions (Q5, option A).** A self-hosted runner on our machine (`github-runner/`) runs
the workflow `.github/workflows/jenkins.yml` on every push: it starts Jenkins' branch scan, waits for Jenkins' build of
that commit and passes or fails with it (check `jenkins`). Jenkins stays the only place that builds, analyses and
deploys; the 2-minute scan stays as the fallback. Options B (a second analysis in Actions) and C (a webhook relay such
as smee.io) were rejected. Public-repo safety: `push` trigger only, no checkout, read-only `GITHUB_TOKEN`, approval for
all outside contributors' fork workflows, Jenkins account `github-actions` limited to Read + Build. Details: SAFE-ZONE § 18.

---

## ADR-020 — safe-zone: analysis in the pipeline and quality gate

**Status: Accepted (2026-12-02).** Details: [SAFE-ZONE.md § 4, § 7, § 17](SAFE-ZONE.md).

**Context.** Community Build analyses only one branch per project (no branch/PR analysis). The project has no
coverage reports yet. The pipeline must fail when SonarQube finds issues.

**Proposal.**
- Two projects: `safe-zone-backend` (sonar-maven-plugin, JaCoCo) and `safe-zone-frontend` (SonarScanner CLI, Vitest
  `lcov`).
- Jenkins: *Code analysis* (backend ∥ frontend) and *Quality gate* (`waitForQualityGate abortPipeline: true`) after
  *Integration tests*, before *Docker images*: a red gate stops the build and nothing is deployed.
- `main` → the main projects; PRs / other branches → throw-away keys `…-pr-<n>` (no third-party branch plugin).
- Rules: built-in **Sonar way** profiles; custom gate `safe-zone` on new code (Sonar way conditions, coverage ≥ 80 %).
- Continuous monitoring: every push plus a nightly analysis of `main`.

**Outcome (2026-12-02).** Accepted with these changes, found while building (SAFE-ZONE § 17):
- Gate `safe-zone` = **all code**: no reliability issue, no security issue, all hotspots reviewed; **new code**: the
  Sonar way conditions. The first findings were fixed before the gate was enforced (SAFE-ZONE § 16).
- The scanners fail the stage themselves (`sonar.qualitygate.wait=true`) instead of `waitForQualityGate` + webhook:
  it works for the two parallel analyses and needs no inbound webhook to Jenkins.
- Non-`main` branches use `…-branch-<name>` projects (Jenkins builds branches, not PRs), created by the technical user
  `jenkins-ci` (analyse + create projects only; admin of what it creates) and deleted by `main` builds when the branch
  is gone. `main` keeps project-scoped analysis tokens.
- Frontend scanner: `@sonar/scan` (npm) on the agent's JDK 21; JRE provisioning off (SonarSource advice).

---

## ADR-021 — safe-zone: code review and approval

**Status: Accepted (2026-12-09).** Depends on ADR-019. Details: [SAFE-ZONE.md § 6, § 19](SAFE-ZONE.md).

**Proposal.** `main` protected: changes only through pull requests, at least **1 approval** from the other team
member, stale approvals dismissed on new commits, required status checks (SonarQube quality gate + Jenkins build),
no force pushes, rules apply to admins. `CODEOWNERS` and a PR template with a checklist. False positives are marked
in SonarQube with a reason and reviewed in the PR.

**Outcome (2026-12-09).** As proposed, rules also for admins (team decision). The required status check is the GitHub
Actions check `jenkins` (ADR-019 addendum), which carries Jenkins' tests and SonarQube gate; the branch must be up to
date before merging; the approval must come from a code owner who didn't push last; conversations must be resolved.
The protection is versioned in `.github/branch-protection.json`; merged branches are deleted automatically.

---

## ADR-022 — safe-zone: notifications and IDE (bonus)

**Status: Proposed (2026-11-23).** In scope only if the team agrees (Q7). Details: [SAFE-ZONE.md § 10](SAFE-ZONE.md).

**Proposal.** Notifications: the existing Discord message (ADR-014) gains the quality-gate result; SonarQube email
notifications via SMTP optional. IDE: SonarQube for IDE (VS Code / IntelliJ) in connected mode to the local
SonarQube, recommended in `.vscode/extensions.json`; tokens stay in each developer's IDE.
