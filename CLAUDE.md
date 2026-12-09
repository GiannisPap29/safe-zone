# CLAUDE.md — rules for working on buy-01

buy-01 is a school e-commerce project: Spring Boot microservices (`ecommerce-platform/`) and an Angular front end
(`frontend/`, Angular 22; the CLI needs Node.js ≥ 22.22.3). Read [README.md](README.md) and [docs/](docs/) before changing anything.

## How to work with the user

- **Discuss before changing.** Don't create, move or edit files on your own initiative. Propose, wait for a
  decision, then apply only what was agreed.
- **One topic and one question per message.** Keep explanations short and give a recommendation.
- **Never run `git add`, `git commit` or `git push`.** When asked, give a short one-line commit message only;
  the user commits.
- Report results honestly: say what was tested, what failed and what was skipped.

## Architecture

- Decisions are recorded in [docs/DECISIONS.md](docs/DECISIONS.md) (ADR-001 … ADR-011). Follow them; changing one
  needs the user's agreement first.
- The data model in [docs/DATA-MODEL.md](docs/DATA-MODEL.md) is fixed. Don't add fields.
- The requirements baseline is [docs/REQUIREMENTS.md](docs/REQUIREMENTS.md).
- API paths start with `/api` and are owned by each service (ADR-007).

## Code

- Java 21, Spring Boot 3.5.16, Spring Cloud 2025.0.3. Match the style of the surrounding code.
- **Formatting:** after changing any `.java` file, run `ecommerce-platform/format.sh`. It applies the shared
  profile `ecommerce-platform/eclipse-formatter.xml`, the same one VS Code uses for `Ctrl+Shift+I`.
- Errors go through each service's global exception handler (JSON body, correct 4xx code, no unhandled 5xx).
- Build and run commands: [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md).

## Secrets

- Secrets live only in the git-ignored `.env` at the repo root. Never commit it, never print its values.
- Document every new variable in `.env.example` (placeholder value + how to generate it).
- No default values for secrets in `application.properties`.

## Docs

- After a change, update the affected docs, at least [docs/ROADMAP.md](docs/ROADMAP.md) (done / known issues),
  plus API, ARCHITECTURE or README when they are affected.

## mr-jenk — Jenkins CI/CD

- Plan, decisions and evidence: [docs/MR-JENK.md](docs/MR-JENK.md) (ADR-012 … ADR-017; ADR-016 withdrawn, no bonus).
- Jenkins lives in `jenkins/` (Docker, configured as code in `jenkins/controller/casc.yaml`); the pipeline is the root
  `Jenkinsfile`. Changes to Jenkins go into those files, not into the Jenkins UI (JCasC overwrites UI changes).
- Jenkins' secrets are files in the git-ignored `jenkins/secrets/` and `jenkins/.env`; never print or commit them.
- Every push to `main` on GitHub (`GiannisPap29/safe-zone`, ADR-019) is built **and deployed** to https://localhost within ~2 minutes; try risky pipeline
  changes on another branch (built and tested, never deployed) or with Jenkins *Replay*.
- Before pushing a `Jenkinsfile` change, validate it with Jenkins' linter
  (`POST /pipeline-model-converter/validate`, command in [jenkins/README.md](jenkins/README.md)).

## safe-zone — SonarQube

- Plan, open questions and evidence: [docs/SAFE-ZONE.md](docs/SAFE-ZONE.md) (ADR-018 … ADR-022, **Proposed**);
  requirements R-SQ-01…12 / audit S1…S13 in [docs/REQUIREMENTS.md § 6](docs/REQUIREMENTS.md); checklist TODO.md § 9.
- Q1 answered (2026-12-02): **GitHub is the main repository** (https://github.com/GiannisPap29/safe-zone, public);
  zone01 receives `main` for submission. Remaining open questions: Q3 … Q5, Q7.
- SonarQube lives in `sonarqube/` (Docker, UI on http://localhost:9000), configured by `sonarqube/setup.sh` through the
  Web API. Change SonarQube settings in `setup.sh`, not only in the UI. Its secrets are files in the git-ignored
  `sonarqube/secrets/` and `sonarqube/.env`; never print or commit them.
- Start SonarQube before Jenkins: the Jenkins agents join SonarQube's Docker network, and Jenkins reads the SonarQube
  tokens from `sonarqube/secrets/`. Every branch build runs *Code analysis*; a red quality gate fails the build.
- GitHub Actions: `.github/workflows/jenkins.yml` runs on the self-hosted runner in `github-runner/` (start it after
  Jenkins) and only triggers Jenkins and reports its result (check `jenkins`). Keep it `push`-only with no checkout:
  the repository is public. Runner secrets live in the git-ignored `github-runner/secrets/`.
- Review process (ADR-021): since 2026-12-09 `.github/branch-protection.json` is applied: `main` takes changes only through pull
  requests with a green `jenkins` check and the other team member's approval (also for admins). Suggest a branch +
  pull request for every change; never suggest a direct push to `main`.

## Local testing notes

- Use `mongo:8.2`: `mongo:8.0` doesn't start on Linux kernel 6.19+ (MongoDB bug SERVER-121912). The root
  `docker-compose.yml` already uses 8.2 and publishes 27017 / 27018 / 27019, so throwaway test containers need
  other ports.
