plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

fun prop(name: String): String = (project.findProperty(name) as String?)?.trim().orEmpty()

android {
    namespace = "com.inspect4d.planner"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.inspect4d.planner"
        minSdk = 24          // DJI RC Pro Enterprise runs Android 10 (API 29)
        targetSdk = 34
        // Must stay higher than any version already installed, or Android refuses the update
        versionCode = 4
        versionName = "1.2"
    }

    signingConfigs {
        create("inspect4d") {
            storeFile = rootProject.file("keystore/inspect4d.jks")
            storePassword = prop("I4D_STORE_PASSWORD")
            keyAlias = prop("I4D_KEY_ALIAS")
            keyPassword = prop("I4D_KEY_PASSWORD")
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("inspect4d")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("inspect4d")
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

dependencies {
    implementation("androidx.webkit:webkit:1.12.1")
}
