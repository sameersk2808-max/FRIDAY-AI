plugins { id("com.android.application") }
android {
    namespace = "com.friday.ai"
    compileSdk = 35
    defaultConfig { applicationId = "com.friday.ai"; minSdk = 26; targetSdk = 35; versionCode = 1; versionName = "0.1" }
}

dependencies { implementation("com.rmtheis:tess-two:9.1.0"); implementation("com.google.mlkit:text-recognition:16.0.1") }
