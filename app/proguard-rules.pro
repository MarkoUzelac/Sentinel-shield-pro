# Sentinel Shield PRO — R8 / ProGuard production rules
# Reference pattern (privacy-hardening-apk): keep line numbers and WorkManager workers.
# This app also keeps Room, Moshi, Retrofit, WireGuard, and reflection entry points.

# Preserve line numbers for crash diagnostics while obfuscating source file names
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod
-renamesourcefileattribute SourceFile
-keepattributes Exceptions

# Preserve Kotlin reflection metadata and enum methods
-keep class kotlin.Metadata { *; }
-keepclassmembers class * {
    @kotlin.Metadata <fields>;
}
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Preserve AndroidViewModel constructors used by ViewModelProvider reflection
-keepclassmembers class * extends androidx.lifecycle.AndroidViewModel {
    public <init>(android.app.Application);
}
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    public <init>(...);
}

# Domain models and Compose state holders touched by reflection or serialization
-keep class com.aistudio.sentinelshield.prosec.model.** { *; }
-keep class com.aistudio.sentinelshield.prosec.viewmodel.** { *; }
-keepclassmembers class com.aistudio.sentinelshield.prosec.viewmodel.RadarObservation { *; }
-keepclassmembers class com.aistudio.sentinelshield.prosec.viewmodel.MapLayerSettings { *; }

# Jetpack Compose ships consumer rules. Keep default-parameter markers and do not
# warn on optional Compose tooling references that R8 traces through the compiler.
-keepclassmembers class * {
    @androidx.compose.runtime.Composable <methods>;
}
-dontwarn androidx.compose.**

# Foreground services and WorkManager workers instantiated by class name
-keep class com.aistudio.sentinelshield.prosec.telemetry.CellTelemetryService { *; }
-keep class com.aistudio.sentinelshield.prosec.telemetry.RfBandScannerService { *; }
-keep class * extends androidx.work.ListenableWorker { <init>(...); }
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends android.app.Service { *; }

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.flow.**

# Retrofit
-dontwarn retrofit2.**
-dontwarn okhttp3.**
-dontwarn okio.**
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keepclasseswithmembers class * {
    @retrofit2.http.* <methods>;
}
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}

# Moshi (reflection runtime and KSP-generated adapters)
-keep class com.squareup.moshi.** { *; }
-keep class **JsonAdapter { *; }
-keepclassmembers class * {
    @com.squareup.moshi.JsonClass <methods>;
    @com.squareup.moshi.FromJson <methods>;
    @com.squareup.moshi.ToJson <methods>;
}
-keepclasseswithmembers class * {
    @com.squareup.moshi.* <methods>;
}
-keep class * extends com.squareup.moshi.JsonAdapter { *; }
-dontwarn com.squareup.moshi.**

# Room entities, DAOs, and generated implementations
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep class com.aistudio.sentinelshield.prosec.data.local.** { *; }
-dontwarn androidx.room.paging.**

# Google Play Services Location
-keep class com.google.android.gms.location.** { *; }
-dontwarn com.google.android.gms.**

# MapLibre Native Android SDK
-keep class org.maplibre.** { *; }
-dontwarn org.maplibre.**

# WireGuard Android tunnel (GoBackend JNI and config parsers)
-keep class com.wireguard.** { *; }
-keep class org.wireguard.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
-dontwarn com.wireguard.**
-dontwarn org.wireguard.**

# Strip verbose, debug, and info logs in release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
