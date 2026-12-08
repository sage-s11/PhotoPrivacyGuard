# Manifest components are kept by Android Gradle Plugin. No reflective runtime dependencies.
# Optional OCR uses JNI; keep native binding classes and their names.
-keep class com.googlecode.tesseract.android.** { *; }
-keep class com.googlecode.leptonica.android.** { *; }
