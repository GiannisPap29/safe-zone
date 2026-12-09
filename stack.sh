#!/usr/bin/env bash
# buy-01 — one entry point for every Docker stack of the project, in the order they depend on each other:
#
#   1. sonarqube/      safe-zone-sonarqube      http://localhost:9000  code analysis (the Jenkins agents join its network
#                                                                      and Jenkins reads its tokens)
#   2. jenkins/        buy01-jenkins            http://localhost:8090  CI/CD (the runner joins its network)
#   3. github-runner/  safe-zone-github-runner  (no port)              GitHub Actions -> Jenkins, check "jenkins"
#   4. the app         buy01-production         https://localhost      deployed by Jenkins from main (docker-compose.yml)
#
# Each folder keeps its own Compose project, secrets and volumes; this script only runs them in the right order.
# The app is not started from here on a fresh machine: Jenkins builds main within ~2 minutes of starting and deploys
# it (stages Docker images -> Deploy -> Smoke test -> Promote). Afterwards start/stop restart its containers.
#
# Usage: ./stack.sh setup    first time after a clone (safe to run again): checks, runs the three setup scripts,
#                            starts everything
#        ./stack.sh start    starts what was set up before (e.g. after a reboot)
#        ./stack.sh stop     stops every container; keeps containers, volumes and data
#        ./stack.sh status   containers, health and URLs
# Secrets: never printed. They are the git-ignored files .env, */.env and */secrets/.
set -euo pipefail

cd "$(dirname "$0")"

APP_PROJECT=buy01-production   # COMPOSE_PROJECT_NAME of Jenkins' Deploy stage (Jenkinsfile)

info() { printf '\n== %s\n' "$*"; }
fail() { printf 'error: %s\n' "$*" >&2; exit 1; }

