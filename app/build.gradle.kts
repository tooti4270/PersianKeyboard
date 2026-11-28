plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "ir.keyboard.persian"
    compileSdk = 35

    defaultConfig {
        applicationId = "ir.keyboard.persian"
        minSdk = 24
        targetSdk = 35
        // CI passes -PappVersionCode=<run number> so every published build is
        // strictly newer than the last; local builds stay at 1.
        versionCode = (project.findProperty("appVersionCode") as String?)?.toIntOrNull() ?: 1
        versionName = (project.findProperty("appVersionName") as String?) ?: "1.0"
    }

    signingConfigs {
        create("fixed") {
            storeFile = rootProject.file("keystore/persiankb.p12")
            storePassword = "persiankb"
            keyAlias = "persiankb"
            keyPassword = "persiankb"
            storeType = "PKCS12"
        }
    }

    buildTypes {
        debug {
            // Fixed key so every build installs over the previous one.
            signingConfig = signingConfigs.getByName("fixed")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("fixed")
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
    implementation("androidx.core:core:1.12.0")
}
