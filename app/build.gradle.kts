plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

fun prop(name: String): String = (project.findProperty(name) as String?)?.trim().orEmpty()

val msdkVersion = "5.20.1"

android {
    namespace = "com.inspect4d.planner"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.inspect4d.planner"
        minSdk = 24
        targetSdk = 34
        versionCode = 2
        versionName = "2.0"
        manifestPlaceholders["API_KEY"] = prop("DJI_API_KEY")
        ndk {
            abiFilters += "arm64-v8a"   // DJI SDK ships arm64 only; the RC Pro Enterprise is arm64
        }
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
        freeCompilerArgs += listOf("-Xjvm-default=all")   // as in DJI's samples
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true                     // DJI SDK needs extracted native libs
            keepDebugSymbols += "*/*/*.so"                // DJI's protected libraries must not be stripped
            pickFirsts += listOf("lib/arm64-v8a/libc++_shared.so", "lib/armeabi-v7a/libc++_shared.so")
        }
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

dependencies {
    implementation("androidx.webkit:webkit:1.12.1")

    // DJI Mobile SDK v5 (Mavic 3 Enterprise on DJI RC Pro Enterprise)
    implementation("com.dji:dji-sdk-v5-aircraft:$msdkVersion")
    compileOnly("com.dji:dji-sdk-v5-aircraft-provided:$msdkVersion")
    runtimeOnly("com.dji:dji-sdk-v5-networkImp:$msdkVersion")
}
