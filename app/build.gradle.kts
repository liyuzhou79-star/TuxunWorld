plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.tuxunworld.android"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.tuxunworld.android"
        minSdk = 26
        targetSdk = 35
        versionCode = 154
        versionName = "6.3.0"

        // Native C++ UI (HUD + main menu). arm64 only, matching the
        // target devices; the Kotlin HUD remains as a fallback.
        ndk {
            abiFilters += "arm64-v8a"
        }
        externalNativeBuild {
            cmake {
                cppFlags += "-std=c++17"
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
        }
    }

    // Pinned signing for every build: the keystore committed at
    // tools/test-signing.keystore is a throwaway TEST key (alias
    // "tuxuntest"). Pinning it explicitly means every CI build is
    // signed with the same certificate, so versions can always be
    // installed over each other. The CI workflow asserts the built
    // APK's certificate SHA-256 against this key's fingerprint.
    signingConfigs {
        create("testPin") {
            storeFile = rootProject.file("tools/test-signing.keystore")
            storePassword = "tuxunqr"
            keyAlias = "tuxuntest"
            keyPassword = "tuxunqr"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("testPin")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("testPin")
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
    testImplementation("junit:junit:4.13.2")
}

tasks.withType<Test> {
    testLogging {
        showStandardStreams = true
    }
}
