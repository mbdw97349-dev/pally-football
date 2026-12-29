# R8 / ProGuard rules for Play Football 2026

# Keep manifest entry points and Android framework subclasses
-keep class com.pally.playfootball.MainActivity { *; }
-keep class com.pally.playfootball.** extends android.app.Activity { *; }
-keep class com.pally.playfootball.** extends android.view.View { *; }
-keep class * extends android.app.Activity { *; }
-keep class * extends android.view.View { *; }

# Keep WebSocket client library (uses reflection / platform integration)
-keep class org.java_websocket.** { *; }
-dontwarn org.java_websocket.**

# Keep credential/sign-in library entry points
-keep class androidx.credentials.** { *; }
-dontwarn androidx.credentials.**

# Keep annotations and generic signatures used by Kotlin/Android runtime
-keepattributes Signature, *Annotation*, EnclosingMethod, InnerClasses, Exceptions

# Remove android.util.Log calls in release
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
}

# Aggressive optimization/obfuscation
-repackageclasses 'o'
-allowaccessmodification
-optimizationpasses 5
