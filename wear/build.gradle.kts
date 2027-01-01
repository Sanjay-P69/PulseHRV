plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.roborazzi)
}

android {
    // Beat filter and breathing estimator shared by phone and watch (plain Kotlin, no Android).
    sourceSets { getByName("main") { kotlin.srcDir("../shared/hrv") } }

    namespace = "com.pulsehrv.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.sanjay.pulsehrv"
        minSdk = 30
        targetSdk = 35
        versionCode = 10012 // always the phone's plus 10000
        versionName = "1.4.0"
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

    buildFeatures {
        compose = true
    }

    // Screenshot tests need app resources under Robolectric.
    testOptions { unitTests.isIncludeAndroidResources = true }
}

// Watch screen pictures for PR comments (never committed); see .github/workflows/build-apk.yml.
roborazzi { outputDir.set(file("build/screenshots")) }

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.wear.compose.material)
    implementation(libs.androidx.wear.compose.foundation)
    implementation(libs.play.services.wearable)
    implementation(libs.google.gson)
    // Tile and complication (latest Energy score, one-tap reading)
    implementation(libs.androidx.wear.tiles)
    implementation(libs.androidx.wear.protolayout)
    implementation(libs.androidx.wear.complications.data.source.ktx)
    implementation(libs.androidx.wear.complications.data.source)
    implementation(libs.androidx.wear.complications.data)
    implementation(libs.guava)
    implementation(libs.androidx.wear.ongoing)

    // Samsung Health Sensor SDK (provides IBI + ibiStatus). Download the AAR from the Samsung
    // Developer site and place it in wear/libs/ (e.g. samsung-health-sensor-api-1.4.1.aar).
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.aar"))))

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
