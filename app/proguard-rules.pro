# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.SerializationKt
-keep,includedescriptorclasses class com.example.domonapperfect.**$$serializer { *; }
-keepclassmembers class com.example.domonapperfect.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.domonapperfect.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep @kotlinx.serialization.Serializable class com.example.domonapperfect.** { *; }
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keepclassmembers class kotlinx.serialization.json.** { *; }

# Retrofit & OkHttp
-keepattributes Signature, Exceptions
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn okhttp3.**
-dontwarn okio.**

# WebRTC & Linphone
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**
-keep class org.linphone.** { *; }
-dontwarn org.linphone.**
