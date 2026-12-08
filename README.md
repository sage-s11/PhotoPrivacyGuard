# PhotoPrivacyGuard 2.0-beta1

Offline Android privacy gateway; application ID retained: `com.photoprivacy.guard`.

This is a **source beta** built from the original project. It is not an APK and is not a production security audit. Host Java/Python tests passed; Android SDK/emulator execution is pending in GitHub Actions. Both workflows gate APK upload on tests and signature checks. APK size is measured by CI; no size estimate is claimed as measured.

## Two editions

- **Lite:** no runtime third-party libraries, no OCR model, no native libraries. Android framework UI, Java sanitization, R8/resource shrinking. Android 8+; all device architectures.
- **Vision:** optional offline English/Latin OCR and QR recognition using Tesseract4Android 4.9.0, a bundled `tessdata_fast` English model (4 MiB) and ZXing core 3.5.3. The provided Vision artifact targets ARM64 only, to avoid packaging unnecessary architecture binaries. Its x86_64 emulator build is tested separately. A 32-bit or x86 device can build with `-PguardVisionAbi=armeabi-v7a` or `x86_64`. Vision's size is necessarily larger. The model is initialized only when India-specific privacy is enabled or a personal dictionary is configured; both optional tools are off by default. No remote OCR calls.

## Feature coverage

1. **Safe Files:** choose a folder once, then select sanitized JPEG/PNG copies from PhotoPrivacyGuard in compatible Android system document pickers. The provider is read-only, lists up to 500 immediate entries, hides original filenames, sanitizes on demand, and rejects unsupported/unverifiable files. It cannot intercept other apps' internal gallery/photo pickers. If Vision rules are enabled, recognized regions are masked automatically in this provider without interactive review. For review, use Private Share instead.
2. **Destination policies:** enable separate share targets for WhatsApp, Telegram, Signal and Gmail. Each has an images-only, enabled-text-tools, or review-before-forwarding policy. Routes start disabled and are explicitly enabled. Generic inbound image shares can immediately open the outgoing chooser; a preference turns this off. Direct WhatsApp/Telegram sharing bypasses PhotoPrivacyGuard unless the user chooses its route. Recipient selection remains in the destination app. Only sanitized `content://` URIs and read grants are passed on; original files/intent extras are not forwarded.
3. **Cross-file analysis:** batch warnings for repeated metadata blocks, author, camera make/model, device serial, supported GPS components and timestamps, related numbered filenames, and repeated sensitive text/JSON values. A warning flags timeline exposure where multiple files have timestamps. Values are hashed in memory, not shown or persisted. GPS components and repeated models do not prove exact same location or identity.
4. **Verification and public benchmark:** independent output structural parser, SHA-256 for each export, synthetic fixture tests, independent Pillow/Python/host OCR checks, optional competitor-output comparison script and Android instrumentation tests. See `tests/README.md`.
5. **Personal dictionary:** optional 20 terms, AES-256/GCM encrypted using Android Keystore, backups disabled; deletion removes ciphertext and key. Redacts supported text/JSON, checks image bytes, and in Vision edition masks recognized matching text or QR values. The keyboard may access terms while typing. No image OCR in Lite.
6. **Technical support mode — OFF by default:** synthetic-pattern heuristic redaction for UTF-8 TXT/LOG/CSV (exported as TXT), structured JSON/HAR (common credentials, request/response bodies and cookies), and bounded recursive diagnostic ZIP. Review required before sharing text/archive outputs. Raw XML/EML/Office/PDF are unsupported. Unknown credentials can survive; no guarantee of secret detection. ZIP is rebuilt with neutral entry names, fixed timestamps, no original paths, comments, directories or external attributes; contents with unsupported formats block the whole archive. Flattened paths and JSON field-type changes may affect diagnostic usefulness.
7. **India-specific privacy — OFF by default:** Aadhaar-like 12-digit, PAN, IFSC, mobile, GSTIN, UPI-like IDs and vehicle registration patterns. Not identity validation. Lite scans plain text; Vision additionally recognizes Latin-script text on photos/screenshots and QR codes, permanently paints opaque masks into a new raster, rescans it, and requires review for interactive sharing. QR masking is conservative and may hide unrelated nearby content. OCR/QR can miss information, including split, handwritten, low-quality or non-Latin content. Bank-account number detection is not exhaustive. ZIP with images is blocked in Vision if visual rules are active; extract and scan images separately. No automatic detection of faces, addresses or arbitrary secrets.

## Format and privacy limits

