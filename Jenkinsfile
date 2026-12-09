// mr-jenk — CI/CD pipeline for buy-01 (docs/MR-JENK.md, ADR-012 … ADR-017); safe-zone code analysis
// (docs/SAFE-ZONE.md, ADR-018 … ADR-020).
//
// Multibranch job "buy01" (jenkins/controller/casc.yaml): every branch runs this file.
//   every branch : build + unit tests (backend ∥ frontend) -> integration tests
//                  -> SonarQube analysis (backend ∥ frontend); a failed quality gate fails the build
//   main only    : Docker images :<build> -> deploy -> smoke test -> promote to :stable
//                  a failed deploy or smoke test redeploys the last :stable images (rollback, ADR-015)
//   always       : Discord message to #buy01-ci with the result (ADR-014)
//   nightly      : main is built again at 02:00 (Athens time) by a timer: tests + SonarQube analysis with the current
//                  rules and gate (continuous monitoring, R-SQ-06); no images, no deploy (nothing new to ship)
//
// Agents (jenkins/docker-compose.yml):
//   maven / docker / deploy -> agent-backend  (JDK 21, Docker CLI + the host's Docker engine)
//   node                    -> agent-frontend (Node.js 24.15.0)
// Both agents reach SonarQube at http://sonarqube:9000 (Docker network safe-zone-sonarqube).
//
// Any failing command fails its stage; the stages after it are skipped and the build is marked FAILED.

