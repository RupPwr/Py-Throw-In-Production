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

# ProGuard Rules
# Location: app/proguard-rules.pro

# Ignore unresolved classes warnings

# ============================================
# 1. CHAQUOPY (PYTHON RUNTIME) RULES
# ============================================
-keep class com.chaquo.python.** { *; }
-keep class com.chaquo.python.PyObject { *; }
-dontwarn com.chaquo.python.**

# Python native libraries
-keepclasseswithmembernames class * {
    native <methods>;
}

# ============================================
# 2. APP SOURCE CODE
# ============================================
-keep class com.pythrow.arm.** { *; }
-keep class com.pythrow.arm.utils.TerminalOutputCallback { *; }
-keep class com.termux.** { *; }
-dontwarn com.termux.**

# ============================================
# 3. ANDROID FRAMEWORK (DEFAULT)
# ============================================
-keep public class * extends android.app.Activity
-keep public class * extends android.app.Service
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.content.ContentProvider
-keep public class * extends androidx.fragment.app.Fragment
-keep public class * extends android.view.View {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
}

# ============================================
# 4. R CLASS (Resource IDs)
# ============================================
-keepclassmembers class **.R$* {
    public static <fields>;
}

# ============================================
# 5. KOTLIN METADATA
# ============================================
-keep class kotlin.Metadata { *; }
-dontwarn kotlin.**
-keepclassmembers class **$WhenMappings {
    <fields>;
}

# ============================================
# 6. MATERIAL DESIGN COMPONENTS
# ============================================
-keep class com.google.android.material.** { *; }
-dontwarn com.google.android.material.**

# ============================================
# 7. ANDROIDX LIBRARIES
# ============================================
-keep class androidx.** { *; }
-dontwarn androidx.**

# ============================================
# 8. ENUM CLASSES
# ============================================
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# ============================================
# 9. CALLBACK & LISTENER INTERFACES
# ============================================
-keep class * implements android.view.View$OnClickListener { *; }
-keep class * implements android.widget.AdapterView$OnItemClickListener { *; }

# ============================================
# 10. OPTIMIZATION OPTIONS
# ============================================
-optimizationpasses 5
-dontusemixedcaseclassnames
-verbose

# Specify the -optimizations parameter
-optimizations !code/simplification/cast,!field/*,!class/merging/*

# ============================================
# Keep line numbers (for crash reports)
# ============================================
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ============================================
# Remove logging
# ============================================
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
}

# ============================================
# Keep BuildConfig
# ============================================
-keep class com.pythrow.arm.BuildConfig { *; }