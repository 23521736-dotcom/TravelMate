# Keep debug symbols and names while still allowing R8 to remove unused code.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable

# Instrumentation libraries share Kotlin runtime classes from the target APK.
-keep class kotlin.** { *; }