pipeline {
    // No global agent: each stage picks the agent it needs (distributed build) and checks out the code there.
    agent none

    options {
        // Keep the last 30 builds with their logs and test reports
        buildDiscarder(logRotator(numToKeepStr: '30'))
        timestamps()
        timeout(time: 45, unit: 'MINUTES')
        // One build per branch at a time: deployments and Testcontainers must not overlap
        disableConcurrentBuilds()
        // When one parallel stage fails, stop the other one immediately
        parallelsAlwaysFailFast()
        // Each stage checks out the code itself, with retries (checkoutCode): one network hiccup must not fail a build
        skipDefaultCheckout()
    }

    // safe-zone continuous monitoring (R-SQ-06): a nightly build of main, so a new SonarQube rule or gate condition
    // shows up even on days without a push. Other branches get no timer (empty spec). The controller runs in UTC,
    // so the time zone is given. Takes effect after main has run this file once.
    triggers {
        cron(env.BRANCH_NAME == 'main' ? 'TZ=Europe/Athens\n0 2 * * *' : '')
    }

    environment {
        // Angular CLI: no analytics prompt, CI-friendly output
        NG_CLI_ANALYTICS = 'false'
        CI = 'true'
        // Docker Compose project of the deployed application (one environment)
        COMPOSE_PROJECT_NAME = 'buy01-production'
    }

    stages {
        stage('Build & unit tests') {
            parallel {
                stage('Backend') {
                    agent { label 'maven' }
                    steps {
                        checkoutCode()
                        // Commit, author and message for the notification
                        script { recordCommit() }
                        dir('ecommerce-platform') {
                            // Compile every module, run the unit tests (no Docker needed) and package the jars.
                            // Integration tests (*IntegrationTest) run in their own stage below.
                            sh "./mvnw -B -ntp clean package -Dtest='!*IntegrationTest' -Dsurefire.failIfNoSpecifiedTests=false"
                        }
                    }
                    post {
                        always { recordTests('ecommerce-platform/*/target/surefire-reports/TEST-*.xml') }
                        failure { markFailed() }
                    }
                }

                stage('Frontend') {
                    agent { label 'node' }
                    steps {
                        checkoutCode()
                        dir('frontend') {
                            sh 'node --version && npm --version'
                            sh 'npm ci --no-audit --no-fund'
                            // Vitest (ADR-017): JUnit XML for Jenkins + the normal console output; lcov coverage for
                            // SonarQube (coverage/frontend/lcov.info, read by the Frontend analysis stage)
                            sh 'npx ng test --watch=false --coverage --reporters=junit --reporters=default --output-file=test-results/junit.xml'
                            sh 'npx ng build'
                        }
                    }
                    post {
                        always { recordTests('frontend/test-results/junit.xml') }
                        failure { markFailed() }
                    }
                }
            }
        }

        stage('Integration tests') {
            // Testcontainers: MongoDB, Kafka and S3Mock containers on the host's Docker engine
            agent { label 'docker' }
            steps {
                checkoutCode()
                dir('ecommerce-platform') {
                    sh "./mvnw -B -ntp test -Dtest='*IntegrationTest' -Dsurefire.failIfNoSpecifiedTests=false"
                }
            }
            post {
                // Only the integration reports: the unit ones were published by the Backend stage
                always { recordTests('ecommerce-platform/*/target/surefire-reports/TEST-*IntegrationTest.xml') }
                failure { markFailed() }
            }
        }

        // ---------------- every branch: code quality (safe-zone) ----------------

        // SonarQube analysis on the agents that ran the tests: their workspaces still hold the compiled classes and the
        // coverage reports (JaCoCo from both backend test stages, lcov from the Frontend stage). Each scanner waits for
        // the quality gate "safe-zone" and fails its stage when it is red, so nothing is deployed (ADR-020).
        stage('Code analysis') {
            parallel {
                stage('Backend analysis') {
                    agent { label 'maven' }
                    steps {
                        checkoutCode()
                        dir('ecommerce-platform') {
                            sonarAnalysis('safe-zone-backend', './mvnw -B -ntp sonar:sonar')
                        }
                        script {
                            if (env.BRANCH_NAME == 'main') {
                                cleanupBranchProjects()
                            }
                        }
                    }
                    post {
                        failure { markFailed() }
                    }
                }

                stage('Frontend analysis') {
                    agent { label 'node' }
                    steps {
                        checkoutCode()
                        dir('frontend') {
                            // Official npm scanner; reads frontend/sonar-project.properties. It runs on the agent's
                            // JDK 21 instead of downloading a JRE from SonarQube (SonarSource advises turning JRE
                            // provisioning off for now); java isn't on the agent's PATH, so it's added from JAVA_HOME.
                            sonarAnalysis('safe-zone-frontend',
                                    'PATH="$JAVA_HOME/bin:$PATH" npx --yes @sonar/scan@5.1.0 -Dsonar.scanner.skipJreProvisioning=true')
                        }
                    }
                    post {
                        failure { markFailed() }
                    }
                }
            }
        }

        // ---------------- main only: deliver ----------------

        stage('Docker images') {
            when { beforeAgent true; branch 'main'; not { triggeredBy 'TimerTrigger' } }
            agent { label 'docker' }
            steps {
                checkoutCode()
                // The six images built from this repo, tagged with the build number (ADR-015)
                withEnv(["IMAGE_TAG=${env.BUILD_NUMBER}"]) {
                    compose('build')
                }
            }
            post {
                failure { markFailed() }
            }
        }

        stage('Deploy') {
            when { beforeAgent true; branch 'main'; not { triggeredBy 'TimerTrigger' } }
            agent { label 'deploy' }
            steps {
                checkoutCode()
                script {
                    def stable = stableBuild()
                    echo "Deploying build #${env.BUILD_NUMBER} to ${env.COMPOSE_PROJECT_NAME} (last stable: ${stable ? '#' + stable : 'none'})"
                }
                // Replaces the changed containers and waits until every health check passes
                withEnv(["IMAGE_TAG=${env.BUILD_NUMBER}"]) {
                    compose('up -d --wait --wait-timeout 300')
                }
            }
            post {
                failure { markFailed(); rollback() }
            }
        }

        stage('Smoke test') {
            when { beforeAgent true; branch 'main'; not { triggeredBy 'TimerTrigger' } }
            agent { label 'deploy' }
            steps {
                // Needs the Postman collection from the repo
                checkoutCode()
                // The gateway needs up to ~30 s after start-up to see the services in Eureka
                waitForApp(180)
                smokeTest()
            }
            post {
                always { recordTests('test-results/newman.xml') }
                failure { markFailed(); rollback() }
            }
        }

        stage('Promote') {
            when { beforeAgent true; branch 'main'; not { triggeredBy 'TimerTrigger' } }
            agent { label 'deploy' }
            steps {
                promote()
            }
            post {
                failure { markFailed() }
            }
        }
    }

    post {
        // Every build, whatever its result: one message to the team (ADR-014)
        always { notifyDiscord() }
    }
}

// ---------------- helpers ----------------

// Checks out this build's commit, up to 3 attempts 10 s apart (a DNS or network hiccup at zone01 once failed a build)
def checkoutCode() {
    retry(3) {
        try {
            checkout scm
        } catch (e) {
            echo "Checkout failed (${e.message}); retrying in 10 s"
            sleep(time: 10, unit: 'SECONDS')
            throw e
        }
    }
}

// The images built from this repo (docker-compose.yml: image: <name>:${IMAGE_TAG:-latest})
def appImages() {
    return 'buy01-discovery buy01-gateway buy01-user-service buy01-product-service buy01-media-service buy01-nginx'
}

