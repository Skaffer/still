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
    compileSdk = 35

    defaultConfig {
        applicationId = "com.sonnenwind.dawnward.watchface"
        minSdk = 33
        targetSdk = 35
        versionCode = 21
        versionName = "1.1.1"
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
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
        debug {
            isMinifyEnabled = false
        }
    }
}
