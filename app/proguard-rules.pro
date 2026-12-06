# Sentinel Shield PRO — R8 / ProGuard Production Rules

# Preserve line numbers for crash diagnostics while obfuscating source file names
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod
-renamesourcefileattribute SourceFile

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

# Preserve Sentinel Shield domain evidence models and telemetry data classes
-keep class com.example.model.** { *; }
-keepclassmembers class com.example.viewmodel.RadarObservation { *; }
-keepclassmembers class com.example.viewmodel.MapLayerSettings { *; }

# Preserve Foreground Service & WorkManager Workers instantiated by system reflection
-keep class com.example.telemetry.CellTelemetryService { *; }
-keep class com.example.telemetry.RfBandScannerService { *; }
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends android.app.Service { *; }

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.flow.**

# Retrofit / OkHttp / Moshi
-dontwarn retrofit2.**
-keepattributes Exceptions
-keepclasseswithmembers class * {
    @retrofit2.http.* <methods>;
}
-keep class com.squareup.moshi.** { *; }
-keepclasseswithmembers class * {
    @com.squareup.moshi.* <methods>;
}

# Room Database
-keep class * extends androidx.room.RoomDatabase
-keep class com.example.persistence.** { *; }
-keep class com.example.data.local.** { *; }
-dontwarn androidx.room.paging.**

# Google Play Services Location
-keep class com.google.android.gms.location.** { *; }
-dontwarn com.google.android.gms.**

# MapLibre Native Android SDK
-keep class org.maplibre.** { *; }
-dontwarn org.maplibre.**

# WireGuard Android Tunnel (GoBackend JNI)
-keep class com.wireguard.** { *; }
-dontwarn com.wireguard.**

# Strip verbose, debug, and info logs in release builds for security and performance
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
