# github-runner/ — GitHub Actions self-hosted runner (safe-zone, ADR-019)

On every push to https://github.com/GiannisPap29/safe-zone, the workflow
[`.github/workflows/jenkins.yml`](../.github/workflows/jenkins.yml) runs on this runner (on our machine). It asks
Jenkins to scan the repository, waits for Jenkins' build of exactly the pushed commit (tests, SonarQube analysis with
the quality gate, and on `main` the deployment) and passes or fails with it. GitHub shows the result as the check
**`jenkins`** on the commit and its pull request; branch protection requires it before a merge.

```
git push → GitHub → workflow "CI" on the self-hosted runner → POST Jenkins scan → Jenkins build of that commit
                                                            ← result (stages) ← SUCCESS / FAILURE → check "jenkins"
```

Jenkins is still the only place that builds, analyses and deploys; the 2-minute branch scan stays as the fallback.

| File | What it is |
|---|---|
| `docker-compose.yml` | Compose project `safe-zone-github-runner`: the official image `ghcr.io/actions/actions-runner:2.338.2`, no published port, joins Jenkins' network `buy01-jenkins_default` (Jenkins at `http://buy01-jenkins:8080`), no Docker socket |
| `entrypoint.sh` | registers the runner once (labels `self-hosted, linux, x64, safe-zone`), keeps the registration in the volume `runner_state`, then starts it |
| `setup.sh` | creates the secrets, applies the repository safety setting, starts the runner, waits until GitHub shows it online. Safe to run again |
| `.env.example` | template for the git-ignored `github-runner/.env`: repository and runner name (not secret) |
| `secrets/` | git-ignored, mode 600 (below) |

## Start

Order: SonarQube → Jenkins → runner. You need the GitHub CLI signed in with admin rights on the repository
(`gh auth login`), and Jenkins' `github_actions_password` (created by `jenkins/setup.sh`).

```bash
./github-runner/setup.sh
docker logs -f safe-zone-github-runner          # "Listening for Jobs"
docker compose -f github-runner/docker-compose.yml down     # stop (keeps the registration)
docker compose -f github-runner/docker-compose.yml up -d    # start again
```

GitHub: *Settings → Actions → Runners* shows `safe-zone-local` (Idle / Active / Offline). While it is offline, pushed
commits wait with a pending check (Jenkins still builds them through its 2-minute scan).

## Secrets (`github-runner/secrets/`, git-ignored)

| File | What | Where it goes |
|---|---|---|
| `jenkins_api_token` | `github-actions:<API token>` of the Jenkins technical account `github-actions` (Overall/Read, Job/Read, Job/Build — no cancel, no configuration, no credentials) | copied by `entrypoint.sh` to `/home/runner/.jenkins_api_token` (mode 600, user `runner`); never sent to GitHub |
| `registration_token` | one-time GitHub registration token (valid 1 hour), only used for the first registration | — |

`setup.sh` creates the Jenkins token through Jenkins' API with the account's password (sent to `curl` on stdin) and
the registration token with `gh api`; it prints neither.

## Security: a self-hosted runner on a public repository

GitHub warns that a self-hosted runner on a public repository could run a stranger's code (a pull request from a
fork). This setup prevents that:

| Measure | Where |
|---|---|
| The workflow runs only on `push`; strangers can't push to the repository and forks never trigger it. No `pull_request` trigger | `.github/workflows/jenkins.yml` |
| The job checks out nothing and runs no code from the repository: it only calls Jenkins' API | same |
| The job's `GITHUB_TOKEN` is read-only (`permissions: contents: read`; the repository default is read too) | same |
| Workflows from forks of **all** outside contributors need approval (was: first-time contributors only) | set by `setup.sh` (`fork-pr-contributor-approval`) |
| The container has no Docker socket and no published port, and reaches only Jenkins' network | `docker-compose.yml` |
| The Jenkins token can only read and start builds | `jenkins/controller/casc.yaml` (account `github-actions`) |

Known and accepted: the official image gives the `runner` user passwordless `sudo` inside the container;
`entrypoint.sh` uses it to read the secret files (they keep the host's owner, uid 1000, while `runner` is uid 1001)
and to own the new volume.
