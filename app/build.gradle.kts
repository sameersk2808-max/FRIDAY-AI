plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.friday.ai"
    compileSdk = 35
    defaultConfig { applicationId = "com.friday.ai"; minSdk = 26; targetSdk = 35; versionCode = 1; versionName = "0.1" }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("com.rmtheis:tess-two:9.1.0")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.github.k2-fsa.sherpa-onnx:sherpa-onnx:v1.13.5")
    implementation("com.dafruits:webrtc:123.0.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
}
