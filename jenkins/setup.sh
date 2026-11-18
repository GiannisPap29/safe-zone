#!/usr/bin/env bash
# mr-jenk — one-time setup for the Jenkins stack (ADR-012).
#
# Creates, only when they don't exist yet (never overwrites, never prints a secret):
#   jenkins/.env                      from .env.example, with DOCKER_GID and JENKINS_AGENT_SSH_PUBKEY filled in
#   jenkins/secrets/*_password        random passwords for the 2 admins and the developer / viewer demo accounts
#   jenkins/secrets/agent_ssh_key     SSH key pair: controller -> agents
#   jenkins/secrets/gitea_password    placeholder: replace with the zone01 password of GITEA_USERNAME
#   jenkins/secrets/discord_webhook   placeholder: replace with the Discord #buy01-ci webhook URL
#
# Usage: ./jenkins/setup.sh   (from any directory)
set -euo pipefail

cd "$(dirname "$0")"
umask 077
mkdir -p secrets

# --- random passwords ---------------------------------------------------------
for name in admin1_password admin2_password developer_password viewer_password; do
  if [ ! -s "secrets/$name" ]; then
    openssl rand -base64 24 | tr -d '\n' > "secrets/$name"
    echo "created secrets/$name"
  fi
done

# --- placeholders the team replaces by hand -----------------------------------
for name in gitea_password discord_webhook; do
  if [ ! -e "secrets/$name" ]; then
    printf 'change-me' > "secrets/$name"
    echo "created secrets/$name (placeholder: replace it)"
  fi
done

# --- SSH key pair for the agents ----------------------------------------------
if [ ! -s secrets/agent_ssh_key ]; then
  ssh-keygen -q -t ed25519 -N '' -C 'buy01-jenkins-agents' -f secrets/agent_ssh_key
  echo "created secrets/agent_ssh_key (+ .pub)"
fi

# --- jenkins/.env ---------------------------------------------------------------
if [ ! -e .env ]; then
  cp .env.example .env
  echo "created .env from .env.example"
fi

set_var() {  # set_var NAME VALUE: replace "NAME=..." in .env
  local name="$1" value="$2"
  if grep -q "^${name}=" .env; then
    sed -i "s|^${name}=.*|${name}=${value}|" .env
  else
    printf '%s=%s\n' "$name" "$value" >> .env
  fi
}

docker_gid="$(getent group docker | cut -d: -f3 || true)"
if [ -n "$docker_gid" ]; then
  set_var DOCKER_GID "$docker_gid"
else
  echo "warning: no 'docker' group found; set DOCKER_GID in jenkins/.env by hand" >&2
fi
set_var JENKINS_AGENT_SSH_PUBKEY "$(cat secrets/agent_ssh_key.pub)"

# --- permissions --------------------------------------------------------------
# The folder is private to you (700); the files are readable (644) so the container's jenkins user (uid 1000)
# can read the mounted secrets even when your own uid isn't 1000.
chmod 700 secrets
chmod 644 secrets/*

# --- the application's .env (deploy credential buy01-env) ----------------------
if [ ! -e ../.env ]; then
  echo "warning: ../.env is missing; create it from ../.env.example (see README) before starting Jenkins" >&2
fi

cat <<'EOF'

Next steps:
  1. Edit jenkins/.env: JENKINS_ADMIN1_ID, JENKINS_ADMIN2_ID, GITEA_USERNAME.
  2. Put the zone01 password of GITEA_USERNAME in jenkins/secrets/gitea_password
     and the Discord webhook URL in jenkins/secrets/discord_webhook.
  3. docker compose -f jenkins/docker-compose.yml up -d --build
  4. Open http://localhost:8090 and sign in; passwords are in jenkins/secrets/*_password.
EOF
