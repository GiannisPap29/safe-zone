# safe-zone — SonarQube code quality for buy-01

Started: 2026-11-23. **Status (2026-12-02):** GitHub is the main repository (ADR-019); **phases 1–2 done** — SonarQube runs in Docker, secured and configured by `setup.sh` (§ 14); coverage reports and the first analysis of both projects (§ 15); **phase 6** — every finding fixed or reviewed, both projects at 0 issues (§ 16); **phase 3 built** — Code analysis + quality gate in Jenkins, checked piece by piece; the first real run needs the push (§ 17). Open decisions: § 13.

safe-zone adds **SonarQube** on top of the finished buy-01 platform and its mr-jenk Jenkins pipeline: every push is
analysed, the pipeline fails (and nothing is deployed) when the quality gate fails, code reaches `main` only through a
reviewed and approved pull request, and the issues SonarQube finds are fixed and committed. Requirements and audit
questions: [REQUIREMENTS.md § 6](REQUIREMENTS.md#6-safe-zone--code-quality-requirements-sonarqube). Proposed decisions:
ADR-018 … ADR-022 in [DECISIONS.md](DECISIONS.md). Checklist: [TODO.md § 9](../TODO.md).

**Scope:** a **school project** on one local machine, free tools only, as simple as the audit allows — the same rules
as mr-jenk ([MR-JENK.md](MR-JENK.md)). Whether the bonus (notifications, IDE) is in scope is open (Q7).

**How to read this file:** § 1–2 what exists and what's missing; § 3–10 the proposed design; § 11 audit → evidence;
§ 12 phases; § 13 open questions. Results will be added as § 14+ once phases are built, as in MR-JENK.

---

## 1. safe-zone — What the project already gives us

| Area | What exists (2026-11-23) | Use for safe-zone |
|---|---|---|
| CI/CD | Jenkins 2.580.2 LTS in Docker (`jenkins/`, JCasC, pinned plugins), multibranch job `buy01`, root `Jenkinsfile`: Backend ∥ Frontend → Integration tests → (main) Docker images → Deploy → Smoke test → Promote, automatic rollback, Discord message per build | Add *Code analysis* + *Quality gate* stages before *Docker images*: a failed gate stops the build before anything is deployed |
| Backend | Maven reactor, `./mvnw`, Java 21; ~129 JUnit/Testcontainers tests with Surefire XML | `sonar-maven-plugin` analyses all modules in one run |
| Frontend | Angular 22, 59 Vitest tests (JUnit XML in CI) | SonarScanner CLI (TypeScript, HTML, CSS) |
| Agents | `agent-backend` (JDK 21, Docker CLI on the host socket), `agent-frontend` (Node 24.15.0) | the scanners run there; no new agent |
| Secrets | git-ignored `jenkins/secrets/` → Jenkins credentials, used only via `withCredentials` | new `sonar-token`, SonarQube admin / DB passwords as secret files |
| Notifications | Discord webhook (`#buy01-ci`) from the pipeline `post` | can carry the quality-gate result (bonus, Q7) |
| IDE | `.vscode/` (formatter settings) | SonarQube for IDE recommendation (bonus, Q7) |
| Git | `origin` = **zone01 Gitea** `gpapadopoulos/safe-zone` (private); `gh` CLI signed in to GitHub on this machine | GitHub integration: § 5, Q1 |
| Host | 8 CPUs, 14 GB RAM (~2–5 GB free with the app, Jenkins and unrelated containers running); `vm.max_map_count` = 1048576 (≥ 524288 needed) | SonarQube fits only if unrelated containers are stopped during the demo (G5) |

## 2. safe-zone — Gaps and risks found in the analysis

| # | Finding | Impact | Proposal |
|---|---|---|---|
| G1 | The brief and the audit name **GitHub** (webhooks or GitHub Actions, "integrated with GitHub"); the repository is on **zone01 Gitea**. mr-jenk rejected GitHub (ADR-013 addendum) | The GitHub audit questions can't be answered with zone01 alone | ✅ 2026-12-02: GitHub is the main repository (option A, ADR-019) |
| G2 | **SonarQube Community Build analyses only the main branch**: no branch or pull-request analysis and no PR decoration (Developer Edition features). A plain analysis of another branch overwrites the main branch's results | A review gate per pull request needs a workaround | Separate throw-away project key per PR / branch (§ 4, Q3) |
| G3 | ✅ fixed in phase 2 (§ 15). Was: **no coverage reports**: no JaCoCo in the poms, no Vitest coverage | SonarQube shows 0 % coverage; the default gate ("Sonar way": coverage on new code ≥ 80 %) fails every PR | JaCoCo XML (backend) + Vitest `lcov` (frontend), code change in phase 2 |
| G4 | The Jenkins job and the README still point at the **old repository** `aandriko/mr-jenk.git` | Jenkins builds the wrong repository for safe-zone | ✅ 2026-12-02: job and README clone step point at `github.com/GiannisPap29/safe-zone` |
| G5 | SonarQube embeds Elasticsearch: ~2 GB RAM for itself + PostgreSQL; the host had swap full on 2026-11-18 | Slow or killed containers during the demo | Stop unrelated containers (`vetrilon-*`, `freellmapi-*`); heap limits in compose; check `docker stats` in phase 1 |
| G6 | A local SonarQube (`localhost:9000`) can't be reached by **GitHub-hosted** Actions runners, and a GitHub webhook can't reach a Jenkins behind NAT | GitHub Actions with a cloud runner can't analyse | **Self-hosted** GitHub Actions runner on this machine (outbound connection only), or Jenkins polling GitHub (§ 5) |
| G7 | GitHub **branch protection / rulesets on private repositories** need a paid plan (Pro / Team) — *to verify*; free on public repos; the GitHub Student Developer Pack includes Pro | Required reviews may not be enforceable on a free private repo | ✅ resolved: the GitHub repo is **public** |
| G8 | SonarQube starts with `admin` / `admin`; analysis results are only as private as the permission settings | Security audit question | Admin password from a secret, *Force user authentication*, private projects, scoped analysis tokens (§ 8) |
| G9 | SonarQube has no configuration-as-code (unlike JCasC) | A fresh clone wouldn't get the same quality gate, users and webhook | Idempotent `sonarqube/setup.sh` using the Web API (§ 3) |
| G10 | Port 5432 is already used on the host | A published PostgreSQL port would clash | Don't publish PostgreSQL; only `127.0.0.1:9000` for SonarQube |
| G11 | "Code quality issues addressed and committed": the first analysis will find issues | Needs real fixes, reviewed as PRs | Phase 6: triage, fix through PRs, mark false positives with a reason |

## 3. safe-zone — Target setup (proposed, ADR-018)

```mermaid
flowchart LR
    Dev["Developer<br/>branch + pull request"] --> Repo[("Git host<br/>(Q1)")]
    subgraph Host["This machine"]
        subgraph SQ["sonarqube/ (own compose project)"]
            S["SonarQube Community Build<br/>127.0.0.1:9000"]
            P[("PostgreSQL<br/>not published")]
            S --- P
        end
        subgraph J["jenkins/"]
            C["Jenkins controller"]
            AB["agent-backend<br/>Maven + sonar-maven-plugin"]
            AF["agent-frontend<br/>SonarScanner CLI"]
        end
        R["GitHub Actions<br/>self-hosted runner (Q1)"]
    end
    Repo -- "poll / Actions job" --> C & R
    AB & AF -- "analysis report" --> S
    R -- "PR analysis" --> S
    S -- "webhook: quality gate" --> C
    C -- "Discord" --> Team["#buy01-ci"]
```

- **Image:** official `sonarqube` image, **Community Build** tag pinned to an exact version at build time, plus
  `postgres` (pinned) with a named volume. The embedded H2 database is for trials only and can't be upgraded.
- **Own folder `sonarqube/`:** `docker-compose.yml`, `.env.example`, `setup.sh`, README — the same pattern as
  `jenkins/`. Joins a shared Docker network with Jenkins so that Jenkins reaches `http://sonarqube:9000` and
  SonarQube's webhook reaches `http://jenkins:8080/sonarqube-webhook/`.
- **Exposure:** UI on `127.0.0.1:9000` only (like Jenkins on 8090).
- **Configuration as code (G9):** `sonarqube/setup.sh` (idempotent, Web API with `curl`) sets the admin password
  from a secret file, *Force user authentication*, default project visibility *private*, the projects, the quality
  gate (§ 7), team users / groups, the Jenkins webhook with a secret, and creates the analysis tokens into
  git-ignored `sonarqube/secrets/`.
- **Host prerequisite:** `vm.max_map_count ≥ 524288` (already 1048576 here); documented in the README for the
  auditor's machine.

## 4. safe-zone — Analysis design (proposed, ADR-020)

**Two SonarQube projects** (one scanner run can't mix the Maven scanner and the CLI scanner under one key):

| Project key | Scanner | Sources | Coverage / tests |
|---|---|---|---|
| `safe-zone-backend` | `./mvnw … verify sonar:sonar` (sonar-maven-plugin) on `agent-backend` | all Maven modules | JaCoCo XML (unit + integration tests), Surefire XML |
| `safe-zone-frontend` | SonarScanner CLI (pinned `sonarsource/sonar-scanner-cli` image or npm package) on `agent-frontend` | `frontend/src` (TS, HTML, SCSS), excluding `*.spec.ts` from sources | Vitest `lcov.info` |

**In the Jenkinsfile** (after *Integration tests*, before *Docker images*):

| Stage | What it runs | Fails the build when |
|---|---|---|
| Code analysis ∥ Backend / Frontend | `withSonarQubeEnv('sonarqube') { scanner }` | the scanner fails |
| Quality gate | `waitForQualityGate abortPipeline: true` (timeout 5 min), fed by the SonarQube webhook | the gate is red → build FAILED, **nothing deployed**, Discord ❌ "failed in Quality gate" |

New Jenkins plugin: **SonarQube Scanner for Jenkins** (pinned in `plugins.txt`, configured in `casc.yaml`).

**Branches and pull requests (G2, Q3).** Community Build analyses one branch per project. Proposal:

| Analysis of | Project key | Purpose |
|---|---|---|
| `main` | `safe-zone-backend`, `safe-zone-frontend` | the official history (Activity, trends), continuous monitoring |
| a PR / other branch | `safe-zone-backend-pr-<n>`, `…-frontend-pr-<n>` (created on the fly, deleted when the PR closes) | quality gate per PR without overwriting `main` |

Alternative: the third-party *sonarqube-community-branch-plugin* (real branch/PR analysis on Community Build), but it
is unofficial, tied to exact SonarQube versions and breaks on upgrades — not recommended for an audit.

## 5. safe-zone — GitHub integration options (ADR-019, Q1)

| Option | How | Audit "integrated with GitHub, every push" | Review & approval | Cost / risk |
|---|---|---|---|---|
| **A. GitHub primary** (recommended) | Repository on GitHub; PRs, reviews and branch protection there. GitHub Actions workflow on a **self-hosted runner** on this machine runs the scanners against the local SonarQube on every push / PR and fails on a red gate (`sonar.qualitygate.wait=true`). Jenkins polls GitHub (instead of zone01) and keeps CI/CD + deploy with its own gate. zone01 receives `main` for submission | ✅ literal | ✅ GitHub branch protection: PR required, 1 approval, required checks | Changes ADR-013 (Jenkins source); a runner process on the laptop; private repo needs Pro (G7) |
| B. GitHub mirror only | zone01 stays primary; `main` pushed to GitHub too; Actions analyse the mirror | ✅ on the mirror | ❌ reviews happen where code is merged (zone01) | Two remotes to keep in sync (the reason mr-jenk rejected GitHub) |
| C. zone01 only | Jenkins analyses on every push (2-min scan); Gitea branch protection with required approvals | ⚠️ explain "Gitea = our GitHub" | ✅ if zone01 lets the owner set branch protection (to check) | Auditor may mark the GitHub question as failed |

Why A: it is the only option that answers the GitHub, "every push" and review questions literally; the self-hosted
runner needs no public URL (it connects out to GitHub), and Jenkins on GitHub can use a fine-grained read-only token,
which also removes the accepted risk of ADR-013 (a personal zone01 password stored in Jenkins).

## 6. safe-zone — Code review and approval process (proposed, ADR-021)

| Rule | Where |
|---|---|
| No direct pushes to `main`; every change through a pull request | branch protection / ruleset on `main` (Q1/Q2) |
| **At least 1 approval** from the other team member; approvals dismissed when new commits are pushed | branch protection |
| **Required status checks:** SonarQube quality gate (Actions) and the Jenkins build (tests) must pass before merge | branch protection; Jenkins reports the commit status to GitHub (option A) |
| `CODEOWNERS` (team members), a PR template with a checklist (tests, SonarQube issues, docs updated) | `.github/` |
| No force pushes or deletion of `main`; rules also apply to admins | branch protection |
| SonarQube issues that are false positives are marked *Accepted* / *False positive* with a comment, reviewed in the PR | SonarQube UI |

Demo: a PR with a deliberate issue → red check, merge blocked; fix → green; approval → merge → Jenkins deploys `main`.

## 7. safe-zone — Rules and quality gate (proposed, ADR-020, Q4)

- **Quality profiles:** built-in **Sonar way** for Java, TypeScript, HTML, CSS (kept, not copied), so the rule set
  is the one SonarSource maintains. Changes only by copying the profile and documenting each change.
- **Quality gate `safe-zone`** (custom, set as default), conditions on **new code** (since the previous version):
  0 new bugs (reliability A), 0 new vulnerabilities (security A), 100 % security hotspots reviewed,
  maintainability A, duplicated lines ≤ 3 %, coverage on new code ≥ 80 % (Sonar way; lower only if Q4 says so).
- **Showing "fails on issues"** (audit S4): a branch with a hard-coded password / SQL-style injection / unused code
  → gate red → Jenkins FAILED at *Quality gate*, GitHub check red, merge blocked.

## 8. safe-zone — Security of SonarQube (proposed, ADR-018)

| Concern | How |
|---|---|
| Sign-in | *Force user authentication* on (anonymous sees only the login page); no self sign-up |
| Admin | default `admin` password changed by `setup.sh` from `sonarqube/secrets/admin_password` (git-ignored); one personal account per team member in `sonar-administrators` |
| Projects | **private**; `sonar-users` can browse / see source; only admins administer; demo `viewer` account with *Browse* only (like Jenkins) |
| Tokens | one **project analysis token** per project (can only analyse that project), stored as Jenkins credential `sonar-token` / GitHub Actions secret `SONAR_TOKEN`; never in the repo; masked in logs |
| Webhook | SonarQube → Jenkins with a webhook **secret** (HMAC), checked by the Jenkins plugin |
| Exposure | only `127.0.0.1:9000`; PostgreSQL not published, password from a secret file |

Check like mr-jenk: anonymous API call → 401, viewer can't administer (403), token of project A can't analyse B.

## 9. safe-zone — Continuous monitoring

- Every push to `main` (Jenkins) and every PR (Actions or Jenkins) is analysed; history in SonarQube *Activity*.
- A **nightly** analysis of `main` (Jenkins `cron('H 2 * * *')` on `main`, or an Actions `schedule`), so new rules and
  vulnerability data from SonarQube upgrades show up even without commits. **As built (§ 20):** Jenkins timer on
  `main` at 02:00 Athens time; tests + analysis, no deploy.
- The project overview (bugs, vulnerabilities, hotspots, coverage, duplication) is the dashboard for the demo.

## 10. safe-zone — Bonus (Q7)

| Bonus | Proposal |
|---|---|
| Notifications | (a) the existing **Discord** message gains a quality-gate line (pass/fail + link); (b) SonarQube's own **email** notifications ("quality gate changed", "new issues") via SMTP — Mailpit locally for the demo, or the team's mail server |
| IDE | **SonarQube for IDE** (VS Code extension `SonarSource.sonarlint-vscode`) in *connected mode* to `http://localhost:9000`, so the IDE uses the same rules and suppressions; added to `.vscode/extensions.json`; the user token stays in each developer's VS Code, never in the repo. IntelliJ: same plugin |

## 11. safe-zone — Audit questions → evidence

| # | Audit question | Evidence we will show |
|---|---|---|
| S1 | Web interface accessible and configured for the codebase | http://localhost:9000 after sign-in: both projects with analyses |
| S2 | Integrated with GitHub, analysis on every push | push / PR on GitHub → workflow run (self-hosted runner) → SonarQube analysis (Q1) |
| S3 | Set up with Docker, analyses in CI/CD | `sonarqube/docker-compose.yml`; Jenkins stages *Code analysis* + *Quality gate* |
| S4 | Pipeline analyses and fails on issues | branch with a deliberate vulnerability → gate red → Jenkins FAILED, nothing deployed; GitHub check red |
| S5 | Review and approval process | branch protection settings; a PR blocked until approval + green checks |
| S6–S8 | Comprehension: setup, integration, SonarQube's role | this file § 3–7; README step by step |
| S9 | Permissions protect results | private window → login only; `viewer` can't administer; tokens scoped per project |
| S10 | Rules configured, issues identified correctly | Sonar way profiles, `safe-zone` gate; issues list with real findings |
| S11 | Improvements committed | merged PRs that fix SonarQube issues; Activity graph trending down |
| S12–S13 | Bonus | Discord / email messages; SonarQube for IDE showing an issue while typing |

## 12. safe-zone — Implementation phases

Each phase is discussed before it's built ([CLAUDE.md](../CLAUDE.md)). Checklist: [TODO.md § 9](../TODO.md).

| Phase | Content | Depends on |
|---|---|---|
| 0 | 🟡 Q1, Q2 answered; job + README point at GitHub (2026-12-02). Left: Q3 … Q8, first push to GitHub, `aandriko` as collaborator. `gitea-login` removed | – |
| 1 | ✅ `sonarqube/`: SonarQube + PostgreSQL in Docker, `setup.sh` (admin password, auth, users, permissions, projects, tokens); security checks (§ 14, 2026-12-02). Quality gate → phase 2/3 (ADR-020), webhook → phase 3 | ADR-018 ✅ |
| 2 | ✅ Coverage: JaCoCo (backend), Vitest `lcov` (frontend); first manual analysis of both projects (§ 15, 2026-12-02) | phase 1 ✅ |
| 3 | ✅ Jenkins: SonarQube plugin + `casc.yaml`, *Code analysis* stage with the gate (§ 17); `main` #15 green, `sonar-gate-check` #2 red on the gate, `main` #16 cleaned up (2026-12-09); nightly analysis (§ 20) | phase 2 ✅ |
| 4 | ✅ GitHub: self-hosted runner + workflow `jenkins` that triggers Jenkins and reports its result (§ 18); first push: check `jenkins` success, Jenkins `main` #17 started 15 s after the push (2026-12-09) | Q1 ✅, Q5 ✅ |
| 5 | 🟡 Review process: `CODEOWNERS`, PR template, protection **applied** (§ 19, 2026-12-09); demo PR once `aandrik23` accepts the invitation | phase 4 ✅ |
| 6 | ✅ Fix the issues found, document the reviewed exceptions (§ 16, 2026-12-02 — done before phase 3, team decision) | phase 2 ✅ |
| 7 | Bonus (if Q7 = yes): email notifications, SonarQube for IDE | phase 1 |
| 8 | Audit: README set-up from a fresh clone, AUDIT-ANSWERS (S1 … S13), dry run | all |

## 13. safe-zone — Open questions for the team

| # | Question | Recommendation |
|---|---|---|
| Q1 | Where does the code live: GitHub primary (A), GitHub mirror (B) or zone01 only (C)? (§ 5) | ✅ **A** (2026-12-02). C (zone01 only) was considered and dropped: the audit asks for a GitHub repository |
| Q2 | GitHub repository private (needs Pro via the Student Pack for branch protection, G7) or public? | ✅ **Public** (2026-12-02); history checked, no secret ever committed |
| Q3 | How to gate PRs on Community Build (G2)? | ✅ (2026-12-02) one throw-away project per non-`main` branch (`…-branch-<name>`), deleted by `main` builds once the branch is gone; no third-party plugin (§ 17) |
| Q4 | Quality gate thresholds — keep Sonar way's 80 % coverage on new code? | ✅ (2026-12-02) Custom gate `safe-zone`: **all code** — no bugs, no vulnerabilities, hotspots 100 % reviewed; **new code** — Sonar way (coverage ≥ 80 %, duplication ≤ 3 %, ratings A). Findings fixed first (phase 6), then the gate in Jenkins (phase 3) |
| Q5 | Analysis in Jenkins, GitHub Actions or both? | ✅ (2026-12-09) **A:** GitHub Actions (self-hosted runner) triggers Jenkins on every push and reports its result as the check `jenkins`; the analysis runs only in Jenkins (§ 18) |
| Q6 | SonarQube accounts? | ✅ One admin per team member + demo `viewer` (2026-12-02, phase 1) |
| Q7 | Bonus in scope (notifications, IDE)? mr-jenk skipped its bonus | Yes for this one: both are small (Discord line + SonarQube for IDE); email optional |
| Q8 | Keep SonarQube running all the time or start it only for builds/demo (RAM, G5)? | ✅ Always on (`restart: unless-stopped`, 2026-12-02); it uses ~2 GB |

## 14. safe-zone — Phase 1 result: SonarQube in Docker (2026-12-02)

**Files:** [`sonarqube/`](../sonarqube/README.md) — `docker-compose.yml`, `setup.sh`, `.env.example`, README;
secrets in git-ignored `sonarqube/secrets/`. `.gitignore` now ignores `sonarqube/secrets/` (`sonarqube/.env` was
already covered by `.env`).

| Item | As built |
|---|---|
| Images | `sonarqube:26.11.0.134175-community` (Java 25, Ubuntu 24.04), `postgres:18.7-alpine` (SonarQube supports PostgreSQL 15–18) |
| Compose project | `safe-zone-sonarqube`; containers `safe-zone-sonarqube`, `safe-zone-sonarqube-db`; network `safe-zone-sonarqube` (fixed name, for Jenkins in phase 3) |
| Exposure | `127.0.0.1:9000` only; PostgreSQL not published |
| DB password | file secret; PostgreSQL reads `POSTGRES_PASSWORD_FILE`, SonarQube's entrypoint is wrapped to set `SONAR_JDBC_PASSWORD` from the file inside the container |
| Health | `api/system/status` = `UP` (healthy after ~50 s on the first start) |
| Memory | SonarQube 2.0 GiB, PostgreSQL 120 MiB (`docker stats`) |
| Web API | users and group membership through the v2 API (`api/users/create`, `api/user_groups/*` are deprecated since 10.4) |

**Found while building:**
- SonarQube gives **every signed-in user** the global permissions `scan` and `provisioning`, and the default project
  template gives them `issueadmin` and `securityhotspotadmin`. A "read-only" viewer could have uploaded analyses,
  created projects, closed issues and marked hotspots safe. `setup.sh` removes all four from `sonar-users`; admins
  keep them.
- A project analysis token needs its owner to have *Execute Analysis* on the project: after removing the global
  `scan`, `setup.sh` grants `scan` per project to `sonar-administrators` (first run failed with 403 before this).
- A failed token call left an empty token file; tokens are now written to a temporary file and moved into place
  only when complete.

**Checked (2026-12-02):** `setup.sh` first run → `.env` created, stops; second run → everything created; third and
fourth runs → nothing changed (idempotent). Logins sent to `curl` on stdin; no secret printed.

| Check | Result |
|---|---|
| Anonymous `api/projects/search`, `api/measures/component` | 401 |
| Default `admin`/`admin` | 401 (replaced) |
| `viewer` wrong password | 401 |
| `viewer` reads backend measures | 200 |
| `viewer` system info / change a setting / create project / create an analysis token | 403 / 403 / 403 / 403 |
| Team admin system info | 200 |
| Backend token: valid / reads the frontend project / system info | `valid:true` / 404 / 403 |
| Global permissions | `sonar-administrators`: admin, gateadmin, profileadmin, provisioning; `sonar-users`: none |
| Project permissions (both) | `sonar-administrators`: admin, scan, issueadmin, securityhotspotadmin; `sonar-users`: browse, see source |
| Projects | `safe-zone-backend`, `safe-zone-frontend`, both private |
| Published ports | `127.0.0.1:9000` only |
| `down` + `up` | admin login, users and projects kept; anonymous still 401 |

**Not checked yet:** the viewer can't change an issue (needs an analysis with issues — phase 2); a real scanner run
with each token, and that the backend token is refused for the frontend project (phase 2).

## 15. safe-zone — Phase 2 result: coverage and first analysis (2026-12-02)

**Code changes:**

| File | Change |
|---|---|
| `ecommerce-platform/pom.xml` | JaCoCo `0.8.16` for every module (agent + XML/HTML report in the `test` phase); `sonar-maven-plugin` `5.9.0.7382` in `pluginManagement`; `sonar.projectKey` / `projectName` = `safe-zone-backend`; `sonar.coverage.jacoco.xmlReportPaths` per module |
| `frontend/package.json`, `package-lock.json` | dev dependency `@vitest/coverage-v8` `4.1.11` (same version as Vitest; installed with Node 24.15.0 / the CI npm) |
| `frontend/angular.json` | unit-test option `coverageReporters: ["lcov", "text-summary"]`; coverage is switched on with `--coverage` |
| `frontend/sonar-project.properties` | project `safe-zone-frontend`; sources `src` without `*.spec.ts`, specs as tests, `lcov` path |
| `.gitignore` | `.scannerwork/`, `.sonar/` (scanner work files) |

The `Jenkinsfile` is unchanged: its Maven commands now also produce the JaCoCo reports. The analysis stages come in
phase 3.

**Coverage merge works:** JaCoCo appends to `target/jacoco.exec`, so the unit run (`clean package`) followed by the
integration run (`test`, no `clean`) — exactly the two Jenkins stages — gives one report:

| Module | Unit tests only | Unit + integration |
|---|---|---|
| user-service | lines 57.1 % | lines 95.8 %, branches 100 % |
| product-service | lines 50.8 % | lines 95.0 %, branches 86.7 % |
| media-service | lines 47.4 % | lines 87.1 %, branches 88.1 % |
| gateway, discovery | no tests → no report (counted as uncovered) | |

Tests: 86 unit + 43 integration (backend), 59 Vitest (frontend), all passing. Frontend coverage: lines 88.7 %,
branches 87.7 %; the `lcov` file uses relative paths (`src/app/...`) and contains no spec files.

**First analysis (2026-12-02)** — scanners run by hand with each project's token (`SONAR_TOKEN` from the secret file):
Maven scanner on the host; frontend with the pinned `sonarsource/sonar-scanner-cli:12.5.0.4351_8.5.0` image on the
`safe-zone-sonarqube` network (as Jenkins will).

| Project | Lines of code | Coverage | Duplication | Bugs | Vulnerabilities | Hotspots | Code smells | Gate |
|---|---|---|---|---|---|---|---|---|
| `safe-zone-backend` | 2 629 | 86.4 % | **12.0 %** | 1 (C) | **3 (D)** | 0 | 1 (A) | OK |
| `safe-zone-frontend` | 3 936 | 90.3 % | 1.0 % | **7 (C)** | 0 (A) | 0 | 2 (A) | OK |

| Count | Rule | Where / what |
|---|---|---|
| 3 | `java:S4502` (vulnerability) | CSRF protection disabled in the three services' Spring Security configs |
| 1 | `java:S6218` (bug) | a record with an array field without `equals` / `hashCode` / `toString` on its content |
| 1 | `java:S8786` | a regular expression with super-linear runtime (ReDoS risk) |
| 6 | `typescript:S9383` (bug) | promises neither awaited nor `.catch`-ed (e.g. `router.navigate`) |
| 1 | `typescript:S2699` | a test case without an assertion |
| 1 | `typescript:S8786` | the same regular-expression issue in the frontend |
| 1 | `Web:InputWithoutLabelCheck` | an `<input>` without an associated label (accessibility) |

**Why both gates are OK:** the built-in gate checks only **new code**, and on a first analysis everything is old code.
With it, the pipeline would *not* fail on the issues above → the gate conditions are decision **Q4** (phase 3). The
findings themselves are triaged and fixed in phase 6; the CSRF ones are probably safe (stateless JWT in the
`Authorization` header, no cookies) and would be marked so with that reason after review.

**Checks left open in phase 1, now done:**

| Check | Result |
|---|---|
| `viewer` *accepts* a real issue | 403 |
| `viewer` comments on an issue | 200 — SonarQube ties comments to read access; a comment doesn't change any result (test comment deleted) |
| Backend token used for the frontend project | scanner refused: "You're not authorized to analyze this project" |

**Found:** `~/.docker/config.json` on this machine is empty (one newline). The Docker CLI accepts it, but Testcontainers
can't parse it and one integration test class failed. Not a project problem (the Jenkins agent has its own home);
the run above used `DOCKER_CONFIG` pointing to a folder with `{}`. Documented in DEVELOPMENT.md.

## 16. safe-zone — Phase 6: the first findings fixed (2026-12-02)

Done before phase 3 (team decision 2026-12-02), so that `main` passes the stricter `safe-zone` gate (Q4) as soon as
Jenkins enforces it.

| Finding (§ 15) | Decision | Change |
|---|---|---|
| 3 × `java:S4502` CSRF disabled (user-, product-, media-service `SecurityConfig`) | **Safe, kept.** The APIs are stateless (`SessionCreationPolicy.STATELESS`) and authenticate only with a JWT in the `Authorization` header; the frontend keeps the token in `localStorage`, no cookie is used. Browsers never attach that header to a cross-site request, so a forged request has no credentials. Turning CSRF on would only break the API | Comment in each `SecurityConfig`; reviewed exception in the root `pom.xml` (`sonar.issue.ignore.multicriteria`): rule `java:S4502` in `**/config/SecurityConfig.java` only. Kept in the repo (not only in SonarQube's database), so every project key and every branch sees it |
| `java:S6218` record `StoredImage(byte[] content, …)` compared arrays by reference | Fixed | `equals` / `hashCode` on the array content, `toString` prints only the size (never image bytes); `StoredImageTest` (3 tests) |
| `java:S8786` `@Pattern(".*\\S.*")` on the profile name: backtracking | Fixed | possessive `\\s*+\\S.*` (linear). There was no test for this rule: `UpdateProfileRequestTest` (4 tests: valid names, empty / blank names, optional, 50 000 spaces rejected in < 1 s). Difference: a name starting with a line break is now accepted; the service trims names anyway |
| 6 × `typescript:S9383` router navigation promises ignored | Fixed | `void this.router.navigate…(…)`: the result is deliberately unused (`app.ts`, `auth.interceptor.ts`, `login.ts`, `register.ts`, `product-form.ts` × 2) |
| `typescript:S2699` test without assertion (`product.spec.ts`) | Fixed | the test now also checks the returned product list |
| `typescript:S8786` `/=+$/` in the test JWT helper | Fixed | `/=/g`: base64 has `=` only as trailing padding, so the result is the same |
| `Web:InputWithoutLabelCheck` hidden avatar file input (`profile.html`) | Fixed | `aria-labelledby="avatar-title"` (the "Profile photo" heading) and `aria-describedby="avatar-help"` |
| Backend duplication 12 % | **Kept by design** | The repeated classes (`ErrorResponse`, `JsonAuthErrorHandler`, `SecurityConfig`, exception handlers, model/DTO shapes) are per service on purpose: no shared code between services (ADR-003 removed `common-security`; R-CQ-02, ADR-004). The `safe-zone` gate limits duplication on **new** code (≤ 3 %), so new copies are still caught |

**Checked (2026-12-02):** `format.sh` run; backend 93 unit + 43 integration tests, frontend 59 tests + production
build — all pass. Re-analysis of both projects:

| Project | Bugs | Vulnerabilities | Hotspots | Code smells | Ratings | Coverage | Duplication |
|---|---|---|---|---|---|---|---|
| `safe-zone-backend` | 0 | 0 | 0 | 0 | A / A / A / A | 86.6 % | 11.8 % (by design) |
| `safe-zone-frontend` | 0 | 0 | 0 | 0 | A / A / A / A | 90.3 % | 1.0 % |

The fixes reach GitHub with the team's next commit and push (R-SQ-10: "addressed and committed").

## 17. safe-zone — Phase 3: analysis and quality gate in Jenkins (2026-12-02)

Decisions taken: **Q4** (2026-12-02) custom gate, findings fixed first (§ 16); **Q3** (2026-12-02) one throw-away
SonarQube project per non-`main` branch, no third-party branch plugin.

**Quality gate `safe-zone`** (created by `sonarqube/setup.sh`, the default for every project):

| Scope | Condition (fails when) |
|---|---|
| All code | reliability issues > 0 · security issues > 0 · security hotspots reviewed < 100 % |
| New code (Sonar way) | new issues > 0 · coverage < 80 % · duplicated lines > 3 % · hotspots reviewed < 100 % |

Metric names are the MQR-mode ones of Community Build 26 (`software_quality_reliability_issues`,
`software_quality_security_issues`); a new gate already contains the four Sonar way conditions.

**Pipeline** (`Jenkinsfile`): new stage **Code analysis** after *Integration tests*, before *Docker images*, on every
branch:

| Parallel stage | Agent | Scanner | Coverage it reads |
|---|---|---|---|
| Backend analysis | `agent-backend` | `./mvnw sonar:sonar` (sonar-maven-plugin 5.9) | JaCoCo of the Backend + Integration stages (same workspace) |
| Frontend analysis | `agent-frontend` | `npx @sonar/scan@5.1.0` on the agent's JDK 21 | lcov of the Frontend stage (`ng test … --coverage` added) |

- Both run inside `withSonarQubeEnv` (Jenkins plugin `sonar` 2.19.1: server URL + token, link on the build page) with
  `sonar.qualitygate.wait=true`: the scanner waits for the gate and exits non-zero when it is red → the stage fails,
  Discord says "failed in Backend analysis / Frontend analysis", **nothing is deployed**.
- `main` → projects `safe-zone-backend` / `-frontend` with their own analysis tokens. Other branches →
  `safe-zone-<backend|frontend>-branch-<branch>` (characters other than `A-Za-z0-9_.-` become `-`), created on the
  first analysis by the technical SonarQube user **`jenkins-ci`** (global *Execute Analysis* + *Create Projects*
  only; the permission template makes a project's creator its admin).
- `main` builds then delete the branch projects whose branch no longer exists on GitHub (`git ls-remote`); `jenkins-ci`
  can only delete projects it created. A failing clean-up never fails the build.

**Jenkins configuration:** plugin `sonar:2.19.1` (`plugins.txt`); `casc.yaml`: SonarQube installation `sonarqube` →
`http://sonarqube:9000`, credentials `sonar-token-safe-zone-backend`, `sonar-token-safe-zone-frontend`,
`sonar-token-ci` (secret text, from `sonarqube/secrets/` mounted as Docker secrets); `docker-compose.yml`: both agents
join the external network `safe-zone-sonarqube` → **start SonarQube before Jenkins**.

**Differences from the plan (§ 4):**

| Plan | As built | Why |
|---|---|---|
| `waitForQualityGate` + SonarQube → Jenkins webhook | `sonar.qualitygate.wait=true` in each scanner | works for two analyses in parallel (one `waitForQualityGate` can't tell them apart), and needs no inbound webhook or webhook secret |
| PR keys `…-pr-<n>` | branch keys `…-branch-<name>` | the plain Git branch source builds branches, not pull requests; a PR's branch is analysed the same way |
| SonarScanner CLI image on the frontend agent | npm scanner `@sonar/scan` | `agent-frontend` has Node + JDK 21 but no Docker |
| JRE downloaded by the scanner | the agent's JDK 21 (`skipJreProvisioning`) | SonarSource currently advises turning JRE provisioning off; `java` isn't on the agent's PATH, so it's taken from `JAVA_HOME` |

**Checked (2026-12-02), before pushing:**

| Check | Result |
|---|---|
| `setup.sh` twice | gate created with 7 conditions, set as default; `jenkins-ci` with `scan` + `provisioning` only; token created once |
| Planted bug (`value === NaN`) analysed as a branch project with `jenkins-ci` + `qualitygate.wait` | **QUALITY GATE STATUS: FAILED**, scanner exit 3; failed condition: reliability issues = 2 |
| That branch project | private; only `jenkins-ci` is admin |
| `jenkins-ci` deletes `safe-zone-backend` (main) / its branch project | 404 / 204 |
| Jenkins after rebuild | plugin `sonar` 2.19.1 active; installation `sonarqube` as in `casc.yaml`; the 3 tokens are credentials; `gitea-login` gone; both agents online |
| Agents → `http://sonarqube:9000/api/system/status` | `UP` from both |
| npm scanner on `agent-frontend` (branch project) | Java 21.0.12 of the agent, lcov imported, gate **PASSED** |
| Clean-up script on `agent-backend` (`sh`, as in Jenkins) | deleted the project of a branch that doesn't exist; kept the one of `main` |
| `ng test --coverage` with the JUnit reporters | both `lcov.info` and `junit.xml` (59 tests) written |
| Jenkins linter | "Jenkinsfile successfully validated." |

**Still to check:** ~~a real `main` build with both analysis stages green and the deploy after them~~ (done, `main` #15 below);
the failure check on a test branch (a deliberate issue → *Code analysis* red, nothing deployed, Discord ❌); the
branch project removed by the next `main` build after the test branch is deleted.

**First real run (2026-12-03): `main` #15 SUCCESS** in 8.8 min — commit `514db65` pushed to GitHub, picked up by the
branch scan, all stages green, "deployed #15 (now :stable)":

| Stage | Time | Result |
|---|---|---|
| Backend ∥ Frontend | 91 s ∥ 81 s | unit tests; frontend now with `--coverage` |
| Integration tests | 132 s | |
| Code analysis: Backend analysis ∥ Frontend analysis | 71 s ∥ 45 s | **QUALITY GATE STATUS: PASSED** for `safe-zone-backend` and `safe-zone-frontend` (project tokens) |
| Docker images → Deploy → Smoke test → Promote | 78 s → 107 s → 37 s → 2 s | deployed, Newman green |

SonarQube after #15: backend coverage 86.6 % (the same as the local unit + integration run, so the JaCoCo merge works
in Jenkins), frontend 90.3 %, 0 reliability and 0 security issues, gate OK. The frontend scanner ran on the agent's
Java 21.0.12 and imported `coverage/frontend/lcov.info`. The clean-up found no branch projects (none exist). None of the
three SonarQube tokens appears in the console log (searched for their values; Jenkins masks them as `****`).
Increase in build time: ~2 min (analysis stages), 5.5 → 8.8 min including the slower first-run downloads.

**Failure check (2026-12-03): branch `sonar-gate-check`** (commit `00e1659`, never merged) adds
`frontend/src/app/core/utils/price-sort.ts`: `[...prices].sort()` on numbers — a real bug (default sort compares
strings: `[10, 9, 1]` → `[1, 10, 9]`) that compiles and breaks no test, so only SonarQube can catch it. (The first
candidate, `value === NaN`, was dropped: TypeScript itself rejects it with TS2845, so the build would have failed at
*Frontend* instead.)

| Build | Result | What happened |
|---|---|---|
| — | not built | the branch was pushed and deleted within seconds, before the 2-minute branch scan (same lesson as MR-JENK § 16) |
| #1 | FAILURE, 41.7 min — **not valid** | the machine slept ~11:57–12:31: a MongoDB test container "started in 34 min", then both analysis stages failed to fetch from GitHub ("Connection reset by peer", 3 attempts). No scanner ran |
| **#2** (started by hand) | **FAILURE, 4.9 min** | Backend 90 s ∥ Frontend 72 s ✅, Integration tests 147 s ✅, **Frontend analysis ❌ `QUALITY GATE STATUS: FAILED`**, Backend analysis aborted (fail-fast), Docker images … Promote skipped, Discord message sent |

SonarQube after #2: `safe-zone-frontend-branch-sonar-gate-check` — gate ERROR on reliability issues = 1, issue
`typescript:S2871` at `price-sort.ts:5` ("Provide a compare function…"); `safe-zone-backend-branch-sonar-gate-check`
also exists (its analysis started before fail-fast). Both private, administered only by `jenkins-ci`. `main`'s projects
are untouched.

**Branch clean-up (2026-12-09): `main` #16 SUCCESS** in 5.4 min (commit `8c4a337`, after `sonar-gate-check` was deleted
on GitHub): gate PASSED for both projects, then the clean-up logged `SonarQube: deleted
safe-zone-backend-branch-sonar-gate-check (branch sonar-gate-check is gone)` and the same for the frontend project;
deployed #16 (now :stable). SonarQube is back to the two `main` projects. **Phase 3 is complete** except the nightly
analysis (§ 9).

## 18. safe-zone — Phase 4: GitHub integration (2026-12-09)

Decision **Q5 = option A** (2026-12-09): GitHub Actions triggers Jenkins; Jenkins stays the only place that builds,
analyses and deploys (no second analysis in Actions, no third-party webhook relay).

**How it works:** on every push, the workflow [`.github/workflows/jenkins.yml`](../.github/workflows/jenkins.yml)
("CI", job/check **`jenkins`**) runs on a **self-hosted runner** on our machine ([`github-runner/`](../github-runner/README.md)).
It starts Jenkins' branch scan (so the build starts at once instead of after up to 2 minutes), finds Jenkins' build of
exactly the pushed commit, waits for it, prints its stages (log + job summary on GitHub) and fails when Jenkins fails —
e.g. on a red SonarQube quality gate. The check is what branch protection will require (phase 5).

| Piece | As built |
|---|---|
| Runner | `ghcr.io/actions/actions-runner:2.338.2` in Docker (Compose project `safe-zone-github-runner`), name `safe-zone-local`, labels `self-hosted, linux, x64, safe-zone`; outbound connection to GitHub only, no published port; registration kept in a volume |
| Jenkins account | new technical user **`github-actions`** (`casc.yaml`): Overall/Read, Job/Read, Job/Build only; password in `jenkins/secrets/github_actions_password` (`jenkins/setup.sh`), used once by `github-runner/setup.sh` to create an **API token** |
| Token | `github-runner/secrets/jenkins_api_token` (git-ignored) → `/home/runner/.jenkins_api_token` in the container (mode 600); never stored in GitHub |
| Public-repo safety | `push` trigger only (no `pull_request`), no checkout, read-only `GITHUB_TOKEN`, fork workflows of **all** outside contributors need approval (`setup.sh`, was "first-time contributors"), no Docker socket |

**Found while building:**
- `casc.yaml` is copied into the controller image: a plain `up -d` reloaded the secrets but not the new user (401);
  `up -d --build` is needed after a `casc.yaml` change (as `jenkins/README.md` says).
- The secret files keep the host's owner (uid 1000, mode 600) inside the container, but the image's user `runner` is
  uid 1001: the first registration got an empty token. `entrypoint.sh` now reads them with `sudo` (the official image
  allows it) and fails if it can't.
- **`jenkins/secrets/viewer_password` was empty** (0 bytes): `jenkins/setup.sh` (run for the new password) filled it with
  a new random password; after the restart `viewer` signs in with it (200). The old viewer password no longer works.

**Checked (2026-12-09):**

| Check | Result |
|---|---|
| Jenkins after `--build` | `github-actions`: `/api/json` 200, job read 200; `/manage/`, credentials, job `config.xml` 403; `viewer` / `developer` 200; anonymous 403; agents online; no SEVERE in the log |
| `github-runner/setup.sh` | token created, fork-approval policy set, runner **online** on GitHub (`safe-zone-local`, labels as above) |
| `down` + `up` of the runner | "using the saved registration", online again (no new registration) |
| Workflow script in the runner container, `main` @ `8c4a337` | scan started, found build #16, stages printed + job summary, **exit 0** |
| Same for `sonar-gate-check` @ `00e1659` | found build #2, "finished FAILURE: the check fails", **exit 1** |
| Workflow file | valid YAML, the only trigger is `push`, the embedded Python compiles |

**Still to check:** ~~the workflow runs on GitHub for a push and shows the check `jenkins`~~ — done (below).

**First run on GitHub (2026-12-09): push of `c10e6b9` to `main`.**

| Time (local) | What |
|---|---|
| 05:52:55 | GitHub starts workflow **CI** (event `push`) |
| 05:53:10 | Jenkins `main` #17 starts — cause "Branch indexing", i.e. the scan the workflow triggered (15 s after the push, instead of up to 2 min) |
| 05:58:29 | #17 SUCCESS in 5.0 min (both analyses: gate passed; deployed #17, now `:stable`) → workflow **success** |

The job `jenkins` ran on runner `safe-zone-local` (labels `self-hosted, safe-zone`), printed Jenkins' 11 stages and
"Jenkins build #17: SUCCESS"; commit `c10e6b9` carries the check **`jenkins: success`**. Phase 4 is complete.

## 19. safe-zone — Phase 5: code review and approval (2026-12-09)

Decision (2026-12-09): the rules **also apply to admins** (no one can push to `main` around the review).

**Files (in the repo, reviewed like code):**

| File | What |
|---|---|
| [`.github/CODEOWNERS`](../.github/CODEOWNERS) | `* @GiannisPap29 @aandrik23`: every file has both team members as owners → each pull request needs the *other* member's approval |
| [`.github/pull_request_template.md`](../.github/pull_request_template.md) | what / why, how it was tested, author checklist (check `jenkins` green, SonarQube issues fixed or explained, docs, no secrets, formatter), reviewer note |
| [`.github/branch-protection.json`](../.github/branch-protection.json) | the protection of `main`, applied with `gh api` (command below) |

**Protection of `main`:**

| Rule | Setting |
|---|---|
| Changes only through pull requests | required |
| Approvals | 1, from a **code owner**; approval by someone other than the last pusher (`require_last_push_approval`) |
| New commits after an approval | dismiss it (`dismiss_stale_reviews`) |
| Required check | **`jenkins`**, only from the GitHub Actions app (id 15368) — tests + SonarQube gate; the branch must be up to date with `main` (`strict`) |
| Review conversations | must be resolved |
| Force push / deleting `main` | not allowed |
| Admins | the same rules (`enforce_admins`) |

Apply / re-apply (needs admin rights; idempotent):

```bash
gh api -X PUT repos/GiannisPap29/safe-zone/branches/main/protection --input .github/branch-protection.json
gh api -X PATCH repos/GiannisPap29/safe-zone -F delete_branch_on_merge=true
```

`delete_branch_on_merge`: a merged branch is deleted on GitHub, so the next `main` build removes its SonarQube branch
projects (§ 17).

**Order (found while preparing):** `aandrik23` hasn't accepted the collaborator invitation yet (sent 2026-12-03). With
the rules also on admins, protecting `main` before that would leave nobody able to approve a merge. So: (1) push these
files directly — the last direct push to `main`; (2) `aandrik23` accepts; (3) apply the protection; (4) the first pull
request is the demo (blocked until `jenkins` is green and the other member approves).

**Checked:** the required check's source — `jenkins` on `c10e6b9` comes from app `github-actions`, id 15368; the
protection JSON is valid; `aandrik23` is a GitHub user account. Applying and the demo pull request: after step 2.

**Applied (2026-12-09, option A: before the second member joined).** Files pushed as the last direct push (`bd41e2d`),
then `gh api … branches/main/protection --input .github/branch-protection.json` and `delete_branch_on_merge=true`.
Read back from GitHub: required check `jenkins` (app 15368), strict; 1 approval, code owners, dismiss stale, last-push
approval; enforce admins; conversation resolution; no force push, no deletion; `main` protected.

| Check | Result |
|---|---|
| Admin (GiannisPap29) moves `main` through the API (to the commit it already points at) | **422** "Changes must be made through a pull request. Required status check "jenkins" is in progress." — `main` unchanged |
| GitHub's CODEOWNERS check | 1 error until Andreas accepts: "Unknown owner @aandrik23 … write access" (expected; the file is right for then) |

Correction to the order above: "rules also for admins" can't lock the repository for good — an admin can always change
or remove the protection itself. Until `aandrik23` accepts, pull requests simply wait for an approval.

**Still to check (after `aandrik23` accepts):** CODEOWNERS without errors; the demo pull request — blocked until
`jenkins` is green and the other member approves, a new commit dismisses the approval, merge → Jenkins deploys `main`.

## 20. safe-zone — Nightly analysis of `main` (R-SQ-06, 2026-12-09)

Decision (2026-12-09): a Jenkins timer at **02:00** (Athens time), as proposed in § 9; not an Actions `schedule` (the
workflow stays push-only).

| Piece | As built (`Jenkinsfile`) |
|---|---|
| Timer | `triggers { cron(env.BRANCH_NAME == 'main' ? 'TZ=Europe/Athens\n0 2 * * *' : '') }` — only `main` gets a timer. The controller runs in UTC, so the time zone is part of the spec |
| What runs | Backend ∥ Frontend, Integration tests, **Code analysis** (both projects, gate `safe-zone`, branch clean-up) — the current rules and gate against the unchanged code |
| What doesn't | Docker images, Deploy, Smoke test, Promote: `when { … branch 'main'; not { triggeredBy 'TimerTrigger' } }` — nothing new to ship, the running app stays as it is |
| Discord | title `(main, nightly)`; deployment line "not deployed (nightly analysis: the running app is unchanged)" |
| Takes effect | after `main` has run this `Jenkinsfile` once (Jenkins registers the trigger on the branch job then) |

**Checked (2026-12-09):** Jenkins linter "successfully validated"; Jenkins itself parsed the spec (script console,
`CronTabList`): next runs 2026-12-10 00:00 UTC = 02:00 EET, then 2026-12-11 02:00 EET.

**Limit:** the machine must be on at 02:00. Jenkins doesn't catch up a missed run; the next push to `main` and the
following night still analyse.

**Still to check (after the merge):** the branch job `main` lists the timer trigger; the first nightly build: cause
"Started by timer", analysis stages green, deploy stages skipped, Discord message as above.
