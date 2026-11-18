# mr-jenk — backend / Docker / deploy agent (ADR-012). Labels: maven docker deploy.
# JDK 21 (from the base image) for ./mvnw, and the Docker CLI + Compose plugin, which talk to the host's Docker
# engine through the mounted socket: Testcontainers, image builds and the deployment.
#   Build context: jenkins/agent-backend/

FROM jenkins/ssh-agent:9.2.0-jdk21

USER root

# Docker CLI, Compose and Buildx from Docker's Debian repository (no engine: the host's engine is used)
RUN apt-get update \
 && apt-get install -y --no-install-recommends ca-certificates curl \
 && install -m 0755 -d /etc/apt/keyrings \
 && curl -fsSL https://download.docker.com/linux/debian/gpg -o /etc/apt/keyrings/docker.asc \
 && chmod a+r /etc/apt/keyrings/docker.asc \
 && echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/debian $(. /etc/os-release && echo "$VERSION_CODENAME") stable" \
      > /etc/apt/sources.list.d/docker.list \
 && apt-get update \
 && apt-get install -y --no-install-recommends docker-ce-cli docker-compose-plugin docker-buildx-plugin \
 && apt-get clean && rm -rf /var/lib/apt/lists/*

# The jenkins user joins a group with the host's docker GID, so it can use /var/run/docker.sock.
# (SSH sessions take their groups from /etc/group, so compose's group_add isn't enough.)
ARG DOCKER_GID=984
RUN if getent group "${DOCKER_GID}" > /dev/null; then \
      usermod -aG "$(getent group "${DOCKER_GID}" | cut -d: -f1)" jenkins; \
    else \
      groupadd -g "${DOCKER_GID}" docker-host && usermod -aG docker-host jenkins; \
    fi

# Folders for the workspace and the Maven cache, owned by jenkins (named volumes inherit this owner)
RUN mkdir -p /home/jenkins/agent /home/jenkins/.m2 && chown -R jenkins:jenkins /home/jenkins/agent /home/jenkins/.m2

# The base image's entrypoint (setup-sshd) runs sshd as root and installs JENKINS_AGENT_SSH_PUBKEY
