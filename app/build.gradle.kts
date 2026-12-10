plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.gumah.noor"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.gumah.noor"
        minSdk = 24
        targetSdk = 36
        versionCode = 5
        versionName = "1.0"
    }
    val ks = System.getenv("KEYSTORE_FILE")
    if (ks != null) signingConfigs.create("release") {
        storeFile = file(ks)
        storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
        keyAlias = System.getenv("ANDROID_KEY_ALIAS")
        keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
    }
    buildTypes { release { if (ks != null) signingConfig = signingConfigs.getByName("release") } }
    splits { abi {
        isEnable = !gradle.startParameter.taskNames.any { it.contains("bundle") }
        reset()
        include("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
        isUniversalApk = true
    } }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-session:1.5.1")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("com.batoulapps.adhan:adhan:1.2.1")
}