# --- checks --------------------------------------------------------------------
check_tools() {
  local missing=() tool
  for tool in docker git openssl ssh-keygen curl python3 gh; do
    command -v "$tool" > /dev/null || missing+=("$tool")
  done
  [ ${#missing[@]} -eq 0 ] || fail "missing tools: ${missing[*]}"
  docker compose version > /dev/null 2>&1 || fail "Docker Compose v2 is missing (docker compose version)"
  docker info > /dev/null 2>&1 || fail "cannot reach Docker: is it running, and are you in the docker group?"
  gh auth status > /dev/null 2>&1 || fail "the GitHub CLI is not signed in: gh auth login (admin rights on the repository)"
}

# The application's .env: Jenkins hands it to the deployment (credential buy01-env), so it must be filled in
# before Jenkins starts. Only checks that each value is set; never prints one.
check_app_env() {
  [ -e .env ] || fail ".env is missing: cp .env.example .env and fill it in (README: Set up from a fresh clone, step 2)"
  local name value bad=()
  for name in JWT_SECRET MONGO_ROOT_USERNAME MONGO_ROOT_PASSWORD R2_ENDPOINT R2_ACCESS_KEY_ID R2_SECRET_ACCESS_KEY R2_BUCKET; do
    value=$(grep -E "^${name}=" .env | tail -n 1 | cut -d= -f2-)
    case "$value" in '' | change-me*) bad+=("$name") ;; esac
  done
  [ ${#bad[@]} -eq 0 ] || fail "set these in .env (empty or still change-me): ${bad[*]}"
}

check_port_free() { # check_port_free <port> <what>: only when nothing of ours is on it yet
  if ss -Hltn "sport = :$1" 2> /dev/null | grep -q .; then
    fail "port $1 ($2) is already in use by another program"
  fi
}

# --- stacks ----------------------------------------------------------------------
sonarqube_up() { info "1/4 SonarQube"; docker compose -f sonarqube/docker-compose.yml up -d --wait; }
jenkins_up() {
  info "2/4 Jenkins"
  # --build: casc.yaml and plugins.txt are baked into the controller image (cached when unchanged)
  docker compose -f jenkins/docker-compose.yml up -d --build --wait
}
runner_up() { info "3/4 GitHub Actions runner"; docker compose -f github-runner/docker-compose.yml up -d; }

app_containers() { docker ps -aq --filter "label=com.docker.compose.project=$APP_PROJECT"; }
app_start() {
  info "4/4 App ($APP_PROJECT)"
  local ids
  ids=$(app_containers)
  if [ -z "$ids" ]; then
    echo "not deployed yet: Jenkins deploys it from main (job buy01 » main, within ~2 minutes of starting)"
    return
  fi
  # shellcheck disable=SC2086
  docker start $ids > /dev/null
  echo "started $(wc -w <<< "$ids") containers (deployed build: tag $(app_tag))"
}
app_tag() {
  docker ps -a --filter "label=com.docker.compose.project=$APP_PROJECT" --filter "label=com.docker.compose.service=gateway" \
    --format '{{.Image}}' | cut -d: -f2
}

cmd_setup() {
  check_tools
  check_app_env
  if ! docker ps -q --filter "label=com.docker.compose.project=$APP_PROJECT" | grep -q .; then
    check_port_free 443 "the app"
  fi
  docker ps -q --filter label=com.docker.compose.project=safe-zone-sonarqube | grep -q . || check_port_free 9000 SonarQube
  docker ps -q --filter label=com.docker.compose.project=buy01-jenkins | grep -q . || check_port_free 8090 Jenkins

  # The files the team fills in by hand are created first, so a fresh clone stops only once and lists them all.
  # jenkins/setup.sh only creates files (jenkins/.env, jenkins/secrets/), it starts nothing.
  info "Settings and secrets (created when missing, never overwritten)"
  ./jenkins/setup.sh > /dev/null   # its "next steps" are done by this script
  [ -e sonarqube/.env ] || { cp sonarqube/.env.example sonarqube/.env; echo "created sonarqube/.env"; }
  local file name id todo=()
  for file in sonarqube/.env:SONAR_ADMIN1_ID sonarqube/.env:SONAR_ADMIN2_ID \
              jenkins/.env:JENKINS_ADMIN1_ID jenkins/.env:JENKINS_ADMIN2_ID; do
    name=${file#*:}
    # (not sourced: jenkins/.env holds an SSH public key with spaces)
    id=$(grep -E "^${name}=" "${file%%:*}" | tail -n 1 | cut -d= -f2-)
    case "$id" in '' | admin | admin1 | admin2 | viewer | developer) todo+=("  ${file%%:*}: $name") ;; esac
  done
  if [ ${#todo[@]} -gt 0 ]; then
    printf 'set one user name per team member (not admin/admin1/admin2/viewer/developer), then run ./stack.sh setup again:\n' >&2
    printf '%s\n' "${todo[@]}" >&2
    exit 1
  fi
  if grep -qx 'change-me' jenkins/secrets/discord_webhook; then
    echo "warning: jenkins/secrets/discord_webhook is still a placeholder: builds work, Discord messages fail" >&2
  fi

  info "1/4 SonarQube: setup (secrets, start, configuration through the Web API)"
  ./sonarqube/setup.sh

  jenkins_up   # the first build of the images takes a few minutes

  info "3/4 GitHub Actions runner: setup (Jenkins token, registration, start)"
  ./github-runner/setup.sh

  app_start
  cmd_status
}

cmd_start() {
  [ -s sonarqube/secrets/token_jenkins_ci ] && [ -s jenkins/secrets/agent_ssh_key ] \
    && [ -s github-runner/secrets/jenkins_api_token ] || fail "not set up yet: run ./stack.sh setup"
  sonarqube_up
  jenkins_up
  runner_up
  app_start
  cmd_status
}

cmd_stop() {
  # Reverse order. "stop", not "down": the containers stay, so start brings back the same deployed app build.
  info "Stopping (containers, volumes and data are kept)"
  local ids
  ids=$(docker ps -q --filter "label=com.docker.compose.project=$APP_PROJECT")
  # shellcheck disable=SC2086
  [ -z "$ids" ] || docker stop $ids > /dev/null
  echo "app: stopped"
  docker compose -f github-runner/docker-compose.yml stop
  docker compose -f jenkins/docker-compose.yml stop
  docker compose -f sonarqube/docker-compose.yml stop
}

cmd_status() {
  info "Containers"
  local project
  for project in safe-zone-sonarqube buy01-jenkins safe-zone-github-runner "$APP_PROJECT"; do
    printf '%s\n' "-- $project"
    docker ps -a --filter "label=com.docker.compose.project=$project" --format '   {{.Names}}\t{{.Status}}' \
      | sort | grep . || echo "   (no containers)"
  done
  cat <<'EOF'

URLs (this machine only, except the app on port 443)
  App        https://localhost          self-signed certificate; API under /api
  SonarQube  http://localhost:9000      users: sonarqube/.env, passwords: sonarqube/secrets/
  Jenkins    http://localhost:8090      users: jenkins/.env, passwords: jenkins/secrets/
  Runner     GitHub → Settings → Actions → Runners (safe-zone-local)
EOF
}

case "${1:-}" in
  setup) cmd_setup ;;
  start) cmd_start ;;
  stop) cmd_stop ;;
  status) cmd_status ;;
  *)
    sed -n '2,19p' "$0" | sed 's/^# \{0,1\}//'
    exit 1 ;;
esac
