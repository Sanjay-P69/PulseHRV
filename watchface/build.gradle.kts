plugins {
    id("com.android.application")
}

android {
    namespace = "com.pulsehrv.watchface"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.pulsehrv.watchface"
        minSdk = 33
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
}
