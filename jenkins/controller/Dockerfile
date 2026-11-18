# mr-jenk — Jenkins controller (ADR-012).
# Official LTS image + pinned plugins + Configuration as Code (casc.yaml). The setup wizard is skipped:
# users, permissions, credentials and agents all come from casc.yaml and the secret files in jenkins/secrets/.
#   Build context: jenkins/controller/  (docker compose -f jenkins/docker-compose.yml build)

FROM jenkins/jenkins:2.580.2-lts-jdk21

# Plugins with their versions (plugins.txt); dependencies are resolved by jenkins-plugin-cli.
COPY --chown=jenkins:jenkins plugins.txt /usr/share/jenkins/ref/plugins.txt
RUN jenkins-plugin-cli --plugin-file /usr/share/jenkins/ref/plugins.txt

# Configuration as Code: applied on every start, so the running Jenkins always matches the repo.
COPY --chown=jenkins:jenkins casc.yaml /usr/share/jenkins/casc/casc.yaml
ENV CASC_JENKINS_CONFIG=/usr/share/jenkins/casc/casc.yaml

# No setup wizard (everything is configured as code); keep the JVM small, this is a school-sized server.
ENV JAVA_OPTS="-Djenkins.install.runSetupWizard=false -Xmx1g"
