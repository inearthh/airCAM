# Keep WebView JavaScript bridge methods
-keepclassmembers class com.zoncam.camera.ui.compress.ZonAndroidBridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes JavascriptInterface

# Keep Navigation3 @Serializable routes
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keep class com.zoncam.camera.*Route { *; }
-keepclasseswithmembers class com.zoncam.camera.*Route$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}
