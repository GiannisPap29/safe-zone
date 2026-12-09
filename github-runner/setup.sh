#!/usr/bin/env bash
# safe-zone — set up the GitHub Actions self-hosted runner (ADR-019). Safe to run again: it only adds what is missing.
#
# Needs: Jenkins running (http://localhost:8090), the GitHub CLI signed in with admin rights on the repository
# (`gh auth login`), python3. Never prints a secret.
#
# 1. github-runner/.env from .env.example (repository and runner name, not secret)
# 2. github-runner/secrets/jenkins_api_token  "github-actions:<token>": a Jenkins API token of the technical account
#    github-actions (Read + Build only), created with its password from jenkins/secrets/github_actions_password
# 3. github-runner/secrets/registration_token  one-time GitHub token (1 hour) to register the runner, only when the
#    runner isn't registered yet
# 4. Repository setting: workflows from forks of outside contributors always wait for approval (a self-hosted runner
#    must never run a stranger's code; the workflow itself also runs only on push, never on pull_request)
# 5. Starts the runner and waits until GitHub lists it as online
#
# Usage: ./github-runner/setup.sh   (from any directory)
set -euo pipefail

cd "$(dirname "$0")"
umask 077
mkdir -p secrets

JENKINS=http://localhost:8090

if [ ! -e .env ]; then
  cp .env.example .env
  echo "created github-runner/.env"
fi
# shellcheck disable=SC1091
. ./.env
: "${GITHUB_REPOSITORY_SLUG:?set GITHUB_REPOSITORY_SLUG in github-runner/.env}"
RUNNER_NAME=${RUNNER_NAME:-safe-zone-local}

gh auth status > /dev/null 2>&1 || { echo "error: run 'gh auth login' first" >&2; exit 1; }
curl -fs -o /dev/null "$JENKINS/login" || { echo "error: Jenkins is not running on $JENKINS" >&2; exit 1; }

# --- Jenkins API token of the technical account ---------------------------------
if [ ! -s secrets/jenkins_api_token ]; then
  password_file=../jenkins/secrets/github_actions_password
  [ -s "$password_file" ] || { echo "error: $password_file is missing: run jenkins/setup.sh and restart Jenkins" >&2; exit 1; }
  cookies=$(mktemp -p secrets)
  # The login goes to curl on stdin (-K -): no password in the process list
  jenkins() { printf 'user = "github-actions:%s"\n' "$(cat "$password_file")" | curl -sSf -K - -b "$cookies" -c "$cookies" "$@"; }
  crumb=$(jenkins "$JENKINS/crumbIssuer/api/json" \
    | python3 -c "import json,sys; d=json.load(sys.stdin); print(d['crumbRequestField'] + ':' + d['crumb'])")
  token_tmp=$(mktemp -p secrets)
  jenkins -H "$crumb" -X POST \
    "$JENKINS/user/github-actions/descriptorByName/jenkins.security.ApiTokenProperty/generateNewToken" \
    --data-urlencode newTokenName=github-runner \
    | python3 -c "import json,sys; sys.stdout.write('github-actions:' + json.load(sys.stdin)['data']['tokenValue'])" \
    > "$token_tmp"
  mv "$token_tmp" secrets/jenkins_api_token
  rm -f "$cookies"
  echo "created secrets/jenkins_api_token (Jenkins account github-actions)"
fi

# --- Registration (only once) ----------------------------------------------------
registered=$(gh api "repos/$GITHUB_REPOSITORY_SLUG/actions/runners" \
  --jq "[.runners[] | select(.name == \"$RUNNER_NAME\")] | length")
state_volume=safe-zone-github-runner_runner_state
if [ "$registered" = 0 ] || ! docker volume inspect "$state_volume" > /dev/null 2>&1; then
  gh api -X POST "repos/$GITHUB_REPOSITORY_SLUG/actions/runners/registration-token" --jq .token \
    | tr -d '\n' > secrets/registration_token
  echo "created secrets/registration_token (one-time, valid 1 hour)"
elif [ ! -e secrets/registration_token ]; then
  printf 'unused' > secrets/registration_token   # compose needs the file; the saved registration is used
fi

# --- Repository safety setting -----------------------------------------------------
gh api -X PUT "repos/$GITHUB_REPOSITORY_SLUG/actions/permissions/fork-pr-contributor-approval" \
  -f approval_policy=all_external_contributors
echo "GitHub: workflows from outside contributors' forks always need approval"

# --- Start and wait until GitHub sees the runner ----------------------------------
docker compose -f docker-compose.yml up -d
for _ in $(seq 1 30); do
  status=$(gh api "repos/$GITHUB_REPOSITORY_SLUG/actions/runners" \
    --jq ".runners[] | select(.name == \"$RUNNER_NAME\") | .status" 2>/dev/null || true)
  [ "$status" = online ] && break
  sleep 2
done
if [ "$status" != online ]; then
  echo "error: the runner is not online on GitHub; see: docker logs safe-zone-github-runner" >&2
  exit 1
fi

cat <<EOF

GitHub Actions runner "$RUNNER_NAME" is online for $GITHUB_REPOSITORY_SLUG (labels: self-hosted, linux, x64, safe-zone)
  GitHub:  https://github.com/$GITHUB_REPOSITORY_SLUG/settings/actions/runners
  Logs:    docker logs -f safe-zone-github-runner
EOF
