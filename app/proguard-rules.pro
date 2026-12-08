# Keep Xray-core / gomobile JNI bridges
-keep class libv2ray.** { *; }
-dontwarn libv2ray.**
-keep class go.** { *; }
-dontwarn go.**

# Keep Hyper Khit VPN components, models & Gson serialization signatures
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.hyperkhit.vpn.vpn.HyperKhitVpnService { *; }
-keep class com.hyperkhit.vpn.vpn.HyperKhitTileService { *; }
-keep class com.hyperkhit.vpn.vpn.BootCompletedReceiver { *; }
-keep class com.hyperkhit.vpn.model.** { *; }
-keep class com.hyperkhit.vpn.vpn.TrafficStats { *; }
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Preserve line numbers for readable stack traces
-keepattributes SourceFile,LineNumberTable
