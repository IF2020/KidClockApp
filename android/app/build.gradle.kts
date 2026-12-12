plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Release signing comes from environment variables (GitHub secrets in CI, or your shell locally),
// so no keystore or password is ever committed. Without them the release build is unsigned.
val keystorePath: String? = System.getenv("MOONRISE_KEYSTORE_PATH")

android {
    namespace = "com.kidclock.moonrise"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.kidclock.moonrise"
        minSdk = 26
        targetSdk = 36
        versionCode = (System.getenv("MOONRISE_VERSION_CODE") ?: "1").toInt()
        versionName = "1.0.0"
    }

    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("MOONRISE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("MOONRISE_KEY_ALIAS")
                keyPassword = System.getenv("MOONRISE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystorePath != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = false
    }

    // Keep the download tiny: English only, no unused library translations.
    androidResources {
        localeFilters += listOf("en")
    }

    packaging {
        resources.excludes += listOf("/META-INF/{AL2.0,LGPL2.1}", "DebugProbesKt.bin", "kotlin-tooling-metadata.json")
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.07.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.2")
    // Google Play in-app review prompt (talks to the Play Store app on the device; MoonRise itself has no internet permission).
    implementation("com.google.android.play:review:2.0.2")

    testImplementation("junit:junit:4.13.2")
}
