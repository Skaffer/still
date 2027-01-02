plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.still.theme.watchtemplate"
    compileSdk = 36

    defaultConfig {
        applicationId = "ca.sonnenwind.dawnward.watchfacepush.sync"
        minSdk = 34
        targetSdk = 36
        versionCode = 3
        versionName = "2.2.5"
    }

    buildFeatures {
        buildConfig = false
    }

    buildTypes {
        release {
            // Pure XML Watch Face Format (WFF v2) — R8 strips stub R.class so zero .dex files remain.
            // Signed on-device by WatchFaceApkBuilder using dedicated watch_push.p12.
            isMinifyEnabled = true
            isShrinkResources = false
        }
        debug {
            isMinifyEnabled = false
        }
    }
}
