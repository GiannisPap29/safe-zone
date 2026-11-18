# mr-jenk — Jenkins CI/CD for buy-01

Started: 2026-11-13. Scope: the mandatory part of the brief only — **no bonus** (parameterized builds, extra
environments), team decision 2026-11-14.

**Status (2026-11-14): done and verified.** Jenkins in Docker (§ 12), pipeline with tests (§ 13), push trigger,
deployment and automatic rollback (§ 14), Discord notifications (§ 15), failure checks (§ 16), fixes (§ 17), review
and audit preparation (§ 18), readiness fix and dry run from a fresh clone (§ 20). Latest: `main` #11 SUCCESS,
"deployed #11 (now :stable)"; fresh-clone dry run passed. Audit answers: [AUDIT-ANSWERS.md → mr-jenk](AUDIT-ANSWERS.md#mr-jenk--jenkins-cicd-audit); how to set
it up: [README → mr-jenk](../README.md#mr-jenk--set-up-from-a-fresh-clone-step-by-step).

**How to read this file:** § 1–11 are the analysis and plan of 2026-11-13 (kept as written, with small corrections
where they described today's system wrongly); § 12–18 record what was built and checked, with build numbers; § 19
lists where the result differs from the plan.

**Scope:** a **school project**, not production scale. Everything runs on one local machine, uses free tools only
(no cloud, no subscriptions) and stays as simple as the audit allows.

### mr-jenk — Decisions taken

| Date | Decision | ADR |
|---|---|---|
| 2026-11-13 | Source on **Gitea (zone01)**, no GitHub; Jenkins polls every 2 minutes | ADR-013 Accepted |
| 2026-11-13 | Deploy to a **local server** (this machine), not AWS/Heroku; rollback with image tags `:<build>` / `:stable` | ADR-015 Accepted |
| 2026-11-13 | Notifications on **Discord** (channel webhook, free) | ADR-014 Accepted |
| 2026-11-13 | We **demo on our machine**, but Jenkins is fully in the repo (Docker + JCasC) and starts from a fresh clone (Q1) | ADR-012 |
| 2026-11-13 | **Jenkins in Docker on this laptop**, UI on port 8090, 2 agents, host Docker socket (Q2) | ADR-012 Accepted |
| 2026-11-13 | Checkout with a **read-only Gitea access token** of one team member, stored in Jenkins (Q3) | ADR-013 |
| 2026-11-14 | **No token after all:** zone01 doesn't allow student tokens; GitHub considered and rejected | ADR-013 addendum |
| 2026-11-14 | Repo is **private** and zone01 has no SSH (no deploy keys): Jenkins clones over HTTPS with a **zone01 login** (`gitea-login`) | ADR-013 correction |
| 2026-11-13 | **Multibranch pipeline:** every branch is built and tested; only `main` is deployed (Q4) | ADR-013 |
| 2026-11-13 | **One environment** (`production`, port 443) (Q5) | ADR-016 withdrawn 2026-11-14 |
| 2026-11-14 | **No bonus features:** no build parameters, no staging environment, no manual rollback by parameter | ADR-016 withdrawn |
| 2026-11-13 | CI deployments use the **real Cloudflare R2 bucket**; the smoke test cleans up its images (Q6) | ADR-015 |
| 2026-11-13 | **Keep Vitest** for the frontend tests, JUnit XML report for Jenkins (Q7) | ADR-017 Accepted |
| 2026-11-13 | **Accounts:** one `admin` per team member + demo `developer` and `viewer` accounts (Q8) | ADR-012 |
| 2026-11-13 | New Discord channel **`#buy01-ci`** with its own webhook (Q9) | ADR-014 |

mr-jenk adds a Jenkins pipeline on top of the finished buy-01 platform. Jenkins fetches the code, builds it, runs
the backend and frontend tests, deploys it with Docker Compose, rolls back when the deployment fails and tells the
team what happened. The requirements and audit questions are in
[REQUIREMENTS.md § 5](REQUIREMENTS.md#5-mr-jenk--cicd-requirements-jenkins).

---

## 1. mr-jenk — What the project already gives us

| Area | What exists today | Use in the pipeline |
|---|---|---|
| Backend build | Maven reactor in `ecommerce-platform/`, Maven Wrapper `./mvnw` (3.9.11), Java 21 | `./mvnw -B package` builds every module with one command |
| Backend tests | JUnit 5 + Mockito + AssertJ unit tests; `@SpringBootTest` + Testcontainers integration tests (`*IntegrationTest`), ~113 `@Test` methods in user / product / media service; gateway and discovery have none | `./mvnw -B test`; Surefire writes JUnit XML to `*/target/surefire-reports/` (the format Jenkins reads) |
| Frontend tests | **Vitest** through the Angular builder `@angular/build:unit-test` (59 tests in 17 spec files), **not** Karma/Jasmine | `ng test --watch=false`; the builder has `reporters` and `outputFile` options for a JUnit XML report |
| Frontend build | Angular 22; built inside `nginx/Dockerfile` (Node 24.15.0 stage) | built again by the Docker image build |
| Images | One multi-stage Dockerfile per service + `nginx/Dockerfile`; images named `buy01-<service>` (no tag → `latest`) | image build stage; tags needed for rollback (§ 5) |
| Deployment | Root `docker-compose.yml`: 10 containers, health checks, `depends_on: service_healthy`; `docker compose up --wait` returns when all are healthy | deploy stage = `docker compose up -d --wait` |
| Smoke tests | Postman collection (43 requests / 90 assertions) with a `docker` environment (`https://localhost`) | run with Newman after the deployment; failure → rollback |
| Secrets | `.env` at the repo root (git-ignored); compose stops if one is missing | supplied by Jenkins credentials, never committed |
| Git remote | `origin` = Gitea on `platform.zone01.gr` (not GitHub), branch `main` | Jenkins Git checkout over HTTPS with a zone01 login (`gitea-login`, ADR-013 correction); polling |

## 2. mr-jenk — Gaps and risks found in the analysis

| # | Finding | Impact | Proposal |
|---|---|---|---|
| G1 | **`README.md` at the repo root is empty (0 bytes)** in the committed tree. The docs link to it many times (auditor run steps, ports, R2 setup). The original `../buy-01/README.md` has 241 lines | The auditor has no run instructions | Restore it from buy-01 and add an mr-jenk section (needs agreement) |
| G2 | Compose images have no tag (`image: buy01-gateway`) | A new build overwrites the old image; nothing to roll back to | `image: buy01-gateway:${IMAGE_TAG:-latest}` in `docker-compose.yml` (code change, ADR-015) |
| G4 | Frontend tests are Vitest; the brief hints Jasmine/Karma | Auditor may ask why | Keep Vitest (Angular 22 default, already 59 tests) and explain it (ADR-017) |
| G5 | No JUnit XML from the frontend tests | Frontend results not visible in Jenkins | Use the unit-test builder's `reporters` / `outputFile` options in CI |
| G6 | Remote is Gitea at zone01; a local Jenkins is behind NAT | A push webhook can't reach Jenkins | Poll SCM as the baseline; webhook only if Jenkins gets a public URL (ADR-013) |
| G7 | Integration tests need Docker (Testcontainers), deploy needs Docker | The build agent needs a Docker engine | Agent with Docker CLI + the host Docker socket (ADR-012) |
| G8 | media-service doesn't start without real Cloudflare R2 values | Deploy and smoke test need the R2 secrets in Jenkins | Store them as Jenkins credentials (§ 7) |
| G9 | Local Node is 22.22.0; the Angular CLI needs ≥ 22.22.3 | `ng test` fails on the host | Run frontend stages in the `node:24.15.0-bookworm-slim` image (same as `nginx/Dockerfile`) |
| G10 | Jenkins' default port 8080 = gateway port in `docker-compose.dev.yml` | Port clash | Jenkins UI on **8090** |
| G11 | Machine: 8 CPUs, 14 GB RAM (~6 GB free with other containers running) | Jenkins + agents + Testcontainers + the 10-container stack is tight | One executor per agent; stop unrelated containers during the audit |
| G12 | Gateway may return 503 for ~30 s after start-up (Eureka caches) | Smoke test can fail falsely right after deploy | Retry the gateway health/`GET /api/products` for up to ~60 s before Newman |

## 3. mr-jenk — Target setup (Accepted, ADR-012)

```mermaid
flowchart LR
    Dev["Developer<br/>git push"] --> Gitea[("Gitea<br/>platform.zone01.gr")]
    subgraph Host["Local server (this machine)"]
        subgraph J["jenkins/ (own compose project)"]
            C["Jenkins controller<br/>:8090 · 0 executors<br/>JCasC + plugins"]
            AB["agent-backend<br/>labels: maven docker deploy"]
            AF["agent-frontend<br/>label: node"]
        end
        D[("Docker engine<br/>(host socket)")]
        subgraph Stack["buy01-production compose project"]
            NG["nginx :443"]
            SVC["gateway, discovery,<br/>3 services, 3 Mongo, Kafka"]
        end
    end
    Gitea -- "branch scan every 2 min" --> C
    C -- "stages" --> AB & AF
    AB -- "Testcontainers, image build,<br/>compose up --wait" --> D
    D --> Stack
    C -- "Discord webhook" --> Team["Team Discord channel"]
```

- **Controller:** custom image `FROM jenkins/jenkins:2.580.2-lts-jdk21` (current LTS in the Jenkins docs) with the
  plugins from a `plugins.txt`, configured by **Configuration as Code** (JCasC) so a fresh clone gives the same
  Jenkins: users, permissions, credentials IDs, agents and the pipeline job. No executors on the controller.
- **Agents:** two **SSH agents** in containers (`jenkins/ssh-agent:9.2.0-jdk21`),
  started by the controller with the `agent-ssh-key` credential. `agent-backend` has JDK 21, the Docker CLI +
  Compose and the host Docker socket (Testcontainers, image build, deploy). `agent-frontend` runs Node 24.15.0.
  Backend and frontend stages run **in parallel** on different agents.
- **Job:** a **Multibranch Pipeline** `buy01` (created by JCasC + Job DSL) with a plain Git branch source pointing
  at the zone01 Gitea repository, cloned over HTTPS with the `gitea-login` credential. Every branch gets its own pipeline run from the
  same `Jenkinsfile`.
- **Reproducible:** we demo on our machine, but `jenkins/` + JCasC let anyone start the same Jenkins from a fresh
  clone with `docker compose up` in `jenkins/` (only the secrets are entered by hand, see § 7).
- **Files:** ✅ `jenkins/` (phase 1): `docker-compose.yml`, `setup.sh`, `.env.example`, README,
  `controller/` (`Dockerfile`, `plugins.txt` with pinned versions, `casc.yaml`), `agent-backend/Dockerfile`,
  `agent-frontend/Dockerfile`; ✅ `Jenkinsfile` at the repo root (phase 2).

Plugins installed (pinned in `jenkins/controller/plugins.txt`): Configuration as Code, Job DSL, Pipeline
(workflow-aggregator, includes multibranch), Pipeline Stage View, Pipeline Graph View, Git, Credentials Binding,
Plain Credentials, SSH Build Agents, Matrix Authorization Strategy, JUnit, Timestamper, Workspace Cleanup, Discord
Notifier. Not needed: Gitea plugin (no webhooks), Docker Pipeline (plain `docker` CLI), Email Extension, Slack.

## 4. mr-jenk — Pipeline design

| # | Stage | Agent | What it runs | Fails the build when |
|---|---|---|---|---|
| 1 | Checkout | any | `checkout scm`; record commit SHA, author, message | Git fetch fails |
| 2 | Build & unit tests (parallel, `failFast true`) | | | |
| 2a | └ Backend | `maven` | `./mvnw -B -Dtest='!*IntegrationTest' -Dsurefire.failIfNoSpecifiedTests=false package` | compile error or a test fails |
| 2b | └ Frontend | `node` | `npm ci`, `ng test --watch=false` (JUnit reporter), `ng build` | test or build fails |
| 3 | Integration tests | `docker` | `./mvnw -B test -Dtest='*IntegrationTest'` (Testcontainers) | a test fails |
| 4 | Docker images | `docker` | `docker compose build` with `IMAGE_TAG=<build number>` | image build fails |
| 5 | Deploy (**`main` only**) | `deploy` | `docker compose -p buy01-<env> up -d --wait` with the new tag | a container never becomes healthy |
| 6 | Smoke test (**`main` only**) | `deploy` | wait for the gateway (G12), then Newman with `postman/docker.postman_environment.json` | an assertion fails |
| 7 | Promote (**`main` only**) | `deploy` | tag the images `:stable` (last good deployment) | – |

Stages 4–7 have `when { branch 'main' }`: other branches stop after the tests (Q4). Stage 4 can also be limited
to `main` to save time and disk.

- `post { always { junit …; archiveArtifacts … } }` publishes the reports on every run, also failed ones.
- `post { failure { … } }` in stages 5–6 runs the **rollback** (§ 5).
- Every `sh` step that exits non-zero stops the pipeline; later stages are skipped (constraint: "failures in any
  stage should stop the pipeline").
- Options: `timestamps()`, `timeout(time: 45, unit: 'MINUTES')`, `disableConcurrentBuilds()`,
  `buildDiscarder(logRotator(numToKeep: '30'))`, `skipDefaultCheckout()` where an agent doesn't need sources.

### Triggers (ADR-013)

| Option | Works with a local Jenkins? | Notes |
|---|---|---|
| Multibranch **periodic scan** every 2 minutes | ✅ always | **Chosen.** Finds new commits *and* new branches; a push starts a build within ~2 minutes |
| `pollSCM('H/2 * * * *')` in the `Jenkinsfile` | ✅ always | Same idea for a single-branch job; not needed with the multibranch scan |
| Gitea webhook (Gitea plugin) | only with a public URL (tunnel, e.g. Cloudflare Tunnel) and webhook rights on the zone01 repo | Instant; must be checked with zone01 |
| Mirror to GitHub + GitHub webhook | same public-URL problem | Not needed |

## 5. mr-jenk — Deployment and rollback (Accepted, ADR-015)

Target: **this machine as the "local server"** (allowed by the brief), with Docker Compose. No cloud account or
cost needed; the auditor sees the app at `https://localhost`.

1. Images are built with two tags: `buy01-<service>:<BUILD_NUMBER>` and, after a good deployment, `:stable`.
   Needs `image: buy01-<service>:${IMAGE_TAG:-latest}` in `docker-compose.yml` (G2).
2. Deploy: `IMAGE_TAG=<BUILD_NUMBER> docker compose -p buy01-<env> --env-file <secret file> up -d --wait`.
3. Smoke test (Newman). Success → re-tag the images `:stable`, record the tag in the build description.
4. Failure in deploy or smoke test → **automatic rollback**:
   `IMAGE_TAG=stable docker compose -p buy01-<env> up -d --wait`, then the smoke test again; the build is marked
   FAILED and the notification says "deployment of #N failed, rolled back to #M".
5. First deployment ever (no `:stable` yet): rollback = `docker compose down` (no volumes removed), reported.
6. Data volumes (MongoDB, Kafka) are never removed by the pipeline; the data model has no migrations, so an older
   image can read the same data.
7. The deployed stack uses the **real Cloudflare R2 bucket** (Q6). The Newman smoke test uploads sample images and
   folder 5 ("Delete product") removes them again, so the bucket doesn't fill up.

Testing the rollback for the audit: push a commit that breaks a health check or a Postman assertion only at
runtime (tests pass, deploy fails) and watch Jenkins restore the previous version.

## 6. mr-jenk — Test reports

| Source | Format | Jenkins |
|---|---|---|
| Backend unit + integration | Surefire XML `ecommerce-platform/*/target/surefire-reports/TEST-*.xml` | `junit` step: trend graph, per-test history |
| Frontend (Vitest) | JUnit XML via the unit-test builder `reporters`/`outputFile` options | `junit` step |
| Smoke test | Newman `junit` reporter (`newman run … -r cli,junit`) | `junit` step |
| Optional | JaCoCo (backend) and Vitest coverage | coverage plugin |

Reports are kept with each build (`buildDiscarder` keeps the last 30); failed builds keep theirs too.

## 7. mr-jenk — Security (Accepted, ADR-012; built and checked in § 12)

| Concern | How |
|---|---|
| Access | Jenkins' own user database, **no sign-up**, **anonymous has no access**. Matrix authorization: `admin` (all), `developer` (build, read, cancel), `viewer` (read only) |
| Accounts (Q8) | One `admin` account per team member; demo accounts `developer` and `viewer` to show the permission levels to the auditor. Passwords are set from secrets at start-up, never written in `casc.yaml` |
| Configuration | JCasC: permissions are in code and reviewed; every password comes from a secret file in `/run/secrets`, never from `casc.yaml` or an environment variable |
| Secrets | Jenkins **Credentials** store: one *Secret file* `buy01-env` (the whole `.env`), `gitea-login` (zone01 user + password), `discord-webhook` (secret text), `agent-ssh-key`. Used only inside `withCredentials`, masked in logs. Nothing secret in the `Jenkinsfile` or in `casc.yaml` |
| Controller | 0 executors; builds run on agents; CSRF protection on (default); agent → controller access control on |
| Exposure | UI published only on `127.0.0.1:8090`; agents are reached over SSH inside the private Docker network; port 50000 is not published |
| Docker socket | Mounted only into `agent-backend`; it is root-equivalent on the host, acceptable for a local school server and documented |
| Workspace | The `.env` from `buy01-env` exists only inside the `withCredentials` block (a temporary file Jenkins deletes afterwards); workspaces are kept between builds for speed (no `cleanWs()`) |

## 8. mr-jenk — Notifications: Discord (Accepted, ADR-014)

- **Channel:** a new text channel **`#buy01-ci`** on the team's existing Discord server (Q9) with a
  **webhook** (Channel settings → Integrations → Webhooks → New webhook → copy URL). Free, no bot account.
- **Secret:** the webhook URL is stored in Jenkins as a *Secret text* credential `discord-webhook`; used only inside
  `withCredentials`, so it's masked in the logs and never in the repository.
- **How it's sent:** Discord Notifier plugin (`discordSend …`), chosen in phase 5.
- **When:** in the pipeline's `post` section:

  | Event | Colour | Example title |
  |---|---|---|
  | Build + deploy succeeded | green | ✅ buy01 #42 (main) deployed |
  | Build or tests failed (nothing deployed) | red | ❌ buy01 #43 (main) failed in Backend |
  | Deploy / smoke test failed, rolled back | yellow | ⚠️ buy01 #44 (main) deploy failed — rolled back |
  | Back to green after a failure | green | ✅ buy01 #45 (main) deployed — fixed |
  | Aborted | grey | ⏹ buy01 #46 (main) aborted |

- **Content:** job and build number, result, **failed stage**, branch, commit SHA + author + message, tests
  passed/failed/skipped, environment and deployed or restored image tag, duration, link to the build and its test
  report (link works only for people who can reach this Jenkins).
- Discord limits webhooks to about 5 messages per 2 seconds; one message per build is far below that.

## 9. mr-jenk — Audit questions → evidence

| Audit question | Evidence we will show |
|---|---|
| Pipeline runs start to finish | Stage view with all 7 stages green; app on `https://localhost` |
| Response to build errors | Push a compile error → Backend red, later stages skipped, ❌ Discord message |
| Tests run automatically, halt on failure | JUnit trend; push a failing test → build FAILED at the test stage, no deploy |
| Commit + push triggers the pipeline | Push → build starts within 2 min ("Branch indexing") |
| Automatic deployment + rollback | Deploy stage after green tests; a runtime-only break → rollback to `:stable` |
| Permissions | Signed out: login page only; `viewer` can't build or configure |
| Sensitive data | Credentials page; masked `****` in the log; no secrets in the repo |
| Jenkinsfile quality | Declarative, small stages, shared helpers, comments, options, `post` sections |
| Test reports | Test Result page per build, kept for 30 builds |
| Notifications | Discord messages in the CI channel for success, failure and rollback |

## 10. mr-jenk — Implementation phases

Each phase is discussed before it's built (see [CLAUDE.md](../CLAUDE.md)). Checklist: [TODO.md § 8](../TODO.md).

| Phase | Content | Depends on |
|---|---|---|
| 0 | ✅ Done (2026-11-13): README restored, § 11 answered, ADR-012 … ADR-017 Accepted | – |
| 1 | ✅ Jenkins controller + 2 SSH agents in Docker: image, pinned plugins, JCasC, users and permissions, credentials (2026-11-13). The multibranch job moves to phase 2 | ADR-012 ✅ |
| 2 | ✅ `Jenkinsfile` + multibranch job; `main` #1 passed; failure checks passed (§ 16), 2026-11-14 | phase 1 |
| 3 | ✅ Trigger: branch scan every 2 minutes; a push started build #1 after 31 s (2026-11-14) | ADR-013 ✅ |
| 4 | ✅ Image tags, deploy, smoke test, promote (`main` #2) and automatic rollback (#3 → back to #2), 2026-11-14 | ADR-015 ✅ |
| 5 | ✅ Discord notifications: deployed, rolled back, ❌ failed in *stage* and "fixed" messages all sent (2026-11-14) | ADR-014 ✅ |
| 7 | Audit dry run from a fresh clone; update README, ROADMAP, AUDIT-ANSWERS | all |

Phase 6 (bonus: build parameters, staging environment) was dropped on 2026-11-14: the team doesn't need the
bonus part. Phase numbers are kept so earlier references stay valid.

## 11. mr-jenk — Open questions for the team

**All answered on 2026-11-13** (the team agreed with every recommendation). Earlier the same day: Gitea (not
GitHub), local server (not AWS), Discord notifications, root README restored.

| # | Question | Answer |
|---|---|---|
| Q1 | Who runs Jenkins during the audit? | We demo on our machine; Jenkins is fully in the repo (Docker + JCasC) so it also starts from a fresh clone |
| Q2 | Jenkins in Docker on this laptop? | Yes: Docker, port 8090, 2 agents, host Docker socket (ADR-012) |
| Q3 | Gitea access for Jenkins? | Read-only access token of one team member, stored as the `gitea-token` credential. **Changed 2026-11-14:** no tokens and no SSH on zone01; the private repo is cloned with a zone01 login (`gitea-login`) |
| Q4 | Which branches? | Multibranch: every branch is built and tested; only `main` is deployed |
| Q5 | One environment or staging + production? | One (`production`, port 443); staging dropped with the bonus (2026-11-14) |
| Q6 | Real Cloudflare R2 bucket for CI deployments? | Yes, the same bucket; the smoke test cleans up its images |
| Q7 | Frontend test runner? | Keep Vitest (ADR-017) |
| Q8 | Jenkins accounts? | One `admin` per team member, plus demo `developer` and `viewer` accounts |
| Q9 | Discord channel? | New channel `#buy01-ci` with its own webhook |

The ADR-015 rollback design (image tags `:<build>` / `:stable`, automatic redeploy of `:stable`) was accepted
on 2026-11-13 as well. Nothing is left open.

## 12. mr-jenk — Phase 1 result (2026-11-13)

Built `jenkins/` and started it with `docker compose -f jenkins/docker-compose.yml up -d --build --wait`. Checked
with `curl` against <http://localhost:8090> (passwords read from the secret files, never printed):

| Check | Result |
|---|---|
| Anonymous `GET /api/json` | 403 (only `/login` is open, 200) |
| Sign-up page `/signup` | 404 (sign-up off) |
| Wrong password | 401 |
| Both admins: `/manage/` | 200 |
| `developer` / `viewer`: `/api/json` | 200 (read) |
| `developer` / `viewer`: `/manage/`, viewer `/manage/credentials/` | 403 |
| Nodes | built-in: **0 executors**; `agent-backend` online (labels `maven docker deploy`, 1 executor); `agent-frontend` online (label `node`, 1 executor) |
| Credentials | `agent-ssh-key`, `gitea-token`, `discord-webhook`, `buy01-env` present (values not shown); `gitea-token` replaced on 2026-11-14 by `gitea-login` (zone01 user + password) |
| Published ports | only `127.0.0.1:8090` |
| `agent-backend` tools | JDK 21.0.12, Docker CLI → host engine 29.8.2, Compose v5.7.1; `jenkins` user in the host's docker group, also in a login session (as over SSH) |
| `agent-frontend` tools | Node 24.15.0, npm 11.12.1; no Docker socket (as intended) |

Not tested yet: a real build (no job before phase 2); the Discord webhook is still a placeholder.

Known, harmless: on every start the log shows `User$AllUsers#scanAll: entry for … duplicates one seen earlier`
for the four users. There is one folder per user and sign-in works; it comes from JCasC re-creating the local users.

**Update 2026-11-14 (Git access).** Credential `gitea-login` (zone01 user `gpapadopoulos`) replaces the planned
token. Checked: `git ls-remote …/aandriko/mr-jenk.git refs/heads/main` succeeds using only
`jenkins/secrets/gitea_password` (saved logins and the VS Code helper disabled) and from inside `agent-backend`;
Jenkins shows the credential as `gpapadopoulos/******`. The checkout by a real job is tested in phase 2.

## 13. mr-jenk — Phase 2: pipeline (2026-11-14)

**Files:** [`Jenkinsfile`](../Jenkinsfile) (repo root) and the `jobs:` section of
[`jenkins/controller/casc.yaml`](../jenkins/controller/casc.yaml).

| Stage | Agent | Command | Report |
|---|---|---|---|
| Build & unit tests ∥ **Backend** | `maven` (agent-backend) | `./mvnw -B -ntp clean package -Dtest='!*IntegrationTest' …` | `*/target/surefire-reports/TEST-*.xml` |
| Build & unit tests ∥ **Frontend** | `node` (agent-frontend) | `npm ci`, `npx ng test --watch=false --reporters=junit --reporters=default --output-file=test-results/junit.xml`, `npx ng build` | `frontend/test-results/junit.xml` |
| **Integration tests** | `docker` (agent-backend) | `./mvnw -B -ntp test -Dtest='*IntegrationTest' …` (Testcontainers on the host's Docker) | `TEST-*IntegrationTest.xml` only |

- `agent none` at the top: each stage runs on the agent it needs and checks out the commit there.
- Options: keep 30 builds, timestamps, 45-minute timeout, no concurrent builds per branch, parallel fail-fast.
- Any non-zero command fails its stage and skips the rest; `junit` runs in `post { always }`, so failed builds keep
  their reports.
- Differences from § 4: the checkout is automatic in each stage (no separate "Checkout" stage); no
  `archiveArtifacts` of the jars (5 fat jars × 30 builds would fill the disk; test reports are kept by `junit`).
- Job `buy01` (Job DSL): Git source `https://platform.zone01.gr/git/aandriko/mr-jenk.git` with `gitea-login`,
  `Jenkinsfile` at the root, branch scan every 2 minutes (`periodicFolderTrigger`), keeps 5 deleted branches.
  `periodic(2)` from older Job DSL versions no longer exists and stopped Jenkins at start-up; fixed.

**Checked:** Jenkins' declarative linter → "Jenkinsfile successfully validated"; first branch scan logged in to zone01
and found `main` ("Jenkinsfile not found" — it isn't pushed yet).

**First run (2026-11-14):** commit `6ea0698` pushed at 06:34:50 → branch scan ("Branch indexing") started `main` #1
at 06:35:21 (31 s). Result **SUCCESS** in 2.8 min:

| Stage | Agent | Time | Result |
|---|---|---|---|
| Backend | agent-backend | 111 s | ✅ 86 unit tests (user 25, product 21, media 40) |
| Frontend (parallel) | agent-frontend | 37 s | ✅ 59 tests in 17 files, production build |
| Integration tests | agent-backend | 54 s | ✅ 43 tests in 4 suites; Testcontainers 1.21.4 works from inside the agent |

Jenkins' Test Result page: **188 tests, 0 failed, 0 skipped**, 32 suites. The first run includes downloading the
Maven and npm dependencies (now cached in the agents' volumes).

**Still to check:** a failing compile and a failing test (on a test branch, not `main`) stop the pipeline; a new
branch gets its own build. → **Done**, see § 16.

## 14. mr-jenk — Phase 4: deploy and rollback (2026-11-14)

**Files:** `docker-compose.yml` (image tags) and the `main`-only stages + helpers in [`Jenkinsfile`](../Jenkinsfile).

| Stage (main only) | What it does | On failure |
|---|---|---|
| Docker images | `IMAGE_TAG=<build> docker compose build`: 6 images `buy01-<service>:<build>` | build FAILED, nothing deployed |
| Deploy | `IMAGE_TAG=<build> docker compose up -d --wait --wait-timeout 300` in project `buy01-production` | **rollback** |
| Smoke test | wait until `GET https://localhost/api/products` = 200 (≤ 180 s, Eureka warm-up), then Newman 6.2.1 with the `docker` environment; JUnit → `test-results/newman.xml` | **rollback** |
| Promote | tag the 6 images `:stable`; keep the last 5 numbered builds, remove older tags; build description "deployed #N (now :stable)" | – |

**Rollback** (`post { failure }` of Deploy and Smoke test): if a `:stable` build exists, `IMAGE_TAG=stable docker
compose up -d --wait`, wait for the app, description "deploy #N failed, rolled back to #M"; otherwise
`docker compose down` (volumes kept), description "… stopped (no stable build yet)". The build stays FAILED.

**How it works with Docker on the host:**

- Compose commands run on `agent-backend` through the host's Docker socket; the `.env` comes from the `buy01-env`
  credential (`withCredentials`, masked, removed after the step).
- The agent can't reach the host's `localhost:443`, so the health wait and Newman run in throw-away
  `node:24.15.0-bookworm-slim` containers with `--network host`. Newman's container mounts the agent's workspace
  volume `buy01-jenkins_agent_backend_workspace` at the same path to read the collection and write the report.
- The official `postman/newman` image stops at 6.1.3 (2024), so Newman 6.2.1 (as in the README) runs via `npx`.
- The deployed stack is a new compose project `buy01-production`: its own volumes (fresh databases, new
  self-signed certificate), not the volumes of a manual `docker compose up`. Only one stack can run at a time
  (fixed `container_name`s and port 443): stop a manual stack before Jenkins deploys.

**Checked so far:** Jenkins linter "successfully validated"; shell snippets parse; `docker compose config` gives
`buy01-<service>:latest` by default and `:<n>` with `IMAGE_TAG`; the wait helper fails after its timeout when
nothing listens on 443; the `:stable` lookup is empty when nothing was promoted.

**First deployment (2026-11-14):** `main` #2, started by the push, **SUCCESS** in 5.5 min, description
"deployed #2 (now :stable)":

| Stage | Time |
|---|---|
| Backend ∥ Frontend | 32 s ∥ 34 s |
| Integration tests | 130 s |
| Docker images | 72 s |
| Deploy (all containers healthy) | 60 s |
| Smoke test (app up at the first check; Newman 1 iteration, **90 assertions, 0 failed**) | 30 s |
| Promote (`:2` → `:stable`) | 2 s |

Afterwards: 10 containers healthy in project `buy01-production`, `https://localhost/` and `/api/products` answer 200.

**Rollback demonstrated (2026-11-14):** Jenkins **Replay** of `main` #2 (same commit; the replayed Jenkinsfile adds
`error(...)` after the Newman run, so nothing changes in the repo) → build **#3 FAILURE** in 4.6 min, description
"**deploy #3 failed, rolled back to #2**":

- all tests green, images `:3` built, Deploy of `:3` healthy (71 s);
- Smoke test failed on purpose → `post { failure }`: "ROLLBACK: … redeploying the last stable build #2" →
  containers recreated with `:stable`, all healthy, `GET /api/products` → 200;
- Promote skipped (shown as failed in the stage view, 0.1 s); `:stable` / `:stable-2` unchanged.

Afterwards the running gateway, nginx and services use `buy01-*:stable` and https://localhost/api/products → 200.

**Fix found while preparing the test:** the first `stableBuild()` derived the build number from image IDs. Rebuilding
the same code gives identical images, so `:3` would have matched `:stable` and the message would have said "rolled
back to #3". Promote now also writes a marker tag `:stable-<build>` (the previous one is removed) and
`stableBuild()` reads the number from it. `main` #2 was promoted before the fix; its `:stable-2` tags were added
by hand once.

## 15. mr-jenk — Phase 5: Discord notifications (2026-11-14)

The team created a Discord server, a CI channel and a webhook; the URL is in `jenkins/secrets/discord_webhook`
(git-ignored) and becomes the `discord-webhook` credential at Jenkins start-up. A direct test message was delivered
(HTTP 204).

**In the `Jenkinsfile`:** a pipeline-level `post { always { notifyDiscord() } }`, so every build sends exactly one
message, whatever its result. It uses the Discord Notifier plugin (`discordSend`) inside
`withCredentials([string(credentialsId: 'discord-webhook', …)])`, so the URL is masked. A failing notification is
caught and logged; it never changes the build result.

| Build outcome | Title | Colour |
|---|---|---|
| main, deployed | ✅ buy01 #N (main) deployed | green |
| other branch, tests passed | ✅ buy01 #N (branch) passed | green |
| success after a failed build | ✅ … deployed — fixed / passed — fixed | green |
| a stage failed, nothing deployed | ❌ buy01 #N (branch) failed in *Stage* | red |
| deploy or smoke test failed, rolled back | ⚠️ buy01 #N (main) deploy failed — rolled back | yellow |
| aborted | ⏹ buy01 #N (branch) aborted | grey |

**Message body:** result and failed stage · commit (short SHA, author, subject) · tests run / failed / skipped
(summed from every `junit` report of the build) · deployment (the build description: "deployed #N (now :stable)",
"deploy #N failed, rolled back to #M", or "not deployed …") · duration · link to the build.

**How the details are collected:** `recordCommit()` (first step of Backend), `recordTests()` (wraps each `junit`
step and adds its counts), `markFailed()` in each stage's `post { failure }` (keeps the first failed stage, so the
parallel stage stopped by fail-fast doesn't overwrite it).

**Checked (2026-11-14):** Jenkins linter "successfully validated"; webhook test message delivered. Jenkins was
restarted after build #4 to load the real webhook into the credential. Then two Replays with the new `Jenkinsfile`:

| Build | Result | Description | Discord |
|---|---|---|---|
| #4 (push of the marker fix) | SUCCESS, 5.1 min | deployed #4 (now :stable) — `:stable-4` replaced `:stable-2` | (old Jenkinsfile, no message) |
| #5 (Replay of #4) | SUCCESS, 5.2 min | deployed #5 (now :stable) | "Sending notification to Discord." ✅ deployed |
| #6 (Replay, smoke test fails on purpose) | FAILURE, 6.6 min | deploy #6 failed, rolled back to #5 | "Sending notification to Discord." ⚠️ rolled back |

#6 also confirms the marker fix: #5 and #6 have identical images, and the rollback still named #5. The app answered 200
afterwards. The webhook URL is masked in the logs ("Masking supported pattern matches of $DISCORD_WEBHOOK").

**Still to check:** a ❌ "failed in *stage*" message (failure checks on a test branch) and "— fixed" (next green
build of `main` after #6). → **Done**, see § 16 and § 17.

## 16. mr-jenk — Failure checks (2026-11-14)

Branch `ci-failure-check` (never merged, deleted afterwards), one push at a time:

| Build | Change | Result | Stages | Tests | Discord |
|---|---|---|---|---|---|
| #1 | `int broken = ;` in `ProductServiceApplication.java` | FAILURE 0.6 min | Backend ❌ `COMPILATION ERROR … illegal start of expression`; Frontend aborted (fail-fast); the rest not run | (see below) | ❌ failed in Backend |
| #2 | compile fixed, `MrJenkFailingTest` (expects 3, gets 2) | FAILURE 0.7 min | Backend ❌ at the tests; Frontend aborted; the rest not run | 105 passed, **1 failed** (named in Test Result) | ❌ failed in Backend |
| #3 | failing test removed | SUCCESS 2.9 min | all test stages ✅; Docker images → Promote "skipped due to when conditional" | 188 passed | ✅ passed — fixed |

All three were started by "Branch indexing" (a new branch gets its own job automatically).

**Lessons:**
- The branch scan builds the branch head at scan time: pushing several commits (and deleting the branch) within
  one 2-minute interval builds nothing in between. For a demo, push one step and wait, or click
  **Scan Multibranch Pipeline Now**.
- The classic Stage View paints stages that never ran after a failure as "failed" (red, ~0.1 s); the console says
  they were not executed. The Pipeline Graph View plugin would show them as skipped.
- #1 showed one fake failure `junit.xml.[empty]`: the aborted Frontend left an empty report. To fix: publish the
  frontend report only when the file is not empty.
- `main` #7 failed in Docker images on a one-off DNS error while the stage re-fetched the code from zone01 (every
  stage checks out again). To fix: retry the checkout.

## 17. mr-jenk — Fixes after the checks (2026-11-14)

| Problem (§ 16) | Fix |
|---|---|
| A one-off DNS error during a stage's checkout failed `main` #7 | `options { skipDefaultCheckout() }` and a `checkoutCode()` helper as the first step of each stage that needs the code: `checkout scm` inside `retry(3)`, waiting 10 s after a failed attempt. Promote doesn't need the code any more (it only re-tags images) |
| An aborted Frontend left an empty `junit.xml`, counted by Jenkins as one failed test | `recordTests()` skips a single report file that is missing or empty (`test -s`) and says so in the log; glob patterns (Surefire) are unchanged |
| The classic Stage View paints stages that never ran after a failure as "failed" | Pipeline Graph View plugin (`pipeline-graph-view:1053.v9df19e6ceed2`, pinned): build page → **Stages**. For `ci-failure-check` #1 it shows Backend *failure*, Frontend *aborted*, Integration tests … Promote *skipped* |

Checked: Jenkins linter "successfully validated"; plugin active after the controller rebuild; graph data for
`ci-failure-check` #1 as above. Then the push of the fixes: **`main` #8 SUCCESS** in 5.6 min, "deployed #8 (now
:stable)", **278 tests** (188 + the 90 Newman assertions, now counted), 6 checkouts without retries, Discord
"✅ … deployed — fixed" (after #7). Image cleanup works: only builds 3, 4, 5, 6, 8 plus `:stable` / `:stable-8` remain.

**State after phases 1–5:** every audit question except the Jenkinsfile review (J8) is answered with a real run (see
[REQUIREMENTS.md § 5](REQUIREMENTS.md#5-mr-jenk--cicd-requirements-jenkins)). Left: phase 7 (fresh-clone dry run,
Jenkinsfile review, final README / AUDIT-ANSWERS). The bonus part is not done (team decision, 2026-11-14).

## 18. mr-jenk — Phase 7: Jenkinsfile review and audit preparation (2026-11-14)

**Jenkinsfile review (R-CI-12 / J8):**

| Practice | In the `Jenkinsfile` |
|---|---|
| Declarative pipeline, readable stages | 7 stages (+ parallel Backend ∥ Frontend), one job each; comments on every stage |
| Right agent per stage | `agent none` + labels `maven` / `node` / `docker` / `deploy` |
| Fail fast, no partial work | non-zero exit stops the build; `parallelsAlwaysFailFast()`; deploy stages only on `main` and only after all tests |
| Limits | `timeout(45 min)`, `disableConcurrentBuilds()`, `buildDiscarder(30)` |
| Reliable checkout | `skipDefaultCheckout()` + `checkoutCode()` with 3 attempts |
| Secrets | only through `withCredentials`; no secret in Groovy string interpolation (`"\$BUY01_ENV"` is expanded by the shell) |
| Reports and feedback | `junit` in `post { always }` of every test stage; `markFailed()`; one Discord message in the pipeline `post` |
| Reuse | helpers `compose`, `stableBuild`, `waitForApp`, `smokeTest`, `promote`, `rollback`, `recordTests`, `notifyDiscord` |
| Reproducible tools | pinned images (`node:24.15.0-bookworm-slim`, Newman 6.2.1, Jenkins 2.580.2, agents 9.2.0) and pinned plugins |

**Fixed in the review:** the smoke test mounted the agent's workspace volume by a hard-coded name
(`buy01-jenkins_agent_backend_workspace`), which breaks when Jenkins runs under another Compose project name (e.g. a
second copy for a dry run). It now asks Docker for the volume of its own container
(`docker inspect "$(hostname)"`); checked on the agent, linted OK.

**Kept on purpose:** the four `main`-only stages each repeat `when { beforeAgent true; branch 'main' }` (a parent
stage would hide them one level down in the stage views); the app health check is a short inline Node script (no
extra file to mount into the throw-away container); one environment and the host Docker socket (ADR-012, ADR-016).

**Audit answers and demo script:** [AUDIT-ANSWERS.md → mr-jenk](AUDIT-ANSWERS.md#mr-jenk--jenkins-cicd-audit).

**Dry run from a fresh clone:** done, passed (§ 20).

## 19. mr-jenk — As built vs. the plan (2026-11-14)

| Plan (§ 1–9) | As built | Why |
|---|---|---|
| Inbound agents (port 50000) | SSH agents, key generated by `setup.sh` | no agent secret needed before the controller starts (ADR-012 addendum) |
| Gitea read-only token (`gitea-token`) | zone01 login `gitea-login` over HTTPS | zone01 allows no tokens and has no SSH (ADR-013 correction) |
| `pollSCM` trigger | multibranch periodic scan every 2 minutes | also finds new branches |
| Separate "Checkout" stage | each stage checks out itself with 3 attempts (`checkoutCode()`) | per-stage agents; a DNS hiccup failed `main` #7 |
| `archiveArtifacts` of the jars | test reports only (`junit`) | 5 jars × 30 builds would fill the disk |
| `cleanWs()` at the end | none; secrets only live inside `withCredentials` | faster builds, nothing secret left in the workspace |
| Rollback re-runs the smoke test | rollback waits until the app answers 200 | a second Newman run right away could hit the nginx login rate limit |
| `TARGET_ENV`, `ROLLBACK_TO` … parameters; staging | none, one environment `buy01-production` | bonus dropped (ADR-016 withdrawn) |
| `:stable` found by image ID | marker tag `:stable-<build>` | identical code gives identical image IDs (§ 14) |
| Email/Slack (brief) | Discord webhook | the team uses Discord (ADR-014) |
| Karma/Jasmine (brief hint) | Vitest with a JUnit report | Angular 22 default, 59 existing tests (ADR-017) |
| Stage View only | + Pipeline Graph View (**Stages**) | shows skipped stages as skipped (§ 17) |

## 20. mr-jenk — Readiness fix and dry run from a fresh clone (2026-11-14)

**`main` #10 failed, rolled back by itself.** The push of the final polish started #10. Deploy was green, but the
Newman smoke test had 17 failed assertions: `POST /api/media/images` answered **503**. A container is *healthy* about
30 s before the gateway sees it in Eureka, and the wait before the smoke test only checked `/api/products`. The
pipeline rolled back to `:stable` (#9) and Discord said "deploy #10 failed, rolled back to #9": the rollback did its
job on a real failure.

**Fix:** `waitForApp()` now waits until the gateway routes to all three services through nginx (https://localhost):

| Service | Request | "Ready" when |
|---|---|---|
| product-service | `GET /api/products` | 200 |
| media-service | `GET /api/media/images?productId=readiness-check` | 200 |
| user-service | `POST /api/auth/login` with `{}` (checked last: the login route is rate-limited) | 400 (the service's own validation answer) |

Linted OK and run against the live app before the push. After the push: **`main` #11 SUCCESS**, all stages green,
"deployed #11 (now :stable)".

**Dry run from a fresh clone** (commit `8ce30ef`), following
[README → mr-jenk — Set up from a fresh clone](../README.md#mr-jenk--set-up-from-a-fresh-clone-step-by-step):

1. `git clone` into an empty folder; root `.env` filled; `./jenkins/setup.sh`; names in `jenkins/.env`;
   `gitea_password` and `discord_webhook` written; the step 5 zone01 check passed.
2. The running Jenkins was stopped (`down`, volumes kept). The clone's Jenkins was started under another Compose
   project name, so it got **new, empty volumes**: `docker compose -p buy01-jenkins-dryrun -f jenkins/docker-compose.yml up -d --build --wait`
   (healthy after 18 s).

| Check | Result |
|---|---|
| Setup wizard | none |
| Anonymous `/` · `/signup` | 403 · 404 |
| Agents | `agent-backend`, `agent-frontend` online |
| Credentials | `agent-ssh-key`, `gitea-login`, `discord-webhook`, `buy01-env` |
| Job | `buy01` created by JCasC; the first scan found `main` and built it by itself |
| `main` #1 | **SUCCESS** in 5.4 min, all 8 stages green, "deployed #1 (now :stable)" |
| Smoke test | the readiness wait saw media-service 503 at first and waited (as in #10); Newman 90 assertions, 0 failed |
| Workspace volume lookup (§ 18) | found `buy01-jenkins-dryrun_agent_backend_workspace` by itself |
| Discord | message sent |

3. Clean-up: the dry-run stack was removed with its volumes (`down -v`, nothing left) and the team's Jenkins was
   started again with its history. A `main` build (#12) was started by hand to make its own build `:stable` again.

**Found by the dry run: agents offline after `down` + `up`.** #12 waited for an executor: both agents were offline
with "The SSH key for this host is not currently trusted". `down` deletes the agent containers. The new containers
create new SSH host keys at start (`ssh-keygen -A` in the image's `setup-sshd`), and Jenkins remembers the key it
trusted on the first connection, so it refused them. Every `down` / `up`, as the README describes, had this effect.
Restarts with `up -d --build` before this hadn't recreated the agents, so it never showed.

**Fix:** each agent keeps `/etc/ssh` in a named volume (`agent_backend_ssh`, `agent_frontend_ssh` in
`jenkins/docker-compose.yml`). `ssh-keygen -A` only creates missing keys, so the keys now survive `down` / `up` and
image rebuilds; only `down -v` (which also deletes the build history) starts over with trust on first connection.
Host-key checking stays on. Checked: ed25519 fingerprints of both agents are the same before and after `down` + `up`.
The team's Jenkins had to trust the new keys once: on each agent's page, **Trust SSH Host Key**.

**Result:** a fresh clone plus the README steps gives a working Jenkins with no step in the UI. All mr-jenk phases
are done.
