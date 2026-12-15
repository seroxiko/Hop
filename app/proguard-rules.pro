# Keep Xposed / LSPosed module entry point
-keep class dev.hop.gps.HopModule { *; }
-dontwarn de.robv.android.xposed.**

# MapLibre Native JNI callbacks
-keep class org.maplibre.android.** { *; }
-dontwarn org.maplibre.android.**

# OkHttp optional platform classes
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
