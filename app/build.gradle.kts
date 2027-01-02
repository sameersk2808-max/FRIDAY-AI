plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.friday.ai"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.friday.ai"
        minSdk = 26
        targetSdk = 35
        versionCode = (System.getenv("FRIDAY_VERSION_CODE") ?: "1").toInt()
        versionName = System.getenv("FRIDAY_VERSION_NAME") ?: "0.1"
        buildConfigField("String", "FRIDAY_SIGNING_CERT_SHA256", "\"${System.getenv("FRIDAY_SIGNING_CERT_SHA256") ?: ""}\"")
    }
    buildFeatures { buildConfig = true }
    signingConfigs {
        create("release") {
            val storePath = System.getenv("FRIDAY_KEYSTORE_PATH")
            if (!storePath.isNullOrBlank()) storeFile = file(storePath)
            storePassword = System.getenv("FRIDAY_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("FRIDAY_KEY_ALIAS")
            keyPassword = System.getenv("FRIDAY_KEY_PASSWORD")
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }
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
}
