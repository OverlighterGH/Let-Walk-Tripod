#!/usr/bin/env bash
set -euo pipefail

echo "=== Building Let Walk Tripod! (LWT!) for MC 1.21.1 NeoForge ==="

if ! command -v java >/dev/null 2>&1; then
  echo "[ERROR] Java 21 JDK not found. Install Temurin JDK 21."
  exit 1
fi

if [ -x "./gradlew" ]; then
  ./gradlew build --no-daemon
elif command -v gradle >/dev/null 2>&1; then
  gradle build --no-daemon
else
  echo "[ERROR] Neither ./gradlew nor system gradle found."
  echo "Install Gradle 8.10+ OR push to GitHub to compile automatically via .github/workflows/build-jar.yml"
  exit 1
fi

echo "[OK] Compiled JAR is ready in: build/libs/lwt-0.7.4.jar"
