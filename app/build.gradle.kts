plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val buildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

android {
    namespace = "am.crossway.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "am.crossway.app"
        minSdk = 26
        targetSdk = 35
        versionCode = buildNumber
        versionName = "1.0.$buildNumber"
    }

    signingConfigs {
        create("release") {
            // the same key every build, so updates install over the old app;
            // its SHA-256 is published in crossway.am/.well-known/assetlinks.json (full-screen site without the address bar)
            storeFile = file("crossway-release.jks")
            storePassword = "crossway26"
            keyAlias = "crossway"
            keyPassword = "crossway26"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    // Trusted Web Activity: crossway.am opens full screen in Chrome, so Google sign-in works as on the site
    implementation("com.google.androidbrowserhelper:androidbrowserhelper:2.5.0")
}
