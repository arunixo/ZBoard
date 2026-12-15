# ZenithBoard keeps the default consumer rules of every library it uses (Hilt, Compose,
# OkHttp, Coil, WorkManager and DataStore all ship their own). These rules add what is
# specific to this codebase, and each entry exists because the class is reached in a way
# R8 cannot see: reflection, or a framework entry point.

# Keep line numbers for crash reports; strip everything else that is not reachable.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# OkHttp probes optional TLS providers at runtime; their absence is normal.
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# WorkManager instantiates workers through reflection; the download worker carries the
# pack metadata in and the installed dictionary out, so its members stay.
-keep class app.zenithboard.packs.PackDownloadWorker { *; }

# The worker reaches the dependency graph through a Hilt entry point interface that is
# only referenced from generated code.
-keep @dagger.hilt.EntryPoint class * { *; }

# Enum values are addressed by name in settings persistence (VoiceProcessingMode,
# OneHandedSide) and in pack manifests; valueOf needs the members kept.
-keepclassmembers enum app.zenithboard.** {
    values();
    valueOf(java.lang.String);
    <fields>;
}

# MiniJson parses by hand (no reflection), but the settings document's data classes are
# constructed field-by-field from maps; keep their constructors so R8 does not merge
# them away under a future optimization pass.
-keepclassmembers class app.zenithboard.settings.UserSettings { <init>(...); }
-keepclassmembers class app.zenithboard.core.translate.** { <init>(...); }

# Voice: the system SpeechRecognizer callback object is registered with the framework
# and invoked from its binder threads.
-keep class app.zenithboard.voice.**$*Listener* { *; }

# Kotlin metadata stays so reflection-based diagnostics (crash reporting) can read
# signatures; a few kilobytes for the whole app.
-keep class kotlin.Metadata { *; }
