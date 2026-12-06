import com.android.build.api.variant.FilterConfiguration

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// CI passes VERSION_CODE (whole minutes since the Unix epoch) and VERSION_NAME.
// Local builds fall back to 1 / "dev" and the debug key.
val ciVersionCode = providers.environmentVariable("VERSION_CODE").map(String::toInt)
val ciVersionName = providers.environmentVariable("VERSION_NAME")
val releaseKeystore = providers.environmentVariable("KEYSTORE_FILE").orNull

// Last digit of every versionCode. The universal APK is 0, so any per-ABI APK of the same build
// is newer than it, and every APK of a later build (one minute or more later) is newer still.
val abiDigits = mapOf("armeabi-v7a" to 1, "arm64-v8a" to 2, "x86" to 3, "x86_64" to 4)

android {
    namespace = "com.github.kusl.seal"
    compileSdk {
        // Compose 1.13 needs the 37.1 minor SDK at compile time; targetSdk stays 37.
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.github.kusl.seal"
        minSdk {
            version = release(26)
        }
        targetSdk {
            version = release(37)
        }
        versionCode = 1
        versionName = "dev"

        // A DSN only allows sending events, so it is safe to commit. Debug builds never use it.
        buildConfigField(
            "String",
            "SENTRY_DSN",
            "\"https://765791294bb0c81b06d4784a8913ba1c@o4511444968079360.ingest.de.sentry.io/4511529508995152\"",
        )
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = providers.environmentVariable("KEYSTORE_PASSWORD").get()
                keyAlias = providers.environmentVariable("KEY_ALIAS").get()
                keyPassword = providers.environmentVariable("KEY_PASSWORD").get()
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
        getByName("debug") {
            applicationIdSuffix = ".debug"
            resValue("string", "app_name", "Seal Debug")
        }
    }

    // yt-dlp runs on a bundled Python, FFmpeg and aria2c for every ABI, so one APK per ABI keeps
    // downloads small. The universal APK is for people who don't know which one they need.
    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            isUniversalApk = true
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        jniLibs {
            // youtubedl-android unpacks libpython.zip.so and friends from the native library
            // directory at runtime, so native libraries must be extracted on install. This also
            // writes android:extractNativeLibs="true" into the merged manifest.
            useLegacyPackaging = true
            // Those *.zip.so files are zip archives, not ELF files: don't try to strip them.
            keepDebugSymbols += "**/*.zip.so"
        }
    }

    // The dependency metadata block is encrypted for Google Play; nothing else can read it.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            val abi = output.filters
                .find { it.filterType == FilterConfiguration.FilterType.ABI }
                ?.identifier
            val digit = abiDigits[abi] ?: 0
            output.versionCode.set(ciVersionCode.map { it * 10 + digit }.orElse(1))
            output.versionName.set(ciVersionName.orElse("dev"))
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.documentfile)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.youtubedl.library)
    implementation(libs.youtubedl.ffmpeg)
    implementation(libs.youtubedl.aria2c)
    implementation(libs.sentry.android.core)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
