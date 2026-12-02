#!/usr/bin/env bash
# safe-zone — set up and configure SonarQube (ADR-018). Safe to run again: it only adds what is missing.
#
# 1. Creates, only when they don't exist yet (never overwrites, never prints a secret):
#      sonarqube/.env                     from .env.example (stops on the first run: set the admin user names)
#      sonarqube/secrets/db_password      PostgreSQL password
#      sonarqube/secrets/*_password       built-in admin, the 2 team admins, the demo viewer, jenkins-ci
# 2. Starts the stack (docker compose up -d --wait).
# 3. Configures SonarQube through its Web API:
#      built-in admin password changed from admin/admin · sign-in required · new projects private ·
#      signed-in users can't analyse or create projects · team admins + demo viewer ·
#      projects safe-zone-backend / safe-zone-frontend · one analysis token per project
#      (sonarqube/secrets/token_<project>) · quality gate "safe-zone" (default) · technical user jenkins-ci for
#      the per-branch projects (sonarqube/secrets/token_jenkins_ci).
#
# Usage: ./sonarqube/setup.sh   (from any directory)
set -euo pipefail

cd "$(dirname "$0")"
umask 077
mkdir -p secrets

SONAR_URL=http://localhost:9000
PROJECTS=(safe-zone-backend safe-zone-frontend)

# --- 1. settings and secrets --------------------------------------------------
if [ ! -e .env ]; then
  cp .env.example .env
  echo "created sonarqube/.env: set SONAR_ADMIN1_ID and SONAR_ADMIN2_ID (one per team member), then run again" >&2
  exit 1
fi
# shellcheck disable=SC1091
. ./.env
for id in "${SONAR_ADMIN1_ID:-}" "${SONAR_ADMIN2_ID:-}"; do
  case "$id" in
    '' | admin | admin1 | admin2 | viewer)
      echo "set SONAR_ADMIN1_ID and SONAR_ADMIN2_ID in sonarqube/.env (not admin/admin1/admin2/viewer)" >&2
      exit 1 ;;
  esac
done

if [ ! -s secrets/db_password ]; then
  openssl rand -hex 24 | tr -d '\n' > secrets/db_password
  echo "created secrets/db_password"
fi
# SonarQube's password policy: >= 12 characters with upper case, lower case, a digit and a special character.
# 18 random bytes in base64 (24 characters) + "Aa1#" always meets it.
for name in admin_password admin1_password admin2_password viewer_password jenkins_ci_password; do
  if [ ! -s "secrets/$name" ]; then
    printf '%sAa1#' "$(openssl rand -base64 18 | tr -d '\n')" > "secrets/$name"
    echo "created secrets/$name"
  fi
done

max_map_count=$(sysctl -n vm.max_map_count 2>/dev/null || echo 0)
if [ "$max_map_count" -lt 524288 ]; then
  echo "warning: vm.max_map_count is $max_map_count; SonarQube needs >= 524288:" >&2
  echo "  sudo sysctl -w vm.max_map_count=524288   (add it to /etc/sysctl.conf to keep it)" >&2
fi

# --- 2. start -----------------------------------------------------------------
echo "starting SonarQube (the first start takes about a minute)..."
docker compose -f docker-compose.yml up -d --wait

# --- 3. configure through the Web API -------------------------------------------
# api <user> <password-file> <curl arguments...>
# The login is passed to curl on stdin (-K -), so no password appears in the process list.
api() {
  local user=$1 pwfile=$2
  shift 2
  printf 'user = "%s:%s"\n' "$user" "$(cat "$pwfile")" | curl -sS -f -K - "$@"
}
admin_api() { api admin secrets/admin_password "$@"; }

valid_login() { # valid_login <user> <password-file>
  api "$1" "$2" "$SONAR_URL/api/authentication/validate" | grep -q '"valid":true'
}

# Built-in admin: change the default password admin/admin (only on the first run)
printf 'admin' > secrets/.default_admin_password
if valid_login admin secrets/.default_admin_password; then
  api admin secrets/.default_admin_password -X POST "$SONAR_URL/api/users/change_password" \
    --data-urlencode login=admin --data-urlencode previousPassword=admin \
    --data-urlencode password@secrets/admin_password
  echo "built-in admin: default password replaced"
fi
rm -f secrets/.default_admin_password
if ! valid_login admin secrets/admin_password; then
  echo "error: the built-in admin password is neither admin nor secrets/admin_password" >&2
  exit 1
fi

