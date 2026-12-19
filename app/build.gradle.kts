import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The permanent release key. CI decodes it from repository secrets into $RUNNER_TEMP and exports
// KEYSTORE_PATH; a local build can point KEYSTORE_PATH at the .jks instead. With no key present we
// fall back to debug signing, so `assembleRelease` still works on a fresh clone.
val keystorePath: String = System.getenv("KEYSTORE_PATH").orEmpty()

// Firebase credentials, read from local.properties (gitignored) or the environment. Left empty the
// app still builds and runs: accounts are simply switched off and the account sheet says so.
val creds = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
fun cred(key: String, env: String): String = creds.getProperty(key) ?: System.getenv(env) ?: ""

android {
    namespace = "com.mood.wall"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.harshit.quotewalls"; minSdk = 26; targetSdk = 35
        versionCode = 19; versionName = "1.18"
        buildConfigField("String", "FB_API_KEY", "\"${cred("firebase.apiKey", "FB_API_KEY")}\"")
        buildConfigField("String", "FB_APP_ID", "\"${cred("firebase.appId", "FB_APP_ID")}\"")
        buildConfigField("String", "FB_PROJECT_ID", "\"${cred("firebase.projectId", "FB_PROJECT_ID")}\"")
        buildConfigField("String", "FB_BUCKET", "\"${cred("firebase.storageBucket", "FB_BUCKET")}\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${cred("google.webClientId", "GOOGLE_WEB_CLIENT_ID")}\"")
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    signingConfigs {
        if (keystorePath.isNotEmpty()) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        getByName("release") {
            // 1.18.0 — R8 on, resources shrunk: the release APK was 10.7 MB of unminified code with the whole
            // Firebase SDK reachable. The keeps in proguard-rules.pro are the blunt ones on purpose.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (keystorePath.isEmpty()) signingConfigs.getByName("debug")
            else signingConfigs.getByName("release")
        }
    }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")

    testImplementation("junit:junit:4.13.2")
}
