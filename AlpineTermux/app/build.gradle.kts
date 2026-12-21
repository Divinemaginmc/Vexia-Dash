plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.vexia.alpineterm"
    compileSdk = 34

    defaultConfig {
        applicationId = "dev.vexia.alpineterm"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"

        ndk {
            // Only arm64-v8a ships a static proot binary (libproot.so).
            abiFilters += listOf("arm64-v8a")
        }
    }

    // Extract native libs at install time so libproot.so lands in
    // applicationInfo.nativeLibraryDir, where it can be executed. This
    // bypasses the Android 10+ W^X restriction that blocks executing
    // files from the app's data directory.
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
    implementation("com.termux.termux-app:terminal-view:0.118.0")
    implementation("org.apache.commons:commons-compress:1.26.1")
    implementation("com.google.guava:listenablefuture:9999.0-empty-to-avoid-conflict-with-guava")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
}