# Sign-in required for everything (anonymous users see only the login page)
admin_api -X POST "$SONAR_URL/api/settings/set" -d key=sonar.forceAuthentication -d value=true
# New projects are private: only users with the Browse permission see them
admin_api -X POST "$SONAR_URL/api/projects/update_default_visibility" -d projectVisibility=private
# By default every signed-in user may run analyses and create projects: only admins and project tokens may
for perm in scan provisioning; do
  admin_api -X POST "$SONAR_URL/api/permissions/remove_group" -d groupName=sonar-users -d "permission=$perm"
done
# Default template (applied to every new project): signed-in users only read (browse + see source). Changing an
# issue's status or marking a security hotspot safe changes the analysis result, so only admins may do that.
for perm in issueadmin securityhotspotadmin; do
  admin_api -X POST "$SONAR_URL/api/permissions/remove_group_from_template" -d "templateName=Default template" \
    -d groupName=sonar-users -d "permission=$perm"
  admin_api -X POST "$SONAR_URL/api/permissions/add_group_to_template" -d "templateName=Default template" \
    -d groupName=sonar-administrators -d "permission=$perm"
done
# Whoever creates a project administers it. Only admins and the jenkins-ci user may create projects, so this lets
# jenkins-ci delete the per-branch projects it creates (ADR-020).
admin_api -X POST "$SONAR_URL/api/permissions/add_project_creator_to_template" -d "templateName=Default template" \
  -d permission=admin
echo "security settings applied"

# --- Quality gate "safe-zone" (ADR-020, Q4), the default for every project -------------------------------------
# All code: no reliability issue (bug), no security issue (vulnerability), every security hotspot reviewed.
# New code: the built-in "Sonar way" conditions.
GATE=safe-zone
GATE_CONDITIONS=(
  "software_quality_reliability_issues GT 0"
  "software_quality_security_issues GT 0"
  "security_hotspots_reviewed LT 100"
  "new_violations GT 0"
  "new_coverage LT 80"
  "new_duplicated_lines_density GT 3"
  "new_security_hotspots_reviewed LT 100"
)
if ! admin_api "$SONAR_URL/api/qualitygates/show?name=$GATE" > /dev/null 2>&1; then
  admin_api -X POST "$SONAR_URL/api/qualitygates/create" -d "name=$GATE" > /dev/null
  echo "quality gate $GATE created"
fi
existing_metrics=$(admin_api "$SONAR_URL/api/qualitygates/show?name=$GATE" \
  | python3 -c "import json,sys; print(' '.join(c['metric'] for c in json.load(sys.stdin)['conditions']))")
for condition in "${GATE_CONDITIONS[@]}"; do
  read -r metric op error <<< "$condition"
  case " $existing_metrics " in
    *" $metric "*) ;;
    *)
      admin_api -X POST "$SONAR_URL/api/qualitygates/create_condition" -d "gateName=$GATE" \
        -d "metric=$metric" -d "op=$op" -d "error=$error" > /dev/null
      echo "quality gate $GATE: condition $metric $op $error added" ;;
  esac
done
admin_api -X POST "$SONAR_URL/api/qualitygates/set_as_default" -d "name=$GATE"

json_field() { # json_field <python expression on d> : reads JSON on stdin
  python3 -c "import json,sys; d=json.load(sys.stdin); print($1)"
}

# Users: the two team admins (group sonar-administrators) and the demo viewer (only sonar-users)
admins_group_id=$(admin_api "$SONAR_URL/api/v2/authorizations/groups?q=sonar-administrators" \
  | json_field "next(g['id'] for g in d['groups'] if g['name']=='sonar-administrators')")

ensure_user() { # ensure_user <login> <password-file> <admin: yes|no>
  local login=$1 pwfile=$2 is_admin=$3 user_id body
  user_id=$(admin_api "$SONAR_URL/api/v2/users-management/users?q=$login" \
    | json_field "next((u['id'] for u in d['users'] if u['login']=='$login'), '')")
  if [ -z "$user_id" ]; then
    body=$(mktemp -p secrets)
    printf '{"login":"%s","name":"%s","password":"%s","local":true}' "$login" "$login" "$(cat "$pwfile")" > "$body"
    user_id=$(admin_api -X POST "$SONAR_URL/api/v2/users-management/users" \
      -H 'Content-Type: application/json' --data-binary "@$body" | json_field "d['id']")
    rm -f "$body"
    echo "user $login created"
  fi
  if [ "$is_admin" = yes ]; then
    local member
    member=$(admin_api "$SONAR_URL/api/v2/authorizations/group-memberships?userId=$user_id&groupId=$admins_group_id" \
      | json_field "len(d['groupMemberships'])")
    if [ "$member" = 0 ]; then
      admin_api -X POST "$SONAR_URL/api/v2/authorizations/group-memberships" -H 'Content-Type: application/json' \
        -d "{\"userId\":\"$user_id\",\"groupId\":\"$admins_group_id\"}" > /dev/null
      echo "user $login added to sonar-administrators"
    fi
  fi
}
ensure_user "$SONAR_ADMIN1_ID" secrets/admin1_password yes
ensure_user "$SONAR_ADMIN2_ID" secrets/admin2_password yes
ensure_user viewer secrets/viewer_password no

