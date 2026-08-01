-keep class com.hazbu.xintegrity.XposedInit { *; }
-keep class de.robv.android.xposed.** { *; }
-keep interface de.robv.android.xposed.** { *; }
-keep class com.hazbu.xintegrity.** { *; }
-keepclassmembers class * {
    @de.robv.android.xposed.callbacks.XC_LoadPackage$LoadPackageParam *;
}
-dontwarn de.robv.android.xposed.**
