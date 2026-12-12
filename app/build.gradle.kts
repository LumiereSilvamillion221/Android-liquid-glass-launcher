plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.liquidos.launcher"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.liquidos.launcher"
        minSdk = 29          // Android 10
        targetSdk = 29       // keep Android 10 behaviour (sideloaded app; see docs/ANDROID10_LIMITATIONS.md)
        versionCode = 1
        versionName = "0.1.0"
    }

    // Release signing: uses LIQUID_KEYSTORE* env vars if present, otherwise the debug key
    // (installable, but NOT suitable for Play Store distribution).
    val ks = System.getenv("LIQUID_KEYSTORE")
    signingConfigs {
        if (ks != null && file(ks).exists()) {
            create("release") {
                storeFile = file(ks)
                storePassword = System.getenv("LIQUID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("LIQUID_KEY_ALIAS")
                keyPassword = System.getenv("LIQUID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation(project(":controlcenter"))   // brings :glass transitively
}
// Deliberately no third-party or AndroidX dependencies: the whole UI is framework Views + Canvas.
