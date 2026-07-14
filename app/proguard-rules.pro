# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }

# JSON (org.json)
-keep class org.json.** { *; }

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# Kotlin Serialization (if added later)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

# App data models
-keep class com.topistudios.englishcompanion.ChatMessage { *; }
-keep class com.topistudios.englishcompanion.AppUiState { *; }

# Preserve BuildConfig
-keep class com.topistudios.englishcompanion.BuildConfig { *; }
