// SPDX-FileCopyrightText: 2026 LjL
// SPDX-License-Identifier: GPL-3.0-or-later

import java.time.LocalDateTime
import java.time.ZoneOffset

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Release signing (guide: LjLies/Android-Development). The keystore and its password never go
// in the repository: Gradle takes them from ~/.gradle/gradle.properties (releaseStoreFile,
// releaseStorePassword, optional releaseKeyAlias) or, on CI, from environment variables
// (RELEASE_STORE_FILE, RELEASE_STORE_PASSWORD, RELEASE_KEY_ALIAS). Without them, release builds
// come out unsigned.
fun signingSetting(property: String, variable: String): String? =
    (providers.gradleProperty(property).orNull ?: providers.environmentVariable(variable).orNull)
        ?.takeIf { it.isNotBlank() }

val releaseStoreFile = signingSetting("releaseStoreFile", "RELEASE_STORE_FILE")
    ?.let { if (it.startsWith("~/")) System.getProperty("user.home") + it.substring(1) else it }

android {
    namespace = "io.github.ljlies.textremote"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "io.github.ljlies.textremote"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0-beta1"
        buildConfigField("String", "SOURCE_URL", "\"https://github.com/LjLies/TextRemote\"")
    }

    // Only the app's own languages, so library texts match the rest of the app
    androidResources {
        localeFilters += listOf("en", "it")
    }

    signingConfigs {
        // Debug builds are signed with the key in the repository, so debug APKs built anywhere (here,
        // on CI, on another machine) update each other. It's the standard throwaway debug key
        // (password "android"), not a secret.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (releaseStoreFile != null) {
            create("release") {
                storeFile = file(releaseStoreFile)
                storePassword = signingSetting("releaseStorePassword", "RELEASE_STORE_PASSWORD")
                keyAlias = signingSetting("releaseKeyAlias", "RELEASE_KEY_ALIAS") ?: "release"
                // PKCS12 keystores (keytool's default) use one password for the store and the key
                keyPassword = storePassword
            }
        }
    }

    buildTypes {
        // Debug builds say when they were built (Settings → About), to tell them apart
        debug {
            buildConfigField("String", "BUILD_STAMP",
                "\"" + LocalDateTime.now(ZoneOffset.UTC).withNano(0).toString().replace('T', ' ') + " UTC\"")
        }
        release {
            buildConfigField("String", "BUILD_STAMP", "\"\"")
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // F-Droid: no Google-encrypted dependency metadata blob in the APK signing block.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    lint {
        abortOnError = false
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { test ->
                // Robolectric downloads Android framework jars from Maven Central by itself; this
                // optional Gradle property points it at a mirror (e.g. when Central rate-limits)
                providers.gradleProperty("robolectricRepoUrl").orNull?.let {
                    test.systemProperty("robolectric.dependency.repo.url", it)
                }
                // -Pscreenshots=DIR renders the screens to PNGs (ScreenshotTest)
                providers.gradleProperty("screenshots").orNull?.let { test.systemProperty("screenshots", it) }
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // All Apache-2.0. No Google Play Services anywhere.
    val composeBom = platform("androidx.compose:compose-bom:2026.11.01")
    implementation(composeBom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-process:2.11.1")
    // App lock with fingerprint/face: AOSP's BiometricPrompt, no Play Services
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.10.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
