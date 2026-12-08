# Photo Privacy Guard — APK build project

This is the supplied Android app with minimal build repairs. It is NOT an APK.
The app targets Android 14 (API 34) and supports Android 8.0 (API 26) or newer.

## Build on GitHub (no Android Studio needed)

1. Extract this ZIP. Create a GitHub repository (private if preferred).
2. Put the contents of the extracted PhotoPrivacyGuard folder at the repository root, including the hidden `.github/workflows/build-apk.yml` directory and all Gradle wrapper files. Use Git or GitHub Desktop to avoid omitting hidden files.
3. Push to GitHub. Open the Actions tab, select **Build Android APK** and open the run, or trigger it with **Run workflow** after the workflow is on the default branch.
4. When the run succeeds, download the **PhotoPrivacyGuard-APK** artifact from the run summary. Extract its ZIP to obtain `PhotoPrivacyGuard.apk`.
5. Transfer the APK to your Android device, open it, and allow installation from the file manager or browser if Android requests that permission.

## Build on your computer

Install Android Studio, Android SDK Platform 34 and Android SDK Build Tools 34.0.0. Use JDK 17 for Gradle. Open this folder as a project, sync Gradle, then build the debug APK. Alternatively run `./gradlew :app:assembleDebug` (macOS/Linux) or `gradlew.bat :app:assembleDebug` (Windows). For command-line builds, set ANDROID_HOME or configure sdk.dir in local.properties.

The generated file is `app/build/outputs/apk/debug/app-debug.apk`. It is signed using Android's debug key for direct testing and sideloading, not for Play Store publication. Fresh GitHub runners may generate different debug keys; subsequent builds may need the same signing key to install as updates. Uninstalling an existing app deletes its local data.

## Changes and limitations

- Escaped a raw ampersand in the layout XML.
- Added the missing share button already referenced by MainActivity.
- Restored the Gradle wrapper layout, launcher scripts and properties for Gradle 8.2; added the referenced empty ProGuard rules file.
- Added an automated build workflow and instructions. The supplied Java logic and permissions are unchanged.
- XML and project structure checked locally. The actual Android build and device testing could not be run because Android SDK/Gradle dependencies were unavailable and network downloads failed in the preparation environment.
- The app list reports visible apps requesting photo permissions, not necessarily apps with granted access; Android package visibility may limit it. Photo re-encoding produces JPEG copies; it is not a guarantee that all location clues in the image itself disappear.