# Technical user for Jenkins' branch analyses (ADR-020): may analyse and create projects, nothing else. It
# administers only the per-branch projects it creates (template rule above), so it can delete them again.
# Its password is never used to sign in; Jenkins uses its token (secrets/token_jenkins_ci).
ensure_user jenkins-ci secrets/jenkins_ci_password no
for perm in scan provisioning; do
  admin_api -X POST "$SONAR_URL/api/permissions/add_user" -d login=jenkins-ci -d "permission=$perm"
done
if [ ! -s secrets/token_jenkins_ci ]; then
  admin_api -X POST "$SONAR_URL/api/user_tokens/revoke" -d login=jenkins-ci -d name=ci-branches > /dev/null || true
  token_tmp=$(mktemp -p secrets)
  admin_api -X POST "$SONAR_URL/api/user_tokens/generate" -d login=jenkins-ci -d name=ci-branches -d type=USER_TOKEN \
    | python3 -c "import json,sys; sys.stdout.write(json.load(sys.stdin)['token'])" > "$token_tmp"
  mv "$token_tmp" secrets/token_jenkins_ci
  echo "created secrets/token_jenkins_ci (jenkins-ci: branch analyses)"
fi

# Projects (private, main branch "main") and one analysis token per project
for project in "${PROJECTS[@]}"; do
  exists=$(admin_api "$SONAR_URL/api/projects/search?projects=$project" | json_field "d['paging']['total']")
  if [ "$exists" = 0 ]; then
    admin_api -X POST "$SONAR_URL/api/projects/create" -d "project=$project" -d "name=$project" \
      -d mainBranch=main -d visibility=private > /dev/null
    echo "project $project created"
  fi
  # Analysis on this project: only the administrators group (signed-in users lost the global "scan" above).
  # A project analysis token can't do more than its owner, so the token below needs this too.
  admin_api -X POST "$SONAR_URL/api/permissions/add_group" -d groupName=sonar-administrators \
    -d permission=scan -d "projectKey=$project"
  # Same read-only rule as the default template, also for projects created before it was changed
  for perm in issueadmin securityhotspotadmin; do
    admin_api -X POST "$SONAR_URL/api/permissions/remove_group" -d groupName=sonar-users \
      -d "permission=$perm" -d "projectKey=$project"
    admin_api -X POST "$SONAR_URL/api/permissions/add_group" -d groupName=sonar-administrators \
      -d "permission=$perm" -d "projectKey=$project"
  done

  token_file="secrets/token_$project"
  token_name="ci-$project"
  if [ ! -s "$token_file" ]; then
    # The value is shown only once: if the file was lost, revoke the old token and create a new one
    admin_api -X POST "$SONAR_URL/api/user_tokens/revoke" -d "name=$token_name" > /dev/null || true
    token_tmp=$(mktemp -p secrets)
    admin_api -X POST "$SONAR_URL/api/user_tokens/generate" -d "name=$token_name" \
      -d type=PROJECT_ANALYSIS_TOKEN -d "projectKey=$project" \
      | python3 -c "import json,sys; sys.stdout.write(json.load(sys.stdin)['token'])" > "$token_tmp"
    mv "$token_tmp" "$token_file"   # only a complete token becomes the file
    echo "created $token_file (analysis token for $project only)"
  fi
done

cat <<EOF

SonarQube is ready: $SONAR_URL (this machine only)
  Team admins: $SONAR_ADMIN1_ID, $SONAR_ADMIN2_ID   passwords: sonarqube/secrets/admin1_password, admin2_password
  Demo viewer: viewer                    password: sonarqube/secrets/viewer_password
  Projects:    ${PROJECTS[*]}
  Gate:        safe-zone (default for every project)
  Tokens:      sonarqube/secrets/token_<project> (main), token_jenkins_ci (branches) — Jenkins credentials
EOF
