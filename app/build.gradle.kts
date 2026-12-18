plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Akun/repo GitHub terdeteksi otomatis dari environment GitHub Actions.
val ghRepo: String = System.getenv("GITHUB_REPOSITORY") ?: ""
val agyVersion: String = System.getenv("AGY_VERSION") ?: "dev"

android {
    namespace = "id.agy.terminal"
    compileSdk = 34

    defaultConfig {
        applicationId = "id.agy.terminal"
        minSdk = 24
        // Sengaja 28: Android 10+ memblokir exec file dari folder data app untuk
        // targetSdk >= 29. Engine (glibc loader + agy) harus di-exec dari filesDir,
        // sama seperti yang dilakukan Termux. Konsekuensi: APK hanya untuk sideload.
        targetSdk = 28
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = agyVersion
        ndk { abiFilters += "arm64-v8a" }
        buildConfigField("String", "GITHUB_REPO", "\"$ghRepo\"")
        buildConfigField("String", "AGY_VERSION", "\"$agyVersion\"")
    }

    buildFeatures { buildConfig = true }

    signingConfigs {
        create("ci") {
            val ks = System.getenv("KEYSTORE_PATH")
            if (ks != null) {
                storeFile = file(ks)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (System.getenv("KEYSTORE_PATH") != null) {
                signingConfig = signingConfigs.getByName("ci")
            } else {
                signingConfig = signingConfigs.getByName("debug")
            }
        }
    }

    packaging { jniLibs { useLegacyPackaging = true } }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("com.github.termux.termux-app:terminal-view:v0.118.0")
    implementation("com.github.termux.termux-app:terminal-emulator:v0.118.0")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("androidx.core:core-ktx:1.13.1")
}