// docker compose with the application's .env from the Jenkins credential "buy01-env" (masked, deleted afterwards)
def compose(String args) {
    withCredentials([file(credentialsId: 'buy01-env', variable: 'BUY01_ENV')]) {
        sh "docker compose --env-file \"\$BUY01_ENV\" ${args}"
    }
}

// Build number of the images tagged :stable, or '' when nothing was promoted yet.
// Read from the marker tag :stable-<build> (image IDs can't tell: rebuilding the same code gives the same image).
def stableBuild() {
    return sh(returnStdout: true, script: '''
        docker images buy01-gateway --format '{{.Tag}}' | sed -n 's/^stable-\\([0-9][0-9]*\\)$/\\1/p' | sort -n | tail -1
    ''').trim()
}

// Waits until the gateway routes to all three services through nginx (https://localhost). A container can be healthy
// ~30 s before the gateway sees it in Eureka (503 until then): main #10 failed its smoke test that way when only
// product-service was checked. "Ready" = the answer comes from the service itself:
//   product-service  GET  /api/products                      -> 200
//   media-service    GET  /api/media/images?productId=…      -> 200
//   user-service     POST /api/auth/login with {} (invalid)  -> 400 (checked last: the login route is rate-limited)
// Runs in a throw-away container on the host network: the agent itself can't reach the host's localhost.
def waitForApp(int seconds) {
    sh """
        docker run --rm --network host -e NODE_TLS_REJECT_UNAUTHORIZED=0 node:24.15.0-bookworm-slim node --no-warnings -e '
          const base = "https://localhost";
          const checks = [
            { name: "product-service", path: "/api/products", expect: 200 },
            { name: "media-service", path: "/api/media/images?productId=readiness-check", expect: 200 },
            { name: "user-service", path: "/api/auth/login", expect: 400, method: "POST", body: "{}" },
          ];
          const end = Date.now() + ${seconds} * 1000;
          (async () => {
            while (Date.now() < end) {
              let waitingFor = null;
              for (const c of checks) {
                try {
                  const r = await fetch(base + c.path, { method: c.method || "GET", body: c.body,
                    headers: c.body ? { "Content-Type": "application/json" } : {} });
                  if (r.status !== c.expect) { waitingFor = c.name + " (" + c.path + " -> " + r.status + ")"; break; }
                } catch (e) { waitingFor = c.name + " (" + (e.cause ? e.cause.code : e.message) + ")"; break; }
              }
              if (!waitingFor) { console.log("app is up: product-, media- and user-service reachable through the gateway"); return; }
              console.log("waiting for " + waitingFor);
              await new Promise(done => setTimeout(done, 5000));
            }
            console.error("the app was not fully reachable within ${seconds} s");
            process.exit(1);
          })();'
    """
}

// Postman collection against the deployed app (https://localhost), JUnit report in test-results/newman.xml.
// The container mounts the agent's workspace volume (same path) to read the collection and write the report.
// The volume name is asked from Docker (this agent's own container), so it works under any Compose project name.
def smokeTest() {
    sh '''
        mkdir -p test-results
        workspace_volume=$(docker inspect "$(hostname)" \
          --format '{{range .Mounts}}{{if eq .Destination "/home/jenkins/agent"}}{{.Name}}{{end}}{{end}}')
        docker run --rm --network host --user "$(id -u):$(id -g)" -e HOME=/tmp -e npm_config_cache=/tmp/.npm \
          -v "$workspace_volume":/home/jenkins/agent -w "$WORKSPACE" \
          node:24.15.0-bookworm-slim \
          npx -y newman@6.2.1 run postman/buy-01.postman_collection.json \
            -e postman/docker.postman_environment.json --working-dir postman --insecure \
            -r cli,junit --reporter-junit-export test-results/newman.xml
    '''
}

// The deployed build passed the smoke test: its images become the rollback target (:stable).
// Keeps the images of the last 5 builds (plus :stable), removes older ones.
def promote() {
    withEnv(["IMAGES=${appImages()}"]) {
        sh '''
            for image in $IMAGES; do
              # Drop the previous marker, then tag this build :stable and :stable-<build>
              docker images "$image" --format '{{.Tag}}' | grep '^stable-' \
                | while read -r tag; do docker rmi "$image:$tag" > /dev/null || true; done
              docker tag "$image:$BUILD_NUMBER" "$image:stable"
              docker tag "$image:$BUILD_NUMBER" "$image:stable-$BUILD_NUMBER"
            done
            for image in $IMAGES; do
              docker images "$image" --format '{{.Tag}}' | grep -E '^[0-9]+$' | sort -n | head -n -5 \
                | while read -r tag; do docker rmi "$image:$tag" > /dev/null || true; done
            done
            docker image prune -f > /dev/null
        '''
    }
    currentBuild.description = "deployed #${env.BUILD_NUMBER} (now :stable)"
}

