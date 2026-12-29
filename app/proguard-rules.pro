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

# Keep line numbers for readable Crashlytics stack traces, but hide source file names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Retrofit/Gson models (nested classes under the api package) need their field
# names and structure kept so Gson's reflection-based (de)serialization works.
-keep class com.fekozma.wallpaperchanger.api.** { *; }

# WorkManager instantiates Workers by class name via reflection.
-keep class com.fekozma.wallpaperchanger.jobs.** extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Custom views referenced only from XML layouts need their inflation constructor kept.
-keep class com.fekozma.wallpaperchanger.views.** {
    public <init>(android.content.Context, android.util.AttributeSet);
}

# Navigation Component resolves custom Parcelable argType classes (e.g. DBImage[] in
# nav_graph.xml) via Class.forName at runtime.
-keep class com.fekozma.wallpaperchanger.database.DBImage { *; }