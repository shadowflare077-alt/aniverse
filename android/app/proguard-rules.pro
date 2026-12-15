# Retrofit + Gson
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keep class com.aniverse.app.data.model.** { *; }
-dontwarn okhttp3.**
-dontwarn retrofit2.**
-keepclasseswithmembers class * {
    @retrofit2.http.* <methods>;
}

# Media3 / ExoPlayer
-dontwarn com.google.android.exoplayer2.**
-dontwarn androidx.media3.**
