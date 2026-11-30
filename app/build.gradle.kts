import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.uvision3d.memesweep"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.uvision3d.memesweep"
        minSdk = 31
        targetSdk = 36
        versionCode = 31
        versionName = "0.13.4"
    }

    signingConfigs {
        // Feste Debug-Signatur im Repo, damit neue Builds sich ohne Deinstallieren updaten lassen.
        getByName("debug") {
            storeFile = rootProject.file("keystore/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug")
            // Nur für das Galaxy S25 (arm64) – hält die APK klein.
            ndk { abiFilters += "arm64-v8a" }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

// kotlin-stdlib-jdk7/-jdk8 sind seit Kotlin 1.8 in kotlin-stdlib enthalten; alte Versionen
// kommen nur transitiv rein (ML Kit/WorkManager) und sind teils nicht mehr ladbar.
configurations.configureEach {
    exclude(group = "org.jetbrains.kotlin", module = "kotlin-stdlib-jdk7")
    exclude(group = "org.jetbrains.kotlin", module = "kotlin-stdlib-jdk8")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.12.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")

    implementation("io.coil-kt.coil3:coil-compose:3.3.0")

    // QR-/Barcode-Erkennung (Modell ist in der App gebündelt, läuft offline)
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    // Texterkennung (Latein-Schrift, gebündelt, offline) – Memes haben fast immer Text
    implementation("com.google.mlkit:text-recognition:16.0.1")
    // Gesichter finden (gebündelt, offline) – für "Personen schützen"
    implementation("com.google.mlkit:face-detection:16.1.7")

    // Hintergrund-Scan
    implementation("androidx.work:work-runtime-ktx:2.10.5")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")

    // Meme-KI: MobileCLIP-S0-Bild-Encoder (ONNX), läuft offline auf der CPU
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.22.0")
}
