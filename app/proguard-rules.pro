# Keep line numbers for crash reports; strip everything else that is not reachable.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# OkHttp probes optional TLS providers at runtime; their absence is normal.
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
