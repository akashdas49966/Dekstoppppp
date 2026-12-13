-keepattributes *Annotation*,Signature,InnerClasses
-dontwarn androidx.webkit.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.mozilla.geckoview.**

# Keep WebView JS bridge methods for Tampermonkey userscript execution
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Room entities and database constructors
-keep class com.akash.desktopbrowser.data.*Entity { *; }
-keep class com.akash.desktopbrowser.data.BrowserDatabase* { *; }

# WorkManager workers
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
