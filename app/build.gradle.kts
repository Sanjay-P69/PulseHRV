plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.roborazzi)
}

android {
    // Beat filter and breathing estimator shared by phone and watch (plain Kotlin, no Android).
    sourceSets { getByName("main") { kotlin.srcDir("../shared/hrv") } }

    namespace = "com.pulsehrv.app.mobile"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.sanjay.pulsehrv"
        minSdk = 26
        targetSdk = 36
        versionCode = 12 // the watch is always this plus 10000
        versionName = "1.4.0"
    }

    // Keys come from the environment (CI secrets); no key or password is ever in the repository.
    signingConfigs {
        // Debug: the owner's own key, so a CI-built APK installs over the app already on the phone.
        providers.environmentVariable("DEBUG_KEYSTORE_PATH").orNull?.let { path ->
            getByName("debug") { storeFile = file(path) }
        }
        // Release: the Play upload key. Without it the release build is left unsigned.
        providers.environmentVariable("UPLOAD_KEYSTORE_PATH").orNull?.let { path ->
            create("upload") {
                storeFile = file(path)
                storePassword = providers.environmentVariable("UPLOAD_STORE_PASSWORD").get()
                keyAlias = providers.environmentVariable("UPLOAD_KEY_ALIAS").get()
                keyPassword = providers.environmentVariable("UPLOAD_KEY_PASSWORD").get()
            }
        }
    }

    // Leaves out the dependency list AGP encrypts with a random key, which differs on every build.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = true
    }

    buildTypes {
        // The debug build with unused library code removed (debug key, so it installs over the app).
        create("share") {
            initWith(getByName("debug"))
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "share-rules.pro")
            matchingFallbacks += "debug"
        }
        release {
            signingConfig = signingConfigs.findByName("upload")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    // The share build is the GitHub version too, so it has the Fitify import like the debug build. Release has none.
    sourceSets { getByName("share") { manifest.srcFile("src/debug/AndroidManifest.xml"); res.srcDir("src/debug/res") } }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    // Screenshot tests need app resources (fonts, strings) under Robolectric.
    testOptions { unitTests.isIncludeAndroidResources = true }
}

// Screenshots are written here and never committed (see .gitignore); CI records the
// base branch and the PR in the same run and compares them.
roborazzi { outputDir.set(file("build/screenshots")) }

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.health.connect)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.play.services.wearable)
    implementation(libs.play.services.auth)
    implementation(libs.google.gson)
    implementation(libs.polar.ble.sdk)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
