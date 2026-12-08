plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

fun prop(name: String): String = (project.findProperty(name) as String?)?.trim().orEmpty()

val msdkVersion = "5.21.0"
val djiKey = prop("DJI_API_KEY")

android {
    namespace = "com.inspect4d.planner"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.inspect4d.planner"
        minSdk = 24
        targetSdk = 34
        // Must stay higher than any version already installed, or Android refuses the update
        versionCode = 7
        versionName = "1.5"
        manifestPlaceholders["API_KEY"] = djiKey
        buildConfigField("String", "DJI_KEY_SET", if (djiKey.isEmpty()) "\"no\"" else "\"yes\"")
        ndk {
            abiFilters += "arm64-v8a"   // the DJI SDK ships arm64 only; the RC Pro Enterprise is arm64
        }
    }

    buildFeatures {
        buildConfig = true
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
        freeCompilerArgs += listOf("-Xjvm-default=all")   // as in DJI's sample
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true                      // DJI SDK needs its native libraries extracted
            keepDebugSymbols += "*/*/*.so"                 // and not stripped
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

    // Libraries the DJI SDK needs at runtime but doesn't bring in itself.
    // Same list and versions as DJI's own minimal sample (marked "needed by the SDK" there).
    implementation("com.google.code.gson:gson:2.9.1")
    implementation("io.reactivex.rxjava3:rxandroid:3.0.0")
    implementation("io.reactivex.rxjava3:rxkotlin:3.0.0")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("com.dji:wpmzsdk:1.0.5.2")
    runtimeOnly("io.reactivex.rxjava2:rxjava:2.2.11")
    implementation("androidx.room:room-runtime:2.4.1")
    implementation("androidx.room:room-rxjava3:2.4.1")
    implementation("net.zetetic:sqlcipher-android:4.11.0")
    implementation("org.aspectj:aspectjrt:1.9.6")
    implementation("com.iqiyi.xcrash:xcrash-android-lib:3.1.0")
    implementation("com.squareup.wire:wire-runtime:2.2.0")
    implementation("com.squareup.okio:okio:1.17.2")
    implementation("com.squareup.okhttp3:okhttp:3.14.9")
}
