#!/usr/bin/env bash
set -euo pipefail
bash ./gradlew --no-daemon :app:connectedDebugAndroidTest
adb uninstall com.photoprivacy.guard || true
adb install PhotoPrivacyGuard.apk
adb shell am start -W -n com.photoprivacy.guard/.MainActivity | tee "$RUNNER_TEMP/guard-launch.txt"
grep -q 'Status: ok' "$RUNNER_TEMP/guard-launch.txt"
adb shell pidof com.photoprivacy.guard
