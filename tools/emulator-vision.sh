#!/usr/bin/env bash
set -euo pipefail
bash ./gradlew --no-daemon -PguardVision=true -PguardVisionAbi=x86_64 :app:connectedDebugAndroidTest
adb uninstall com.photoprivacy.guard || true
adb install PhotoPrivacyGuard-Vision-x86_64.apk
adb shell am start -W -n com.photoprivacy.guard/.MainActivity | tee "$RUNNER_TEMP/guard-launch.txt"
grep -q 'Status: ok' "$RUNNER_TEMP/guard-launch.txt"
adb shell pidof com.photoprivacy.guard
