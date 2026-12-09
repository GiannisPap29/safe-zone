#!/usr/bin/env bash
# safe-zone — start the GitHub Actions runner (runs inside the container, see docker-compose.yml).
# First start: register with the one-time token and keep the registration in the volume. Later starts: reuse it.
set -euo pipefail

cd /home/runner
STATE=/home/runner/state
FILES=(.runner .credentials .credentials_rsaparams)

# A new Docker volume belongs to root, and the secret files are bind-mounted with the host's owner (uid 1000, mode 600)
# while this image's user "runner" is uid 1001. The image gives "runner" passwordless sudo: use it for exactly this.
sudo chown runner:runner "$STATE"
# The Jenkins token for the workflow (.github/workflows/jenkins.yml), readable only by "runner"
sudo install -o runner -g runner -m 600 /run/secrets/jenkins_api_token /home/runner/.jenkins_api_token

if [ -f "$STATE/.runner" ]; then
  for f in "${FILES[@]}"; do cp -a "$STATE/$f" .; done
  echo "runner: using the saved registration"
else
  echo "runner: registering with https://github.com/$GITHUB_REPOSITORY_SLUG as $RUNNER_NAME"
  token=$(sudo cat /run/secrets/registration_token)   # stops here (set -e) if the file can't be read
  ./config.sh --unattended --replace \
    --url "https://github.com/$GITHUB_REPOSITORY_SLUG" \
    --token "$token" \
    --name "$RUNNER_NAME" --labels safe-zone --work _work
  for f in "${FILES[@]}"; do cp -a "$f" "$STATE/"; done
fi

exec ./run.sh
