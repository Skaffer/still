# Keep Kotlin Serialization & Room models intact
-keepattributes *Annotation*, Signature
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.still.theme.core.model.**$$serializer { *; }
-keepclassmembers class com.still.theme.core.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.still.theme.core.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.still.theme.core.storage.** { *; }
-keep class com.still.theme.platform.PackageInstallerReceiver { *; }
-keep class com.still.theme.platform.StillLiveWallpaperService { *; }
-keep class com.still.theme.engine.haptics.StillNotificationListenerService { *; }