// Deploy or smoke test failed: put the last :stable images back (ADR-015). Data volumes are never removed.
def rollback() {
    def stable = stableBuild()
    if (stable) {
        echo "ROLLBACK: deployment of #${env.BUILD_NUMBER} failed, redeploying the last stable build #${stable}"
        withEnv(['IMAGE_TAG=stable']) {
            compose('up -d --wait --wait-timeout 300')
        }
        waitForApp(180)
        currentBuild.description = "deploy #${env.BUILD_NUMBER} failed, rolled back to #${stable}"
    } else {
        echo "ROLLBACK: deployment of #${env.BUILD_NUMBER} failed and there is no stable build yet: stopping it (volumes kept)"
        compose('down')
        currentBuild.description = "deploy #${env.BUILD_NUMBER} failed, stopped (no stable build yet)"
    }
}

// ---------------- code analysis helpers (safe-zone, ADR-020) ----------------

// Runs a SonarQube scanner and waits for the quality gate (sonar.qualitygate.wait): a red gate makes the scanner exit
// non-zero, which fails the stage. SonarQube Community Build keeps one branch per project, so:
//   main         -> the project itself (safe-zone-backend / -frontend), with that project's analysis token
//   other branch -> its own project "<project>-branch-<branch>", created on the first analysis by the technical user
//                   jenkins-ci (token sonar-token-ci) and deleted by cleanupBranchProjects() once the branch is gone
def sonarAnalysis(String project, String scanner) {
    def onMain = env.BRANCH_NAME == 'main'
    def key = onMain ? project : "${project}-branch-${env.BRANCH_NAME.replaceAll('[^A-Za-z0-9_.-]', '-')}"
    def credential = onMain ? "sonar-token-${project}" : 'sonar-token-ci'
    // The key reaches the shell as an environment variable (never pasted into the command), the token too
    withSonarQubeEnv(installationName: 'sonarqube', credentialsId: credential) {
        withEnv(["SONAR_PROJECT_KEY=${key}"]) {
            sh """
                SONAR_TOKEN="\$SONAR_AUTH_TOKEN" ${scanner} \\
                  -Dsonar.projectKey="\$SONAR_PROJECT_KEY" -Dsonar.projectName="\$SONAR_PROJECT_KEY" \\
                  -Dsonar.qualitygate.wait=true -Dsonar.qualitygate.timeout=300
            """
        }
    }
    echo "SonarQube: quality gate passed for ${key} (http://localhost:9000/dashboard?id=${key})"
}

// main only: deletes the per-branch SonarQube projects whose branch no longer exists on GitHub. jenkins-ci
// administers only the projects it created, so it can't touch the main projects. Never fails the build.
def cleanupBranchProjects() {
    try {
        withSonarQubeEnv(installationName: 'sonarqube', credentialsId: 'sonar-token-ci') {
            sh '''
                sonar() { printf 'user = "%s:"\\n' "$SONAR_AUTH_TOKEN" | curl -sSf -K - "$@"; }
                branches=$(git ls-remote --heads origin | sed 's#.*refs/heads/##; s/[^A-Za-z0-9_.-]/-/g')
                projects=$(sonar "$SONAR_HOST_URL/api/components/search?qualifiers=TRK&q=-branch-&ps=500" \\
                  | grep -o '"key":"safe-zone-[a-z]*-branch-[^"]*"' | cut -d'"' -f4 || true)
                for key in $projects; do
                  branch=${key#safe-zone-*-branch-}
                  if printf '%s\\n' "$branches" | grep -qxF "$branch"; then
                    echo "SonarQube: keeping $key (branch $branch still exists)"
                  else
                    sonar -X POST "$SONAR_HOST_URL/api/projects/delete" -d "project=$key" \\
                      && echo "SonarQube: deleted $key (branch $branch is gone)"
                  fi
                done
            '''
        }
    } catch (e) {
        echo "SonarQube branch clean-up failed (the build result is unchanged): ${e.message}"
    }
}

// ---------------- notification helpers (ADR-014) ----------------

