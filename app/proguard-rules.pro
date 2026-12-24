# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# Firestore maps these data classes through reflection. Their field names must
# remain stable in minified builds.
-keep class com.example.travelmate.domain.model.** { *; }

# Retrofit reads method and parameter annotations at runtime.
-keepattributes Signature,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault

# Room 2.6.1 uses reflection for both AppDatabase and WorkManager's database.
# R8 full mode requires the no-argument constructor to be kept explicitly.
-keep class * extends androidx.room.RoomDatabase { void <init>(); }

# Firebase and ML Kit instantiate registrars declared in AndroidManifest metadata.
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    public <init>();
}

# Ktor may reference SLF4J's optional JVM logger binder. Android does not ship it.
-dontwarn org.slf4j.impl.StaticLoggerBinder
