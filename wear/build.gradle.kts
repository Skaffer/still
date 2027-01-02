import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}

fun resolveSecret(key: String): String? =
    System.getenv(key)?.takeIf { it.isNotBlank() }
        ?: keystoreProps.getProperty(key)?.takeIf { it.isNotBlank() }

android {
    namespace = "com.still.theme"
    compileSdk = 36

    defaultConfig {
        applicationId = "ca.sonnenwind.dawnward.watchface"
        minSdk = 34
        targetSdk = 36
        versionCode = 40
        versionName = "2.2.5"
    }

    buildFeatures {
        buildConfig = false
    }

    val releaseKeystorePath = resolveSecret("STILL_KEYSTORE_PATH")
    val releaseKeystorePassword = resolveSecret("STILL_KEYSTORE_PASSWORD")
    val releaseKeyAlias = resolveSecret("STILL_KEY_ALIAS")
    val releaseKeyPassword = resolveSecret("STILL_KEY_PASSWORD")

    signingConfigs {
        if (
            releaseKeystorePath != null &&
            releaseKeystorePassword != null &&
            releaseKeyAlias != null &&
            releaseKeyPassword != null &&
            file(releaseKeystorePath).exists()
        ) {
            create("release") {
                storeFile = file(releaseKeystorePath)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            // Pure XML Watch Face Format (WFF v2) — R8 strips generated stub R.class so zero .dex files remain
            isMinifyEnabled = true
            isShrinkResources = false
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
        debug {
            isMinifyEnabled = false
        }
    }
}
