import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.ipatool.gui"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.ipatool.gui"
        minSdk = 24
        targetSdk = 35
        versionCode = 10
        versionName = "0.9.0"

        ndk {
            abiFilters += "arm64-v8a"
        }

        packaging {
            jniLibs {
                // Extract libgojni.so and libunicorn.so to nativeLibraryDir so
                // the app can dlopen libunicorn.so at a known path.
                useLegacyPackaging = true
            }
        }
    }

    signingConfigs {
        // Fixed key so each new APK installs over the old app as an update.
        // scripts/build-android.sh decodes android/ipatool-keystore.b64 to
        // android/app/ipatool.jks before Gradle runs.
        create("stable") {
            storeFile = file("ipatool.jks")
            storePassword = System.getenv("IPATOOL_KEYSTORE_PASSWORD") ?: "ipatool"
            keyAlias = "ipatool"
            keyPassword = System.getenv("IPATOOL_KEY_PASSWORD") ?: "ipatool"
        }
    }

    buildTypes {
        getByName("debug") {
            if (file("ipatool.jks").exists()) {
                signingConfig = signingConfigs.getByName("stable")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    implementation(files("libs/ipatool.aar"))

    implementation(platform("androidx.compose:compose-bom:2026.11.01"))
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("io.coil-kt.coil3:coil-compose:3.7.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.7.0")
}
