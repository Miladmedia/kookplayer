# ---- Kook Player (ir.miladmedia.fdplayer) R8 rules ----

# Keep the app's own model/data classes used by Room & serialization
-keep class ir.miladmedia.fdplayer.domain.model.** { *; }
-keep class ir.miladmedia.fdplayer.data.local.** { *; }

# Room
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-dontwarn androidx.room.paging.**

# Hilt / Dagger
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }
-keep class * extends dagger.hilt.android.internal.managers.ViewComponentManager$FragmentContextWrapper { *; }
-dontwarn dagger.hilt.**

# Media3 / ExoPlayer
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# Kotlin coroutines
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }
-dontwarn kotlinx.coroutines.**

# Jsoup / OkHttp
-dontwarn org.jsoup.**
-dontwarn okhttp3.**
-dontwarn okio.**

# Keep enum values used reflectively
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep view binding / parcelled state
-keep class * implements android.os.Parcelable {
    public static final android.os.Parcelable$Creator *;
}
