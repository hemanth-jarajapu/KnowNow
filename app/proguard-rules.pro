# Keep reflection metadata used by Retrofit and Room-generated code.
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# Kotlin coroutines warnings are harmless.
-dontwarn org.jetbrains.**

# Retrofit service interfaces are created reflectively from their annotations.
-keep,allowobfuscation interface com.passion.knownow.data.network.GitHubApi
-keep,allowobfuscation interface com.passion.knownow.data.network.RawApi
-keepclasseswithmembers,allowobfuscation class * {
    @retrofit2.http.* <methods>;
}

# WorkManager instantiates the worker by class name.
-keep class com.passion.knownow.data.work.DownloadWorker {
    <init>(android.content.Context, androidx.work.WorkerParameters);
}
