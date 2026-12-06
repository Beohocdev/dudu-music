import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Signing key lives OUTSIDE the repo: ../../dudu-music-keys/keystore.properties
val keyProps = Properties().apply {
    val f = rootProject.file("../dudu-music-keys/keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

// Optional: the owner's Telegram api_id/api_hash, also OUTSIDE the repo (../dudu-music-keys/telegram.properties:
//   api_id=1234567
//   api_hash=0123456789abcdef0123456789abcdef). If present, the app skips the key form and goes straight to QR login.
// `-PnoKeys` builds the public GitHub release with NO keys inside (tools/release.sh).
val noKeys = project.hasProperty("noKeys")
val tgProps = Properties().apply {
    val f = rootProject.file("../dudu-music-keys/telegram.properties")
    if (!noKeys && f.exists()) f.inputStream().use { load(it) }
}

// Optional: the owner's Gemini key, OUTSIDE the repo (../dudu-music-keys/gemini.properties: api_key=AIza...).
// If present, the AI works without typing the key on the car screen.
val gemProps = Properties().apply {
    val f = rootProject.file("../dudu-music-keys/gemini.properties")
    if (!noKeys && f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.dudumusic.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.dudumusic.app"
        minSdk = 29          // head unit is Android 10 (API 29)
        targetSdk = 34
        versionCode = 12
        versionName = "1.2.0"
        buildConfigField("int", "TG_API_ID", (tgProps.getProperty("api_id") ?: "0").trim())
        buildConfigField("String", "TG_API_HASH", "\"" + (tgProps.getProperty("api_hash") ?: "").trim() + "\"")
        buildConfigField("String", "GEMINI_KEY", "\"" + (gemProps.getProperty("api_key") ?: "").trim() + "\"")
        ndk { abiFilters += listOf("arm64-v8a") }
    }

    signingConfigs {
        if (keyProps.isNotEmpty()) {
            create("release") {
                storeFile = rootProject.file("../dudu-music-keys/" + keyProps.getProperty("storeFile"))
                storePassword = keyProps.getProperty("storePassword")
                keyAlias = keyProps.getProperty("keyAlias")
                keyPassword = keyProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            if (keyProps.isNotEmpty()) signingConfig = signingConfigs.getByName("release")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keyProps.isNotEmpty()) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin { jvmToolchain(17) }
    buildFeatures { compose = true; buildConfig = true }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.06.01")
    implementation(composeBom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")

    val media3 = "1.6.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-session:$media3")
    implementation("com.google.guava:guava:33.4.0-android")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-guava:1.10.2")
    implementation("com.google.zxing:core:3.5.3")   // QR code for "log in by scanning with the phone"
}
