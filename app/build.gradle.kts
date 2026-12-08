plugins { id("com.android.application") }
val withVision = providers.gradleProperty("guardVision").orNull == "true"
val visionAbi = providers.gradleProperty("guardVisionAbi").orElse("arm64-v8a").get()
android {
    namespace = "com.photoprivacy.guard"
    compileSdk = if (withVision) 35 else 34
    defaultConfig {
        applicationId = "com.photoprivacy.guard"
        minSdk = 26
        targetSdk = 34
        versionCode = 2
        versionName = "2.0-beta1"
        testInstrumentationRunner = "com.photoprivacy.guard.GuardInstrumentation"
        if (withVision) { ndk { abiFilters.add(visionAbi) } }
    }
    sourceSets.getByName("main") {
        java.srcDir(if (withVision) "src/vision/java" else "src/lite/java")
        if (withVision) assets.srcDir("src/vision/assets")
    }
    sourceSets.getByName("androidTest") { java.srcDir(if (withVision) "src/visionAndroidTest/java" else "src/liteAndroidTest/java") }
    if (withVision) { packaging { jniLibs { useLegacyPackaging = true } } }
    buildTypes { release { isMinifyEnabled = true; isShrinkResources = true; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro") } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}

if (withVision) {
    dependencies {
        implementation("cz.adaptech.tesseract4android:tesseract4android:4.9.0")
        implementation("com.google.zxing:core:3.5.3")
    }
}
