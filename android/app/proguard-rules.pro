# Keep the JavaScript bridge methods visible to WebView.
-keepclassmembers class com.promusic.android.MainActivity$MusicBridge {
    @android.webkit.JavascriptInterface <methods>;
}
