# PSK Video Player R8/ProGuard rules
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

# Enum preservation for DataStore enumValueOf / Room AspectRatioMode.valueOf
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Entry points & Android components instantiated by system / Hilt
-keep class com.psk.videoplayer.PskApplication { *; }
-keep class com.psk.videoplayer.MainActivity { *; }
-keep class com.psk.videoplayer.feature.player.PlayerActivity { *; }
-keep class com.psk.videoplayer.playback.service.PskMediaSessionService { *; }
-keep class com.psk.videoplayer.feature.widgets.ContinueWatchingWidgetProvider { *; }
-keep class com.psk.videoplayer.data.scanner.LibraryScanWorker { *; }

# Dagger / Hilt & AssistedInject / WorkManager
-keepclassmembers class * {
    @javax.inject.* *;
}
-keep @dagger.hilt.android.lifecycle.HiltViewModel class * { *; }
-keep @androidx.hilt.work.HiltWorker class * { *; }
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keepclassmembers class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-dontwarn dagger.hilt.**

# Media3 / ExoPlayer, OpenGL ES VR renderer, Equalizer & VideoTrimmer
-keep class androidx.media3.** { *; }
-keep class com.psk.videoplayer.playback.engine.** { *; }
-keep class com.psk.videoplayer.core.trimmer.** { *; }
-keep class * implements android.opengl.GLSurfaceView$Renderer { *; }
-keep class android.media.audiofx.** { *; }
-keep class androidx.media3.ui.PlayerView { *; }
-keep class androidx.mediarouter.** { *; }
-dontwarn androidx.media3.**
-dontwarn androidx.mediarouter.**

# Room
-keep class * extends androidx.room.RoomDatabase
-keep class * extends androidx.room.RoomDatabase$Callback
-keep @androidx.room.Dao interface * { *; }
-keep @androidx.room.Entity class * { *; }
-dontwarn androidx.room.paging.**

# Coil VideoFrameDecoder & Biometric
-keep class coil.decode.VideoFrameDecoder { *; }
-keep class androidx.biometric.** { *; }

# Kotlinx Serialization
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.psk.videoplayer.**$$serializer { *; }
-keepclassmembers class com.psk.videoplayer.** {
    *** Companion;
}

# OkHttp & optional TLS/logging providers
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn org.slf4j.**
-dontwarn javax.annotation.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
