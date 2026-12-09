# mr-jenk — Jenkins

The Jenkins server for buy-01's CI/CD pipeline: one controller and two build agents in Docker, on this machine,
configured entirely as code. Plan and reasoning: [docs/MR-JENK.md](../docs/MR-JENK.md),
[ADR-012](../docs/DECISIONS.md#adr-012--mr-jenk-jenkins-hosting-agents-and-security).

| Container | Image | Role |
|---|---|---|
| `buy01-jenkins` | `jenkins/jenkins:2.580.2-lts-jdk21` + plugins + JCasC | Controller: UI on <http://localhost:8090>, **0 executors** |
| `buy01-jenkins-agent-backend` | `jenkins/ssh-agent:9.2.0-jdk21` + Docker CLI/Compose | Labels `maven docker deploy`: Maven, Testcontainers, image builds, deployment |
| `buy01-jenkins-agent-frontend` | `jenkins/ssh-agent:9.2.0-jdk21` + Node.js 24.15.0 | Label `node`: Angular tests and build |

The controller starts the agents over SSH, inside the private Docker network. Only the UI is published, and only
on `127.0.0.1`.

## Files

| File | What it is |
|---|---|
| `docker-compose.yml` | The three containers, their volumes and the secret files |
| `controller/Dockerfile` | Controller image: LTS + plugins + `casc.yaml`, no setup wizard |
| `controller/plugins.txt` | Plugins with pinned versions |
| `controller/casc.yaml` | Configuration as Code: users, permissions, agents, credentials (no secret values) |
| `agent-backend/Dockerfile`, `agent-frontend/Dockerfile` | Agent images |
| `setup.sh` | One-time setup: creates `.env` and `secrets/` |
| `.env.example` | Non-secret settings (user names, docker group id, agents' public key) |
| `.env`, `secrets/` | Created by `setup.sh`, **git-ignored** |

## Start

Full fresh-clone setup with every value to fill in: root
[README → mr-jenk — Set up from a fresh clone](../README.md#mr-jenk--set-up-from-a-fresh-clone-step-by-step).

You need Docker with Compose v2, and the application's `.env` at the repo root (see the root
[README](../README.md#run-with-docker-step-by-step)); Jenkins stores it as the `buy01-env` credential for the
deployment.

```bash
./jenkins/setup.sh                                          # once
# edit jenkins/.env: JENKINS_ADMIN1_ID, JENKINS_ADMIN2_ID
# put the Discord webhook URL in jenkins/secrets/discord_webhook
docker compose -f jenkins/docker-compose.yml up -d --build
```

Open <http://localhost:8090> and sign in. There is no setup wizard and no sign-up page.

```bash
docker compose -f jenkins/docker-compose.yml ps        # health
docker compose -f jenkins/docker-compose.yml down      # stop, keeps Jenkins' data and the agents' SSH host keys (volumes)
docker compose -f jenkins/docker-compose.yml down -v   # also deletes the build history and the host keys
```

After changing `casc.yaml`, `plugins.txt` or a secret file, rebuild/restart:
`docker compose -f jenkins/docker-compose.yml up -d --build`. JCasC applies `casc.yaml` on every start, so changes
made by hand in the UI are overwritten by the file.

## The pipeline job

`casc.yaml` also creates the **multibranch** job `buy01` (Job DSL): it scans the public GitHub repository
(`GiannisPap29/safe-zone`, ADR-019) every 2 minutes without a credential and runs the root [`Jenkinsfile`](../Jenkinsfile) for every branch that has one.
A new commit or branch starts a build at the next scan; **Scan Multibranch Pipeline Now** on the job page scans
immediately.

To look at a build, open it and click **Stages** (Pipeline Graph View plugin): stages that never ran after a failure
are shown as *skipped*. The older *Stage View* on the branch page paints them red, as if they had failed.

## Validate the Jenkinsfile before pushing

Jenkins checks the declarative syntax without running anything (admin user and password as in `jenkins/secrets/`):

```bash
U=<admin-user>; P="$U:$(cat jenkins/secrets/admin1_password)"; J=http://localhost:8090
CRUMB=$(curl -s -u "$P" -c /tmp/jenkins.cookies "$J/crumbIssuer/api/json" | python3 -c "import sys,json;d=json.load(sys.stdin);print(d['crumbRequestField']+':'+d['crumb'])")
curl -s -u "$P" -b /tmp/jenkins.cookies -H "$CRUMB" -X POST -F "jenkinsfile=<Jenkinsfile" "$J/pipeline-model-converter/validate"
# -> "Jenkinsfile successfully validated."
```

## Accounts and permissions

Jenkins' own user database; **sign-up is off** and **anonymous users get nothing** (only the login page).

| Account | Password file | Permissions |
|---|---|---|
| `JENKINS_ADMIN1_ID`, `JENKINS_ADMIN2_ID` (one per team member) | `secrets/admin1_password`, `secrets/admin2_password` | Overall/Administer |
| `developer` (demo) | `secrets/developer_password` | read, build, cancel |
| `viewer` (demo) | `secrets/viewer_password` | read only |
| `github-actions` (technical, safe-zone) | `secrets/github_actions_password` (used once to create the runner's API token) | read + start builds (the GitHub Actions runner, [github-runner/](../github-runner/README.md)) |

`setup.sh` generates random passwords. To change one, write the new password into its file and restart the
controller.

## Secrets

Secrets never appear in the repository, in `casc.yaml` or in an environment variable. They are files in
`jenkins/secrets/`, mounted by Docker Compose in `/run/secrets/` and read by `casc.yaml`, which turns them into
Jenkins credentials:

| Credential ID | Type | Source | Used for |
|---|---|---|---|
| `agent-ssh-key` | SSH private key (system scope) | `secrets/agent_ssh_key` | controller → agents |
| `discord-webhook` | secret text | `secrets/discord_webhook` | notifications to `#buy01-ci` |
| `buy01-env` | secret file | `../.env` (the application's `.env`) | deployment with Docker Compose |
| `sonar-token-safe-zone-backend`, `sonar-token-safe-zone-frontend` | secret text | `../sonarqube/secrets/token_safe-zone-*` | SonarQube analysis of `main` (each token: its own project only) |
| `sonar-token-ci` | secret text | `../sonarqube/secrets/token_jenkins_ci` | SonarQube analysis of other branches (user `jenkins-ci`, per-branch projects) |

The SonarQube tokens are created by `./sonarqube/setup.sh`: run it **before** starting Jenkins. The agents also join
SonarQube's Docker network `safe-zone-sonarqube` (http://sonarqube:9000), which must exist when Jenkins starts.

**Git checkout:** the GitHub repository is public, so Jenkins clones it over HTTPS without any credential
(ADR-019). Until 2026-12-02 Jenkins used a zone01 login (`gitea-login`); it was removed when the source moved to GitHub.

In a pipeline they are used only through `withCredentials` / `credentials()`, so Jenkins masks them in the logs.

`secrets/` is `700` (only you); the files in it are `644` so the container's `jenkins` user (uid 1000) can read
them. The application's `.env` must also be readable by uid 1000: it is when your own uid is 1000 (usual on a
single-user Linux machine); otherwise run `chmod 644 .env`.

## Security notes

- The controller has **0 executors**: builds only run on the agents.
- Agent → controller access control is on; CSRF protection is on (Jenkins default).
- `agent-backend` mounts the host's Docker socket. That is root-equivalent on this machine; it is needed for
  Testcontainers and the deployment, and accepted for a local school server (ADR-012). `agent-frontend` doesn't
  have it.
- The agents' SSH host keys are trusted on the first connection (private Docker network) and then checked on every
  connection. The keys live in the volumes `agent_backend_ssh` / `agent_frontend_ssh`, so recreating the containers
  keeps them. If an agent stays offline with "The SSH key for this host is not currently trusted" (e.g. its volume
  was deleted), check that it's your own container and click **Trust SSH Host Key** on the agent's page.
