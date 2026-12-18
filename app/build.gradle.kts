plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
// The permanent release key. CI decodes it from repository secrets into $RUNNER_TEMP and exports
// KEYSTORE_PATH; a local build can point KEYSTORE_PATH at the .jks instead. With no key present we
// fall back to debug signing, so `assembleRelease` still works on a fresh clone.
val keystorePath: String = System.getenv("KEYSTORE_PATH").orEmpty()

android {
    namespace = "com.mood.wall"
    compileSdk = 35
    defaultConfig { applicationId = "com.harshit.quotewalls"; minSdk = 26; targetSdk = 35; versionCode = 7; versionName = "1.6" }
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
            isMinifyEnabled = false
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
    testImplementation("junit:junit:4.13.2")
}
