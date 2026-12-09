#!/usr/bin/env bash
set -euo pipefail
bash ./gradlew --no-daemon -PguardAbis=x86_64 :app:connectedDebugAndroidTest
python3 - <<'PY'
from pathlib import Path
import xml.etree.ElementTree as E
files=list(Path('app/build/outputs/androidTest-results').rglob('TEST-*.xml'))
assert files, 'No Android test report'
count=0
for f in files:
    for suite in E.parse(f).iter('testsuite'):
        count+=int(suite.get('tests',0))
        assert all(int(suite.get(x,0))==0 for x in ('failures','errors','skipped')),f
assert count>=11,count
print('Android test count:',count)
PY
adb uninstall com.photoprivacy.guard || true
adb install PhotoPrivacyGuard-emulator.apk
adb shell am start -W -n com.photoprivacy.guard/.MainActivity | tee "$RUNNER_TEMP/guard-launch.txt"
grep -q 'Status: ok' "$RUNNER_TEMP/guard-launch.txt"
adb shell pidof com.photoprivacy.guard
