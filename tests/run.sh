#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT
python3 tests/fixtures.py "$TMP/fixtures"
PKG=app/src/main/java/com/photoprivacy/guard
javac --release 17 -d "$TMP/classes" "$PKG/Sanitizer.java" "$PKG/Verifier.java" "$PKG/Webp.java" "$PKG/JsonRedactor.java" "$PKG/ArchiveRedactor.java" "$PKG/MirrorPaths.java" tests/EngineTests.java
java -cp "$TMP/classes" com.photoprivacy.guard.EngineTests "$TMP/fixtures"
python3 tests/independent.py "$TMP/fixtures"
