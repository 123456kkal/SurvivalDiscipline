#!/usr/bin/env sh
# Bootstrap Gradle Wrapper 9.8.0 on first run.
set -eu
DIST="$HOME/.gradle/wrapper/dists/gradle-9.8.0-bin/survivaldiscipline"
mkdir -p "$DIST"
if [ ! -x "$DIST/gradle-9.8.0/bin/gradle" ]; then
  TMP="$DIST/gradle.zip"
  URL="https://services.gradle.org/distributions/gradle-9.8.0-bin.zip"
  if command -v curl >/dev/null 2>&1; then curl -fL "$URL" -o "$TMP"
  elif command -v wget >/dev/null 2>&1; then wget -O "$TMP" "$URL"
  else echo "Install curl or wget first"; exit 1; fi
  unzip -q -o "$TMP" -d "$DIST"
  rm -f "$TMP"
fi
exec "$DIST/gradle-9.8.0/bin/gradle" "$@"
