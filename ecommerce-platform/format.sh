#!/usr/bin/env bash
# Formats every .java file in all modules with eclipse-formatter.xml, the same profile
# VS Code uses for Ctrl+Shift+I (Format Document). Usage: ./format.sh  (from any directory)
set -euo pipefail

cd "$(dirname "$0")"

# Runs once from the root pom, which covers every module listed in <modules>
./mvnw -q net.revelc.code.formatter:formatter-maven-plugin:2.24.1:format \
    -Dconfigfile="$PWD/eclipse-formatter.xml" \
    -Dmaven.compiler.source=21 -Dmaven.compiler.target=21 \
    -Dlineending=LF \
    -Dformatter.cache.skip=true
