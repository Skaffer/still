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
-keep class com.still.theme.platform.PhoneWearSyncService { *; }
-keep class com.still.theme.platform.WatchSyncWorker { *; }

# Keep Watch Face Push validator, Xerces XML Schema 1.1 & XML APIs matching Android bootclasspath
-keep class com.google.android.wearable.watchface.validator.** { *; }
-keep class org.apache.xerces.** { *; }
-keep class org.apache.xml.** { *; }
-keep class org.apache.xmlcommons.** { *; }
-keep class org.eclipse.wst.xml.xpath2.** { *; }
-keep class org.w3c.** { *; }
-keep class org.xml.** { *; }
-keep class javax.xml.** { *; }

# Optional JVM-only annotation processor / XPath2 classes pulled in by validator-push-android
-dontwarn javax.lang.model.**
-dontwarn org.eclipse.wst.xml.xpath2.**
-dontwarn com.google.auto.value.**
-dontwarn autovalue.shaded.**
-dontwarn org.w3c.dom.DOMImplementationSourceList
-dontwarn org.xml.sax.driver
-dontwarn org.apache.xml.resolver.**
