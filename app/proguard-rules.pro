-keepclasseswithmembernames class * {
    native <methods>;
}

-keepclassmembers class com.pixtridge.studio.EditorBridge {
    @android.webkit.JavascriptInterface <methods>;
}
