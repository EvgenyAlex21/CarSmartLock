#!/usr/bin/env bash
set -euo pipefail

VERSION="9.4.1"
CACHE_ROOT="${GRADLE_USER_HOME:-$HOME/.gradle}/carsmartlock-gradle-bootstrap"
DIST_DIR="$CACHE_ROOT/gradle-$VERSION"
GRADLE_BIN="$DIST_DIR/bin/gradle"

if [[ ! -x "$GRADLE_BIN" ]]; then
  mkdir -p "$CACHE_ROOT"
  ARCHIVE="$CACHE_ROOT/gradle-$VERSION-bin.zip"
  URL="https://services.gradle.org/distributions/gradle-$VERSION-bin.zip"
  curl -fL "$URL" -o "$ARCHIVE"
  curl -fL "$URL.sha256" -o "$ARCHIVE.sha256"
  EXPECTED="$(awk '{print tolower($1)}' "$ARCHIVE.sha256")"
  if command -v sha256sum >/dev/null 2>&1; then
    ACTUAL="$(sha256sum "$ARCHIVE" | awk '{print tolower($1)}')"
  else
    ACTUAL="$(shasum -a 256 "$ARCHIVE" | awk '{print tolower($1)}')"
  fi
  if [[ "$EXPECTED" != "$ACTUAL" ]]; then
    rm -f "$ARCHIVE" "$ARCHIVE.sha256"
    echo "Gradle distribution checksum mismatch; refusing to install." >&2
    exit 1
  fi
  unzip -q -o "$ARCHIVE" -d "$CACHE_ROOT"
  rm -f "$ARCHIVE" "$ARCHIVE.sha256"
fi

exec "$GRADLE_BIN" "$@"
