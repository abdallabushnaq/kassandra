#!/usr/bin/env bash
# Maven Central sometimes refuses the shared IP address of a GitHub runner with "429 Too Many Requests",
# and keeps doing so for longer than a build can wait. In that case use Google's mirror of Maven Central.
# Usage: use-maven-mirror-if-blocked.sh [settings.xml]
set -euo pipefail
settings="${1:-$HOME/.m2/settings.xml}"
probe="org/apache/maven/maven/maven-metadata.xml"
central="${MAVEN_CENTRAL_URL:-https://repo.maven.apache.org/maven2}"
mirror="https://maven-central.storage-download.googleapis.com/maven2"

if curl --silent --fail --max-time 20 --output /dev/null "$central/$probe"; then
  echo "Maven Central is reachable."
  exit 0
fi
echo "::warning::Maven Central refuses this runner, using Google's mirror instead."
# The mirror keeps the id "central", so that cached files stay valid when Maven Central is used again.
sed -i "s|</settings>|<mirrors><mirror><id>central</id><mirrorOf>central</mirrorOf><url>$mirror</url></mirror></mirrors></settings>|" "$settings"
grep -q "$mirror" "$settings"
