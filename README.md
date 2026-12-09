# buy-01 — E-Commerce Marketplace

A marketplace built as **Spring Boot microservices** with an **Angular** front end.
Users register as **CLIENT** (browse products) or **SELLER** (manage their own products and product images).

> **Status:** the backend is complete and runs with one `docker compose up`: discovery, gateway, User, Product and
> Media services, three MongoDB databases, Kafka and nginx (HTTPS). It has unit and integration tests and a
> Postman collection. The Angular app (served by nginx in Docker) has the home page, the product listing with
> images, sign-in / sign-up, a persistent session and the seller dashboard (create, edit, delete products); product images
> (preview, upload, remove) and a "My images" page; profile editing and seller avatar upload with backend ownership
> validation. Every page was checked in the browser and at phone width. See [docs/ROADMAP.md](docs/ROADMAP.md).

> **mr-jenk (started 2026-11-13):** this repository continues buy-01 with a **Jenkins CI/CD pipeline**: fetch the
> code on every push, build, run the backend and frontend tests, deploy with Docker Compose on a local server, roll
> back when the deployment fails and notify the team. Status: **working** (2026-11-14). See
> [mr-jenk — Jenkins CI/CD](#mr-jenk--jenkins-cicd) and [docs/MR-JENK.md](docs/MR-JENK.md).

> **safe-zone (started 2026-11-23):** adds **SonarQube** code-quality and security analysis: SonarQube in Docker
> (<http://localhost:9000>), analysis of every push in the Jenkins pipeline with the quality gate `safe-zone` (a red
> gate fails the build and the GitHub check `jenkins`), GitHub integration through a GitHub Actions runner, and a
> pull-request review and approval process (`main` protected). Status: **working** (2026-12-09); left: nightly
> analysis, the first reviewed pull request. Start everything with [`./stack.sh setup`](#set-up-everything-from-a-fresh-clone).
> Plan: [docs/SAFE-ZONE.md](docs/SAFE-ZONE.md).

---

## Documentation

| Document | What it covers |
|---|---|
| [docs/REQUIREMENTS.md](docs/REQUIREMENTS.md) | **Baseline:** brief requirements + audit questions, with status |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Current state and the agreed target architecture |
| [docs/DECISIONS.md](docs/DECISIONS.md) | Architecture decisions (ADRs): what was chosen and why |
| [docs/API.md](docs/API.md) | Implemented endpoints and the endpoints the brief requires |
| [docs/DATA-MODEL.md](docs/DATA-MODEL.md) | Database design (User, Product, Media) |
| [docs/DESIGN.md](docs/DESIGN.md) | Frontend design system: colours, type, components, motion |
| [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md) | Toolchain versions, ports, build/run, tests, git hygiene |
| [postman/README.md](postman/README.md) | Postman collection and environments: import and run |
| [docs/ROADMAP.md](docs/ROADMAP.md) | Requirement checklist and known issues |
| [docs/MR-JENK.md](docs/MR-JENK.md) | **mr-jenk:** Jenkins CI/CD plan — pipeline, tests, deployment, rollback, notifications, security |
| [docs/SAFE-ZONE.md](docs/SAFE-ZONE.md) | **safe-zone:** SonarQube plan — Docker setup, pipeline quality gate, GitHub integration, review process, security |
| [TODO.md](TODO.md) | Remaining work: frontend, end-to-end tests, audit dry run; mr-jenk checklist (§ 8); safe-zone checklist (§ 9) |

---

## Tech stack

| Layer | Technology | Status |
|---|---|---|
| Language / runtime | Java 21 (LTS) | ✅ |
| Backend framework | Spring Boot 3.5.16, Spring Cloud 2025.0.3 | ✅ |
| Service discovery | Netflix Eureka | ✅ |
| API gateway | Spring Cloud Gateway (WebFlux) | ✅ JWT check, CORS, routes to the 3 services |
| Security | Spring Security, JWT (created with jjwt 0.12.6, validated with Spring OAuth2 resource server), BCrypt | ✅ |
| Database | MongoDB 8.2, one container per service | ✅ |
| Image storage | Cloudflare R2 (S3 API, AWS SDK v2) | ✅ |
| Messaging | Apache Kafka 4.0 (KRaft, single broker) | ✅ `PRODUCT_CREATED`, `PRODUCT_DELETED`, `IMAGE_UPLOADED`, `IMAGE_DELETED` |
| Front end | Angular 22 (standalone components, signals) + Angular Material 22 | 🟡 home, product listing, sign-in, sign-up |
| HTTPS / web server | nginx, self-signed certificate, rate limiting | ✅ |
| Containers | Docker Compose | ✅ all 10, frontend included (served by nginx) |
| Tests | JUnit 5, Mockito, Testcontainers; Postman / Newman | ✅ backend |
| CI/CD (mr-jenk) | Jenkins 2.580.2 LTS in Docker (local server), source on GitHub, Docker Compose deployment, Discord notifications | ✅ working ([docs/MR-JENK.md](docs/MR-JENK.md)) |
| Code quality (safe-zone) | SonarQube Community Build 26.11 + PostgreSQL 18 in Docker, quality gate in Jenkins, GitHub Actions self-hosted runner, branch protection | ✅ working ([docs/SAFE-ZONE.md](docs/SAFE-ZONE.md)) |

Why each was chosen: [docs/DECISIONS.md](docs/DECISIONS.md).

---

## Services & ports

Every part of the system, today and planned. **Local port** = where it listens when you run it on your machine
(`./mvnw spring-boot:run`, `ng serve`). In Docker Compose only nginx publishes a port (**443**, HTTPS); everything
else is reachable only inside the Docker network, by container name
([ADR-003](docs/DECISIONS.md#adr-003--authentication--token-propagation),
[ADR-008](docs/DECISIONS.md#adr-008--https)).

| Service | What it does | Local port | Docker (container : port) | Status |
|---|---|---|---|---|
| discovery | Eureka service registry | 8761 | `discovery:8761` | ✅ |
| gateway | Single entry point for `/api/**`: JWT check, routing, CORS | 8080 | `gateway:8080` | ✅ |
| user-service | Register, login (issues JWT), `GET/PUT /api/me` | 8081 | `user-service:8081` | ✅ |
| product-service | Product CRUD with `imageUrls`, publishes `PRODUCT_CREATED` / `PRODUCT_DELETED` | 8082 | `product-service:8082` | ✅ |
| media-service | Image upload/serve/delete (files in Cloudflare R2), publishes `IMAGE_UPLOADED` / `IMAGE_DELETED`, consumes `PRODUCT_DELETED` | 8083 | `media-service:8083` | ✅ |
| mongo-users | Database of user-service (`users_db`) | 27017 * | `mongo-users:27017` | ✅ in root `docker-compose.yml` |
| mongo-products | Database of product-service (`products_db`) | 27018 * | `mongo-products:27017` | ✅ in root `docker-compose.yml` |
| mongo-media | Database of media-service (`media_db`) | 27019 * | `mongo-media:27017` | ✅ in root `docker-compose.yml` |
| kafka | Message broker (KRaft, single node) | 9092 * | `kafka:9092` | ✅ in root `docker-compose.yml` |
| nginx | HTTPS entry point (self-signed certificate): forwards `/api/**` to the gateway, serves the static site | – | `nginx:443` → **published 443** | ✅ |
| frontend | Angular app; in Docker its build is served by nginx | 4200 (`ng serve`) | (inside `nginx`) → **https://localhost** | ✅ |

\* Each service has its own MongoDB container ([ADR-004](docs/DECISIONS.md#adr-004--database-per-service)),
started from the root `docker-compose.yml`; inside Docker all three listen on 27017 under their own container name.
The main `docker-compose.yml` publishes no ports. For local runs, `docker-compose.dev.yml` publishes MongoDB on
27017 / 27018 / 27019, Kafka on 9092, Eureka on 8761 and the gateway on 8080.

---

## Repository layout

**Today:**

```
buy-01/
├── README.md                 ← you are here
├── stack.sh                  ← one entry point: setup / start / stop / status of all the parts below
├── docker-compose.yml        ← all containers (5 services, 3 MongoDB, Kafka, nginx); publishes only 443
├── docker-compose.dev.yml    ← local development: publishes MongoDB, Kafka, Eureka and gateway ports
├── .env.example              ← template for .env (secrets, git-ignored)
├── nginx/                    ← HTTPS entry point: Dockerfile (builds the Angular app), nginx.conf, certificate script
├── .dockerignore             ← build context of the nginx image (only frontend/ and nginx/)
├── postman/                  ← Postman collection + local/docker environments, sample upload files
├── Jenkinsfile               ← mr-jenk: the CI/CD pipeline (build, tests, deploy, rollback, Discord)
├── jenkins/                  ← mr-jenk: Jenkins controller + 2 agents (Docker, configured as code), setup.sh
├── sonarqube/                ← safe-zone: SonarQube + PostgreSQL (Docker), setup.sh (configuration via the Web API)
├── github-runner/            ← safe-zone: GitHub Actions self-hosted runner (Docker), setup.sh
├── .github/                  ← safe-zone: workflow (push → Jenkins), CODEOWNERS, PR template, branch protection
├── docs/                     ← project documentation
├── frontend/                 ← Angular app (Node.js ≥ 22.22.3 or ≥ 24.15)
└── ecommerce-platform/       ← Maven multi-module backend
    ├── pom.xml               ← parent + aggregator pom
    ├── mvnw, mvnw.cmd        ← Maven Wrapper (Maven 3.9.11)
    ├── .dockerignore         ← each module has a Dockerfile (build context: ecommerce-platform/)
    ├── discovery/            ← Eureka server            :8761
    ├── gateway/              ← API gateway              :8080
    ├── user-service/         ← auth, profile            :8081
    ├── product-service/      ← products                 :8082
    └── media-service/        ← images                   :8083
```

**Agreed target** ([ADR-001](docs/DECISIONS.md#adr-001--monorepo-layout), partly applied):

```
buy-01/
├── docs/
├── ecommerce-platform/       ← backend
├── frontend/                 ← Angular app
└── docker-compose.yml        ← runs everything
```

---

## Set up everything from a fresh clone

One script, [`stack.sh`](stack.sh), sets up and starts the whole project in the order the parts depend on each other.
Each part keeps its own folder, Docker Compose project, secrets and data:

| # | Part | Folder | Compose project | Where |
|---|---|---|---|---|
| 1 | SonarQube + PostgreSQL (code analysis) | [`sonarqube/`](sonarqube/README.md) | `safe-zone-sonarqube` | <http://localhost:9000> (this machine only) |
| 2 | Jenkins + 2 build agents (CI/CD) | [`jenkins/`](jenkins/README.md) | `buy01-jenkins` | <http://localhost:8090> (this machine only) |
| 3 | GitHub Actions runner (push → Jenkins → check `jenkins`) | [`github-runner/`](github-runner/README.md) | `safe-zone-github-runner` | no port: it connects out to GitHub |
| 4 | The app (10 containers) | root [`docker-compose.yml`](docker-compose.yml) | `buy01-production` | <https://localhost> — **deployed by Jenkins** from `main` |

SonarQube comes first because the Jenkins agents join its Docker network and Jenkins reads its tokens; the runner
joins Jenkins' network. Everything secret lives in **git-ignored files** that you create after cloning
(`.env`, `*/.env`, `*/secrets/`); nothing secret is in the repository and the script never prints a secret.

**You need**

- Linux with Docker and Compose v2 (`docker compose version`); your user in the `docker` group.
- `git`, `openssl`, `ssh-keygen`, `curl`, `python3`.
- The GitHub CLI signed in with admin rights on the repository: `gh auth login` (to register the runner).
- `vm.max_map_count` ≥ 524288 for SonarQube: `sudo sysctl -w vm.max_map_count=524288` (add it to
  `/etc/sysctl.conf` to keep it).
- Free ports **443** (app), **8090** (Jenkins) and **9000** (SonarQube).
- A Cloudflare R2 bucket (or the team's R2 values) and a Discord channel webhook.
- Java, Maven and Node are **not** needed: they run inside the containers.

**1. Clone** (into the folder `buy-01`)

```bash
git clone https://github.com/GiannisPap29/safe-zone.git buy-01
cd buy-01
```

**2. The application's secrets: `.env` at the repo root**

```bash
cp .env.example .env
```

| Variable | Value | How to get it |
|---|---|---|
| `JWT_SECRET` | random, ≥ 32 bytes | `openssl rand -base64 32` |
| `MONGO_ROOT_USERNAME` | any name (letters, digits, `-`, `_`) | your choice, e.g. `buy01admin` |
| `MONGO_ROOT_PASSWORD` | any password (letters, digits, `-`, `_`) | `openssl rand -hex 16` |
| `R2_ENDPOINT` | `https://<account-id>.r2.cloudflarestorage.com` | Cloudflare → R2 overview → Account ID ([details](#run-with-docker-step-by-step), step 3) |
| `R2_ACCESS_KEY_ID`, `R2_SECRET_ACCESS_KEY` | R2 API token keys | R2 → Manage API tokens → *Object Read & Write* for the bucket |
| `R2_BUCKET` | bucket name | e.g. `buy-01` |

The `*_MONGODB_URI` lines are only for running the services without Docker; Jenkins and Docker Compose ignore them.
Jenkins gives this whole file to the deployment as the `buy01-env` credential.

**3. First run: the script creates the settings files and stops**

```bash
./stack.sh setup
```

It creates (and never overwrites) `sonarqube/.env`, `jenkins/.env` and `jenkins/secrets/` (random passwords, the
SSH key pair controller → agents), starts nothing, and lists what you fill in:

| File | What you do |
|---|---|
| `sonarqube/.env` → `SONAR_ADMIN1_ID`, `SONAR_ADMIN2_ID` | **set** one SonarQube admin user name per team member |
| `jenkins/.env` → `JENKINS_ADMIN1_ID`, `JENKINS_ADMIN2_ID` | **set** one Jenkins admin user name per team member |
| `jenkins/secrets/discord_webhook` | **write** the Discord webhook URL (step 4) |
| `jenkins/secrets/*_password` | optional: replace with your own (≥ 12 characters) |

`DOCKER_GID` and `JENKINS_AGENT_SSH_PUBKEY` in `jenkins/.env` are filled in for you; you don't need an SSH key of
your own.

**4. Write the Discord webhook** (nothing is shown or kept in the shell history):

```bash
read -rsp 'Discord webhook URL: ' w && printf '%s' "$w" > jenkins/secrets/discord_webhook && unset w; echo
```

Discord webhook: channel ⚙️ *Edit Channel* → *Integrations* → *Webhooks* → *New Webhook* → *Copy Webhook URL*.
Jenkins needs no Git login: the GitHub repository is public
([ADR-019](docs/DECISIONS.md#adr-019--safe-zone-source-host-and-github-integration)).

Optional check before starting (prints no secret):

```bash
# GitHub without a login (as Jenkins does it): prints one line ending in refs/heads/main
git -c credential.helper= ls-remote https://github.com/GiannisPap29/safe-zone.git refs/heads/main
# Discord: prints 204 and posts a test message
curl -s -o /dev/null -w '%{http_code}\n' -H 'Content-Type: application/json' -d '{"content":"buy01 Jenkins: test"}' "$(cat jenkins/secrets/discord_webhook)"
```

**5. Second run: set up and start everything**

```bash
./stack.sh setup
```

| Step | What happens | First time |
|---|---|---|
| 1/4 SonarQube | [`sonarqube/setup.sh`](sonarqube/README.md): passwords, start, then through the Web API: admin password changed, sign-in required, private projects, team admins + read-only `viewer`, projects `safe-zone-backend` / `safe-zone-frontend` with one analysis token each, quality gate `safe-zone`, technical user `jenkins-ci` | ~1–2 min |
| 2/4 Jenkins | builds the images and starts the controller and the agents (configured as code: users, credentials, job `buy01`) | a few minutes |
| 3/4 Runner | [`github-runner/setup.sh`](github-runner/README.md): Jenkins API token for the `github-actions` account, runner registration on GitHub, start; waits until GitHub lists it online | ~30 s |
| 4/4 App | started only when it was deployed before; on a new machine Jenkins deploys it (below) | — |

The script is safe to run again: it only adds what is missing.

**6. Use it**

- **Jenkins** <http://localhost:8090>: sign in with an admin name from `jenkins/.env` and its password from
  `jenkins/secrets/admin1_password` (or `admin2_password`). There is no setup wizard and no sign-up page. Job
  `buy01` scans GitHub every 2 minutes; the first `main` build runs the tests and the SonarQube analysis, then
  builds the images and deploys the app (it also downloads the Maven and npm dependencies, so it takes longer).
- **The app** <https://localhost> once that build is green (accept the self-signed certificate once).
- **SonarQube** <http://localhost:9000>: sign in with an admin name from `sonarqube/.env` and
  `sonarqube/secrets/admin1_password` (or `admin2_password`); the read-only demo account is `viewer`
  (`sonarqube/secrets/viewer_password`).
- **GitHub:** every push shows the check **`jenkins`** (Actions tab); how changes reach `main`:
  [review process](#how-changes-reach-main-review-process).

**Every day**

| Command | What it does |
|---|---|
| `./stack.sh status` | containers and their health, per part, and the URLs |
| `./stack.sh stop` | stops all four parts (app first); containers, volumes and data are kept |
| `./stack.sh start` | starts them again in order, e.g. after a reboot (~1 min, the app ~1 min more until healthy) |

Don't run a manual `docker compose up` of the app at the same time: both use port 443.

**Changing a value later:** edit the file, then `docker compose -f jenkins/docker-compose.yml up -d --force-recreate jenkins`
(the secrets are read when the controller starts). If your user id is not 1000, run `chmod 644 .env` so the Jenkins
container (uid 1000) can read the application's `.env`.

**Where to look:** a build's **Stages** view (skipped stages shown as skipped), *Test Result*, the build description
("deployed #N (now :stable)" / "deploy #N failed, rolled back to #M"), the Discord channel, and the SonarQube
project of the branch (`safe-zone-<backend|frontend>` for `main`).

---

## Run with Docker (step by step)

The app alone, without Jenkins, SonarQube and the runner — for example to try it quickly. With the full set-up
above, Jenkins deploys the app instead; don't run both at once (port 443).

This is the way to run the whole project, e.g. for the audit. You only need **git** and **Docker** with Compose v2
(`docker compose version`). Java and Maven are not needed: the images build the code.

**1. Clone and create `.env`**

```bash
git clone <repository-url> buy-01
cd buy-01
cp .env.example .env
```

**2. Fill in `.env`** (it is git-ignored; never commit it)

| Variable | Value |
|---|---|
| `JWT_SECRET` | A random string of at least 32 bytes: `openssl rand -base64 32` |
| `MONGO_ROOT_USERNAME`, `MONGO_ROOT_PASSWORD` | Any values (letters, digits, `-`, `_`). The databases are created with them on the first start |
| `R2_ENDPOINT`, `R2_ACCESS_KEY_ID`, `R2_SECRET_ACCESS_KEY`, `R2_BUCKET` | Cloudflare R2, see step 3 |

The `*_MONGODB_URI` lines are only for running the services without Docker; Docker ignores them.
If a required value is missing, `docker compose` stops and names it.

**3. Cloudflare R2 values** (image storage, [ADR-005](docs/DECISIONS.md#adr-005--image-storage))

Product images are stored in a Cloudflare R2 bucket, outside Docker. Either ask the team for the four values
(shared privately, never in a chat that is saved), or use your own free Cloudflare account:

1. Cloudflare dashboard → **R2 Object Storage** → **Create bucket** (any name, e.g. `buy-01`) → `R2_BUCKET`.
2. R2 overview page → copy the **Account ID** → `R2_ENDPOINT=https://<account-id>.r2.cloudflarestorage.com`
   (without the bucket name).
3. R2 → **Manage API tokens** → **Create Account API token**: permission **Object Read & Write**, limited to that
   bucket. The page shows the **Access Key ID** and **Secret Access Key** once → `R2_ACCESS_KEY_ID`,
   `R2_SECRET_ACCESS_KEY`. (The "Token value" shown there is not needed.)

`docker compose` refuses to start without these four values. With wrong values everything starts, but image
uploads return 503 ("Image storage unavailable").

**4. Start**

```bash
docker compose up -d --build --wait
```

- The first build takes a few minutes (Maven downloads the dependencies); later starts take about 1 minute.
- `--wait` returns when all 10 containers are healthy. Allow up to ~30 s more until the gateway sees every service in
  Eureka (the API answers 503 until then).
- `docker compose ps` shows each container and its health.

**5. Use it** — everything goes through **<https://localhost>** (only port 443 is published):

- The web app: **<https://localhost>** (sign up, sign in, products). nginx serves the Angular build made inside the
  image, so no Node.js is needed on your machine.

- API: `https://localhost/api/...`, e.g. `curl -k https://localhost/api/products`. All endpoints: [docs/API.md](docs/API.md).
- **Postman:** import the collection and the `docker` environment from [postman/](postman/README.md) and run it.
- The certificate is self-signed, generated on the first start: the browser shows a warning (accept it once);
  with curl use `-k`; in Postman turn off *SSL certificate verification*.
- There is no HTTP listener: `http://localhost` is not served by this project.
- nginx limits each IP to 10 login/register requests and 30 uploads per minute (bursts of 20 allowed); over the
  limit it answers 429.

**6. Stop**

```bash
docker compose down        # keeps the data (volumes)
docker compose down -v     # also deletes the databases and the certificate
```

---

## Run locally (development)

Requires JDK 21 and Docker (Maven comes with the wrapper, `./mvnw`). See [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md).
The infrastructure runs in Docker with its ports published; the services run on your machine, so they restart fast.

```bash
# 0. Once: cp .env.example .env and fill it in (the *_MONGODB_URI lines must use the MONGO_ROOT_* credentials)

# 1. Infrastructure: the three MongoDB containers and Kafka, with their ports published
docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d mongo-users mongo-products mongo-media kafka

# 2. Services (each in its own terminal)
cd ecommerce-platform
./mvnw -f discovery/pom.xml spring-boot:run
./mvnw -f user-service/pom.xml spring-boot:run
./mvnw -f product-service/pom.xml spring-boot:run   # publishes to Kafka on :9092; deletes still work without it
./mvnw -f media-service/pom.xml spring-boot:run     # needs the R2_* values in .env
./mvnw -f gateway/pom.xml spring-boot:run
```

API on <http://localhost:8080/api/...> (Postman: the `local` environment). Eureka dashboard: <http://localhost:8761>.

**Frontend** (needs Node.js **≥ 22.22.3** or **≥ 24.15**; older versions are refused by the Angular CLI):

```bash
cd frontend
npm ci
npm start          # ng serve on http://localhost:4200; /api is proxied to the gateway on :8080
```

The backend must be running (locally or in Docker with the dev file), because `proxy.conf.json` forwards `/api`
to `http://localhost:8080`.

To run everything in Docker but still reach the gateway on 8080 and Eureka on 8761, add the dev file:
`docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d --build --wait`.

---

## How changes reach `main` (review process)

`main` is protected ([ADR-021](docs/DECISIONS.md#adr-021--safe-zone-code-review-and-approval),
[`.github/branch-protection.json`](.github/branch-protection.json)); the rules apply to admins too.

1. Work on a branch and push it: `git switch -c my-change` … `git push github my-change`.
2. Every push runs the check **`jenkins`** (GitHub Actions on our runner → Jenkins: tests and the SonarQube quality
   gate `safe-zone`, on a SonarQube project of its own for the branch).
3. Open a pull request on GitHub; the template asks what changed, how it was tested and the checklist.
4. The **other** team member reviews (code + SonarQube results) and approves — a code owner
   ([`.github/CODEOWNERS`](.github/CODEOWNERS)) who didn't push the last commit. New commits dismiss the approval.
5. Merge only when `jenkins` is green, the branch is up to date with `main` and the review conversations are resolved.
   The branch is deleted; the push to `main` builds and **deploys** (and removes the branch's SonarQube projects).

## Tests

| What | Command | Needs |
|---|---|---|
| Unit tests (74) | `cd ecommerce-platform && ./mvnw test -Dtest='!*IntegrationTest' -Dsurefire.failIfNoSpecifiedTests=false` | JDK 21 |
| Unit + integration tests (114) | `cd ecommerce-platform && ./mvnw test` | JDK 21, Docker running |
| Frontend unit tests (Vitest) | `cd frontend && npm test -- --watch=false` | Node.js ≥ 22.22.3 |
| API flows (Postman, 43 requests) | Postman Runner, or `npx newman@6.2.1 run postman/buy-01.postman_collection.json -e postman/docker.postman_environment.json --working-dir postman --insecure` | the stack running |

- Integration tests start their own MongoDB, Kafka and S3Mock containers (Testcontainers); they never use the real
  R2 bucket or your `.env`.
- Details: [docs/DEVELOPMENT.md → Tests](docs/DEVELOPMENT.md#tests) and [postman/README.md](postman/README.md).

---

## mr-jenk — Jenkins CI/CD

**Status: working** (2026-11-14). A push to the GitHub repository builds, tests and — on `main` — deploys the app to
https://localhost, with automatic rollback and a Discord message for every build. Plan and reasoning:
[docs/MR-JENK.md](docs/MR-JENK.md); decisions ADR-012 … ADR-017 in [docs/DECISIONS.md](docs/DECISIONS.md); audit
answers and demo script: [docs/AUDIT-ANSWERS.md → mr-jenk](docs/AUDIT-ANSWERS.md#mr-jenk--jenkins-cicd-audit).
Only the mandatory part of the brief is done (no bonus).

**Pipeline** ([`Jenkinsfile`](Jenkinsfile), multibranch job `buy01`):

```
every branch:  Backend (unit tests + jars) ∥ Frontend (Vitest + build)  →  Integration tests (Testcontainers)
               →  Code analysis: SonarQube backend ∥ frontend, red quality gate = build FAILED (safe-zone)
main only:     Docker images :<build>  →  Deploy (compose up --wait)  →  Smoke test (Newman)  →  Promote :stable
on failure:    deploy or smoke test failed  →  redeploy the last :stable build (rollback)
always:        one Discord message: result, failed stage, commit, tests, deployment, link
nightly:       main at 02:00 (Athens): tests + SonarQube analysis only, no deploy (safe-zone monitoring)
```

| Topic | How |
|---|---|
| Jenkins | Official `jenkins/jenkins` 2.580.2 LTS in Docker, configured as code (JCasC), pinned plugins; UI on <http://localhost:8090> (this machine only); controller runs no builds |
| Agents | 2 SSH agents: `agent-backend` (JDK 21, Docker CLI → the host's Docker), `agent-frontend` (Node 24.15.0); Backend and Frontend run in parallel |
| Source and trigger | This public repository on **GitHub** (`GiannisPap29/safe-zone`), cloned over HTTPS without a credential; scanned every 2 minutes, so a push starts a build within ~2 minutes ([ADR-013](docs/DECISIONS.md#adr-013--mr-jenk-build-trigger), [ADR-019](docs/DECISIONS.md#adr-019--safe-zone-source-host-and-github-integration)). zone01 keeps a copy of `main` for the school |
| Tests | JUnit 5 / Testcontainers (backend), Vitest (frontend, kept instead of Karma/Jasmine — [ADR-017](docs/DECISIONS.md#adr-017--mr-jenk-frontend-test-runner-in-ci)), Newman (after deployment); JUnit reports on each build's *Test Result* page, last 30 builds kept |
| Deployment | Local server: Docker Compose project `buy01-production` at <https://localhost>; images tagged with the build number, promoted to `:stable` after a passing smoke test ([ADR-015](docs/DECISIONS.md#adr-015--mr-jenk-deployment-and-rollback)) |
| Security | No anonymous access, no sign-up; roles admin / `developer` / `viewer`; secrets only in the Jenkins credentials store, filled from git-ignored files ([jenkins/README.md](jenkins/README.md)) |
| Notifications | **Discord** channel webhook (free; the brief says "email or Slack": Discord is the same kind of team-chat message — [ADR-014](docs/DECISIONS.md#adr-014--mr-jenk-notifications)) |

### mr-jenk — Set up from a fresh clone (step by step)

Jenkins is set up together with SonarQube and the GitHub runner by one script: see
[Set up everything from a fresh clone](#set-up-everything-from-a-fresh-clone).
