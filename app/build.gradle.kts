plugins {
    id("com.android.application")
}

android {
    namespace = "com.redtermapp"
    compileSdk = 37

    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        applicationId = "com.redtermapp"
        minSdk = 24
        targetSdk = 37
        versionCode = 11
        versionName = "2.7.0"
    }

    signingConfigs {
        create("release") {
            storeFile = file("redterm-release.jks")
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = System.getenv("KEY_ALIAS")
            keyPassword = System.getenv("KEY_PASSWORD")
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            val hasReleaseKey = System.getenv("KEYSTORE_PASSWORD") != null
            if (hasReleaseKey) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }

    lint {
        // The build is lint-clean, so let lint gate it rather than only warn.
        abortOnError = true
        warningsAsErrors = false
        checkDependencies = true
        // UseKtx is a false positive on Bitmap.createBitmap (the GIF exporter's
        // only use of it): there is no KTX equivalent for that static factory,
        // so the rule just manufactures a warning it cannot actually be fixed.
        disable += "UseKtx"
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.work:work-runtime:2.12.0")
    implementation("androidx.lifecycle:lifecycle-service:2.11.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.11.1")
    implementation("androidx.activity:activity-ktx:1.13.0")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("androidx.exifinterface:exifinterface:1.4.2")
    implementation("com.google.android.material:material:1.14.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.2")
    implementation("androidx.preference:preference-ktx:1.2.1")
    implementation("androidx.viewpager2:viewpager2:1.1.0")

    implementation("org.apache.commons:commons-compress:1.28.0")
    implementation("org.tukaani:xz:1.12")

    implementation("com.github.termux.termux-app:terminal-emulator:v0.118.3")
    implementation("com.github.termux.termux-app:terminal-view:v0.118.3")
    implementation("com.github.anrwatchdog:anrwatchdog:1.4.0")

    testImplementation("junit:junit:4.13.2")
    // The android.jar that unit tests compile against ships org.json as stubs whose
    // methods throw, so anything that serialises JSON fails at runtime with a bare
    // RuntimeException and no message. These are the keys and the session
    // descriptors, which cannot be exercised without it.
    testImplementation("org.json:json:20260814")
}

// AGP 9 adds `unified-test-platform-*` configurations (Google Testing Platform)
// automatically; its core pulls io.opencensus (a telemetry library) transitively.
// The app does not use that platform — the exclusion keeps the dependency graph
// (and F-Droid's scanner, which resolves every configuration) free of a tracker
// the APK never contains.
configurations.all {
    exclude(group = "io.opencensus", module = "opencensus-api")
    exclude(group = "io.opencensus", module = "opencensus-proto")
}