JPEG (baseline/extended/progressive, 1/3 components) and static PNG use no recompression for metadata-only cleaning. Optional JPEG orientation is retained as a minimal EXIF segment; PNG rotation metadata that requires transformation is blocked. Colour profiles and physical metadata are removed; colour appearance may change even with identical compressed image data. JPEG may contain hidden information in pixel or compressed scan data outside this tool's verification; PNG stream length/filters/CRC and permitted chunks are validated. Unsupported/corrupt inputs fail closed, rather than sending the original. Image dimensions max 64 MP, each file max 12 MiB; text max 2 MiB, text line max 8192 characters; 20 files per batch; ZIP 20 entries/12 MiB total expanded data/two nested levels. Vision max 12 MP and 4096 pixels per side; rotated JPEG visual scans on Android 8 require upright export first. Vision preserves original type for SAF compatibility and re-encodes JPEG only if pixel masks are necessary. Interactive image preview is downsampled; inspect the exported copy if fine details matter. No PDF, Office, video, audio, HEIC, animated PNG/GIF or arbitrary binary support. This tool does not prevent re-identification through visible scenery, faces, writing style, steganography, receiving services or files bypassing its routes.

Originals are never modified. Only selected URIs or one folder grant are accessed. No INTERNET, broad gallery/storage permissions, account, analytics SDK, advertising, cloud calls or accessibility/VPN interception in the app. A chosen source provider or receiving app may use the network. Output copies use neutral random names, private cache storage and temporary read-only URI grants. Cache cleanup occurs on later use after 24h, or manually; files already received by another app cannot be recalled. The document provider unlinks its transient copy after opening a file descriptor. The dictionary is excluded from backup. Do not use this beta for high-stakes sensitive exports until real device tests and a security review pass.

## Build in your existing GitHub repository

The original Git history and SSH origin can be preserved. Extract this ZIP over the existing `~/Downloads/PhotoPrivacyGuard` working tree (after checking for uncommitted changes), remove old unused `activity_main.xml`/`file_paths.xml`, commit and push over SSH. Two independent workflows trigger on `main`:

- **Build Android APK** → `PhotoPrivacyGuard-APK` artifact → `PhotoPrivacyGuard.apk` (Lite).
- **Build Vision APK** → `PhotoPrivacyGuard-Vision-APK` artifact → `PhotoPrivacyGuard-Vision-arm64.apk` (Vision).

Each contains SHA256SUMS, `apk-size.txt`, and relevant host test output. APKs are uploaded only after the corresponding emulator/instrumentation tests and release smoke launch pass. The Vision ARM64 artifact is built after the x86_64 Android adapter test, not run on ARM64 here. An ARM64 phone test remains necessary. If a workflow fails, inspect the exact failed step; no successful build is assumed. Existing AGP 8.2/Gradle 8.2 is retained for Lite. Vision uses compile SDK 35 for the OCR dependency; AGP 8.2 has not been validated with SDK 35 here. If the optional JitPack dependency/build fails, Lite is unaffected. No current Play Store target API compliance is asserted.

```sh
# host tests with Java 17+ and Pillow installed
bash tests/run.sh
# optional host OCR test (Tesseract + DejaVu fonts + Pillow + qrcode)
bash tests/run-vision.sh
# on a machine with Android SDK and Gradle dependencies available
bash ./gradlew :app:assembleDebug
bash ./gradlew -PguardVision=true -PguardVisionAbi=arm64-v8a :app:assembleRelease
```

### Signing

By default CI signs the non-debuggable release APK with that hosted runner's temporary debug key. This is suitable only for sideload beta tests; independent runs and Lite/Vision can have different keys. The previously installed v1 debug APK probably uses another key. If Android reports signature conflict, uninstall the existing app first (which deletes local settings), then install the new APK. Keep originals; uninstalling should not modify source files. For stable updates and actual publishing, configure a permanent signing key before release. CI accepts GitHub Actions secrets `GUARD_KEYSTORE_BASE64`, `GUARD_KEYSTORE_PASSWORD`, `GUARD_KEY_ALIAS`, `GUARD_KEY_PASSWORD`. Never commit the private keystore or passwords. Keep a secure backup. The CI key must be the same for both editions to switch without uninstalling. No signing key was created or embedded in this source package.

## Third-party notices

Lite has no runtime libraries. Optional Vision uses Tesseract4Android (Apache-2.0, upstream https://github.com/adaptech-cz/Tesseract4Android), tessdata_fast English model (Apache-2.0, from installed Debian package `tesseract-ocr-eng`; provenance and license packaged next to model; checksum pinned), and ZXing (Apache-2.0, https://github.com/zxing/zxing). Review transitive notices and license obligations before distribution. No license was selected on behalf of the original app owner; choose an appropriate project license before a public open-source release.
