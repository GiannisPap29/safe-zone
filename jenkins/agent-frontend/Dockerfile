# mr-jenk — frontend agent (ADR-012). Label: node.
# Node.js 24.15.0, the same version as the Angular build stage in nginx/Dockerfile (the Angular CLI needs
# Node >= 22.22.3). Copied from the official Node image instead of installing it from a package repository.
#   Build context: jenkins/agent-frontend/

FROM node:24.15.0-bookworm-slim AS node

FROM jenkins/ssh-agent:9.2.0-jdk21

USER root

COPY --from=node /usr/local/bin/node /usr/local/bin/node
COPY --from=node /usr/local/lib/node_modules /usr/local/lib/node_modules
RUN ln -s ../lib/node_modules/npm/bin/npm-cli.js /usr/local/bin/npm \
 && ln -s ../lib/node_modules/npm/bin/npx-cli.js /usr/local/bin/npx \
 && node --version && npm --version

# Folders for the workspace and the npm cache, owned by jenkins (named volumes inherit this owner)
RUN mkdir -p /home/jenkins/agent /home/jenkins/.npm && chown -R jenkins:jenkins /home/jenkins/agent /home/jenkins/.npm