// Publishes a JUnit report and adds its counts to the build's totals (for the notification).
// A single report file that is missing or empty (e.g. an aborted test run) is skipped: Jenkins would count an
// empty file as one failed test.
def recordTests(String pattern) {
    if (!pattern.contains('*') && sh(returnStatus: true, script: "test -s '${pattern}'") != 0) {
        echo "No test report at ${pattern} (stage stopped before writing it)"
        return
    }
    def r = junit testResults: pattern, allowEmptyResults: true
    env.TESTS_TOTAL = ((env.TESTS_TOTAL ?: '0').toInteger() + r.totalCount).toString()
    env.TESTS_FAILED = ((env.TESTS_FAILED ?: '0').toInteger() + r.failCount).toString()
    env.TESTS_SKIPPED = ((env.TESTS_SKIPPED ?: '0').toInteger() + r.skipCount).toString()
}

// Remembers the first stage that failed (the parallel stage stopped by fail-fast doesn't overwrite it)
def markFailed() {
    if (!env.FAILED_STAGE) {
        env.FAILED_STAGE = env.STAGE_NAME
    }
}

// Commit shown in the notification
def recordCommit() {
    env.COMMIT_SHORT = sh(returnStdout: true, script: 'git rev-parse --short HEAD').trim()
    env.COMMIT_AUTHOR = sh(returnStdout: true, script: "git log -1 --format='%an'").trim()
    env.COMMIT_SUBJECT = sh(returnStdout: true, script: "git log -1 --format='%s'").trim()
}

// One Discord message per build in #buy01-ci: result, failed stage, commit, tests, deployment, duration, link.
// The webhook URL is the Jenkins credential "discord-webhook" (masked). A failed notification never fails the build.
def notifyDiscord() {
    def result = currentBuild.currentResult
    def previous = currentBuild.previousBuild?.result
    def deployment = currentBuild.description ?: ''
    def rolledBack = deployment.contains('rolled back')
    // Started by the nightly timer (triggers { cron }): analysis only, never deployed
    def nightly = !currentBuild.getBuildCauses('hudson.triggers.TimerTrigger$TimerTriggerCause').isEmpty()
    def branchLabel = nightly ? "${env.BRANCH_NAME}, nightly" : env.BRANCH_NAME

    def title
    def colour = result
    if (result == 'SUCCESS') {
        def fixed = previous != null && previous != 'SUCCESS'
        def what = deployment.startsWith('deployed') ? 'deployed' : 'passed'
        title = "\u2705 buy01 #${env.BUILD_NUMBER} (${branchLabel}) ${fixed ? what + ' \u2014 fixed' : what}"
    } else if (result == 'ABORTED') {
        title = "\u23F9 buy01 #${env.BUILD_NUMBER} (${branchLabel}) aborted"
    } else if (rolledBack) {
        title = "\u26A0\uFE0F buy01 #${env.BUILD_NUMBER} (${env.BRANCH_NAME}) deploy failed \u2014 rolled back"
        colour = 'UNSTABLE'
    } else {
        title = "\u274C buy01 #${env.BUILD_NUMBER} (${branchLabel}) failed in ${env.FAILED_STAGE ?: 'an unknown stage'}"
    }

    def deployLine
    if (deployment) {
        deployLine = deployment
    } else if (env.BRANCH_NAME != 'main') {
        deployLine = 'not deployed (only main is deployed)'
    } else if (nightly) {
        deployLine = 'not deployed (nightly analysis: the running app is unchanged)'
    } else {
        deployLine = 'not deployed (the pipeline stopped before the deploy)'
    }

    def text = [
        "**Result:** ${result}" + (env.FAILED_STAGE ? " \u2014 failed stage: **${env.FAILED_STAGE}**" : ''),
        "**Commit:** `${env.COMMIT_SHORT ?: '?'}` by ${env.COMMIT_AUTHOR ?: '?'} \u2014 ${env.COMMIT_SUBJECT ?: '?'}",
        "**Tests:** ${env.TESTS_TOTAL ?: '0'} run, ${env.TESTS_FAILED ?: '0'} failed, ${env.TESTS_SKIPPED ?: '0'} skipped",
        "**Deployment:** ${deployLine}",
        "**Duration:** ${currentBuild.durationString.replace(' and counting', '')}",
    ].join('\n')

    try {
        withCredentials([string(credentialsId: 'discord-webhook', variable: 'DISCORD_WEBHOOK')]) {
            discordSend(
                webhookURL: env.DISCORD_WEBHOOK,
                title: title,
                link: env.BUILD_URL,
                description: text,
                result: colour,
                footer: 'mr-jenk \u00B7 Jenkins on localhost:8090',
                customUsername: 'Jenkins (buy01)'
            )
        }
    } catch (e) {
        echo "Discord notification failed (the build result is unchanged): ${e}"
    }
}

