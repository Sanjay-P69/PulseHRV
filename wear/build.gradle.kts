plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    // Beat filter and breathing estimator shared by phone and watch (plain Kotlin, no Android).
    sourceSets { getByName("main") { kotlin.srcDir("../shared/hrv") } }

    namespace = "com.pulsehrv.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.pulsehrv.app"
        minSdk = 30
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"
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
}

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
}
