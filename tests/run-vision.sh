#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
sha256sum -c tests/ocr-model.sha256
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT
MODEL="$PWD/app/src/vision/assets/tessdata"
python3 tests/vision_fixture.py "$TMP" "$MODEL"
PKG=app/src/main/java/com/photoprivacy/guard
javac --release 17 -d "$TMP/classes" "$PKG/Sanitizer.java" "$PKG/Verifier.java" "$PKG/Webp.java" "$PKG/JsonRedactor.java" "$PKG/ArchiveRedactor.java" "$PKG/VisualPlan.java" tests/VisualPlanTests.java
java -cp "$TMP/classes" com.photoprivacy.guard.VisualPlanTests "$TMP/ocr-lines.tsv" "$TMP/masks.tsv"
python3 tests/vision_verify.py "$TMP" "$MODEL"
