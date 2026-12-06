import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "travel.rhyme.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "travel.rhyme.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 12
        versionName = "2.2.0"

        val resendKey = (System.getenv("RELAX_RESEND_API_KEY") ?: "").replace("\"", "")
        val resendFrom = (System.getenv("RELAX_EMAIL_FROM") ?: "Relax <onboarding@resend.dev>").replace("\"", "")
        buildConfigField("String", "RELAX_RESEND_API_KEY", "\"$resendKey\"")
        buildConfigField("String", "RELAX_EMAIL_FROM", "\"$resendFrom\"")

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        val envKeystorePath = System.getenv("ANDROID_KEYSTORE_PATH")
        val localPermanentKeystore = rootProject.file("keystore/relax-release.jks")
        val resolvedKeystore = when {
            !envKeystorePath.isNullOrBlank() && file(envKeystorePath).exists() -> file(envKeystorePath)
            localPermanentKeystore.exists() -> localPermanentKeystore
            else -> null
        }
        if (resolvedKeystore != null) {
            create("releaseCustom") {
                storeFile = resolvedKeystore
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD") ?: "relaxandroid"
                keyAlias = System.getenv("ANDROID_KEY_ALIAS") ?: "relax"
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD") ?: "relaxandroid"
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            applicationIdSuffix = ""
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("releaseCustom")
                ?: signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    // Jetpack Compose UI & Material 3
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.8.4")

    // 60fps GPU Vector HD World Map (MapLibre Native + OpenFreeMap keyless vector tiles)
    implementation("org.maplibre.gl:android-sdk:13.8.0")

    // OkHttp for Worldwide Geocoding (Photon/Nominatim), Social Video Feeds, oEmbed & Weather
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // On-Device ML Kit Text Recognition for real Screenshot Place Extraction
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.1")

    // Coil Image Loading & Video Frame Thumbnails
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-video:2.7.0")

    // Media3 ExoPlayer (MP4 + HLS streams for live social travel videos)
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")

    // DataStore & Kotlinx Serialization
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
