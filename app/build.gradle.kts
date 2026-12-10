plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

import java.util.Properties

kotlin {
    jvmToolchain(21)
}

/**
 * Release signing, first match wins:
 * 1. CI env vars: VYNIFY_KEYSTORE_FILE, VYNIFY_KEYSTORE_PASSWORD, VYNIFY_KEY_ALIAS, VYNIFY_KEY_PASSWORD
 * 2. A properties file (storeFile, storePassword, keyAlias, keyPassword) at
 *    $VYNIFY_KEYSTORE_PROPERTIES or ~/.android-keys/vynify/keystore.properties
 * 3. Otherwise the debug key, so release builds still work on any machine.
 * Keystores and passwords never live in this repo.
 */
data class ReleaseKey(val file: File, val storePassword: String, val alias: String, val keyPassword: String)

fun env(name: String): String? = providers.environmentVariable(name).orNull?.takeIf { it.isNotBlank() }

val releaseKey: ReleaseKey? = run {
    env("VYNIFY_KEYSTORE_FILE")?.let { path ->
        return@run ReleaseKey(
            file(path),
            env("VYNIFY_KEYSTORE_PASSWORD") ?: error("VYNIFY_KEYSTORE_PASSWORD not set"),
            env("VYNIFY_KEY_ALIAS") ?: error("VYNIFY_KEY_ALIAS not set"),
            env("VYNIFY_KEY_PASSWORD") ?: error("VYNIFY_KEY_PASSWORD not set"),
        )
    }
    val propsFile = file(
        env("VYNIFY_KEYSTORE_PROPERTIES")
            ?: "${System.getProperty("user.home")}/.android-keys/vynify/keystore.properties"
    )
    if (!propsFile.isFile) return@run null
    val p = Properties().apply { propsFile.inputStream().use(::load) }
    ReleaseKey(
        file(p.getProperty("storeFile")),
        p.getProperty("storePassword"),
        p.getProperty("keyAlias"),
        p.getProperty("keyPassword"),
    )
}

android {
    namespace = "com.vynify.app"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.vynify.app"
        minSdk = 29
        targetSdk = 37
        // CI passes increasing values so each build installs as an update
        versionCode = env("VYNIFY_VERSION_CODE")?.toInt() ?: 1
        versionName = env("VYNIFY_VERSION_NAME") ?: "1.0.0-dev"
    }

    signingConfigs {
        if (releaseKey != null) {
            create("release") {
                storeFile = releaseKey.file
                storePassword = releaseKey.storePassword
                keyAlias = releaseKey.alias
                keyPassword = releaseKey.keyPassword
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName(if (releaseKey != null) "release" else "debug")
        }
    }

    compileOptions {
        // The extractor relies on newer java.* APIs
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf("META-INF/README.md", "META-INF/CHANGES", "META-INF/COPYRIGHT")
        }
    }
}

dependencies {
    coreLibraryDesugaring(libs.android.desugar)

    // Engine
    implementation(libs.extractor)
    implementation(libs.nanojson)
    implementation(libs.okhttp)
    implementation(libs.okhttp.brotli)
    implementation(libs.androidx.webkit)
    implementation(libs.rxjava)
    implementation(libs.rxandroid)

    // Playback
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.dash)
    implementation(libs.media3.session)

    // UI
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.guava)

    testImplementation(libs.junit)
}
