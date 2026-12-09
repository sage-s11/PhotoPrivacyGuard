plugins { id("com.android.application") }
// One product. CI can narrow ABIs for emulator testing only.
val guardAbis = providers.gradleProperty("guardAbis").orElse("arm64-v8a,armeabi-v7a").get().split(",")
android {
    namespace = "com.photoprivacy.guard"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.photoprivacy.guard"
        minSdk = 26
        targetSdk = 34
        versionCode = 3
        versionName = "2.1-beta1"
        testInstrumentationRunner = "com.photoprivacy.guard.GuardInstrumentation"
        ndk { abiFilters.addAll(guardAbis) }
    }
    sourceSets.getByName("main") {
        java.srcDir("src/vision/java")
        assets.srcDir("src/vision/assets")
    }
    sourceSets.getByName("androidTest") { java.srcDir("src/visionAndroidTest/java") }
    packaging { jniLibs { useLegacyPackaging = true } }
    buildTypes { release { isMinifyEnabled = true; isShrinkResources = true; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro") } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
dependencies {
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.9.0")
    implementation("com.google.zxing:core:3.5.3")
}
