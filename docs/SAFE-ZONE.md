# safe-zone — SonarQube code quality for buy-01

Started: 2026-11-23. **Status (2026-12-02):** GitHub is the main repository (ADR-019); **phases 1–2 done** — SonarQube runs in Docker, secured and configured by `setup.sh` (§ 14); coverage reports and the first analysis of both projects (§ 15). Open decisions: § 13.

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
  vulnerability data from SonarQube upgrades show up even without commits.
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
| 3 | Jenkins: SonarQube plugin + `casc.yaml`, *Code analysis* + *Quality gate* stages, Discord line; failure check on a test branch | phase 2 |
| 4 | GitHub: repository / remotes per Q1, self-hosted runner, Actions workflow, PR analysis keys, nightly run | Q1, phase 2 |
| 5 | Review process: branch protection, `CODEOWNERS`, PR template; demo PR blocked → approved | phase 4 |
| 6 | Fix the issues found (PRs), document accepted / false-positive ones | phase 3 |
| 7 | Bonus (if Q7 = yes): email notifications, SonarQube for IDE | phase 1 |
| 8 | Audit: README set-up from a fresh clone, AUDIT-ANSWERS (S1 … S13), dry run | all |

## 13. safe-zone — Open questions for the team

| # | Question | Recommendation |
|---|---|---|
| Q1 | Where does the code live: GitHub primary (A), GitHub mirror (B) or zone01 only (C)? (§ 5) | ✅ **A** (2026-12-02). C (zone01 only) was considered and dropped: the audit asks for a GitHub repository |
| Q2 | GitHub repository private (needs Pro via the Student Pack for branch protection, G7) or public? | ✅ **Public** (2026-12-02); history checked, no secret ever committed |
| Q3 | How to gate PRs on Community Build (G2)? | Throw-away project key per PR (§ 4); no third-party branch plugin |
| Q4 | Quality gate thresholds — keep Sonar way's 80 % coverage on new code? | Yes, 80 % on new code; existing code isn't blocked |
| Q5 | Analysis in Jenkins, GitHub Actions or both? | **Both:** Actions on every push/PR (GitHub check, blocks merge); Jenkins on every build (blocks deploy) |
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
