# Reproducible privacy benchmark

These fixtures are generated from synthetic identifiers, never actual personal data. No network is used by the tests. The fixture generator includes baseline and progressive JPEG, rotated JPEG, PNG with text/XMP/compressed text, palette PNG, trailing payloads, malformed chunks, APNG, CMYK, JSON, HAR, and nested ZIP. `EngineTests.java` tests structural removal, fail-closed behavior, output verification, cross-file correlations and opt-in settings at the engine level. `independent.py` uses Pillow and Python's independent JSON/ZIP libraries, not the Java parser, to inspect results.

```sh
python3 -m venv /tmp/guard-tests
source /tmp/guard-tests/bin/activate
pip install 'Pillow==11.3.0' 'qrcode==8.2'
bash tests/run.sh
# Optional Vision host checks (requires tesseract and DejaVu fonts installed)
bash tests/run-vision.sh
```

`run-vision.sh` checks the bundled model SHA-256, generates a synthetic screenshot, runs host Tesseract, invokes the same Java bounding-box and pattern planner as Android, applies the plan using Pillow and independently rescans. If OpenCV is installed, QR decoding before/after masking is also checked. This exercises the planner and host OCR, **not** the Android JNI adapter or ZXing; the separate Vision emulator workflow tests those.

To compare with any other sanitizer, generate identical inputs and pass one input and its cleaned result to `compare.py`:

```sh
python3 tests/fixtures.py benchmark-fixtures
python3 tests/compare.py benchmark-fixtures/rotated.jpg /path/to/other-cleaned.jpg
```

Optional ExifTool is used if installed. The report records whether the synthetic marker survives, remaining EXIF tag IDs, decoded pixel equality and orientation-corrected pixel equality. It is not a full assurance of anonymity or a claim about the superiority of any app. Run against your own outputs and publish reproducible results, including failures. No competing APKs have been tested in this delivery.

## Android integration tests

`GuardInstrumentation` is a dependency-free instrumentation runner. Lite checks defaults/policies, Android Keystore, enabled share routes, safe outbound intents, read-only exports, SAF on-demand source, blocked unsupported data, Android JSON/ZIP runtime, settings UI and absence of network/storage permissions. Vision adds a synthetic OCR/QR test using the actual Android adapter. These tests are configured in CI and have not been executed in the source-generation environment. No Android device compatibility, production readiness, or complete privacy guarantee is asserted.
