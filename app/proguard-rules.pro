-keepclasseswithmembernames class * {
    native <methods>;
}

-keepclassmembers class com.pocket8.studio.EditorBridge {
    @android.webkit.JavascriptInterface <methods>;
}
