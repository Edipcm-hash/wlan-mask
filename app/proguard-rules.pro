# Aegis Tunnel - keep the app's own model classes (reflection-free, but safe defaults).
-keep class io.aegis.tunnel.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
