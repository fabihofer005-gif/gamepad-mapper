plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "at.osirislabs.padmapper"
    compileSdk = 35

    defaultConfig {
        applicationId = "at.osirislabs.padmapper"
        minSdk = 26
        targetSdk = 34
        versionCode = 14
        versionName = "0.8.1"
    }

    // Fester Schlüssel, damit neue Versionen über die alte installiert werden können
    signingConfigs {
        create("padmapper") {
            storeFile = file("padmapper.jks")
            storePassword = "padmapper"
            keyAlias = "padmapper"
            keyPassword = "padmapper"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("padmapper")
        }
        debug {
            signingConfig = signingConfigs.getByName("padmapper")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}
