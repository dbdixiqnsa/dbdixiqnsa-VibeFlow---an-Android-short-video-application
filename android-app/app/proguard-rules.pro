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

# 创蓝闪验SDK混淆规则
-dontwarn com.cmic.gen.sdk.**
-keep class com.cmic.gen.sdk.**{*;}
-dontwarn cn.com.chinatelecom.account.**
-keep class cn.com.chinatelecom.account.**{*;}
-keep class com.unicom.online.account.shield.** {*;}
-keep class com.unicom.online.account.kernel.** {*;}
-keep class com.chuanglan.shanyan_sdk.**{*;}

# ExoPlayer日志过滤规则 - 在编译时移除日志调用
-assumenosideeffects class androidx.media3.common.util.Log {
    public static *** d(...);
    public static *** i(...);
    public static *** v(...);
    public static *** println(...);
}

-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
}

# 额外的日志过滤 - 在release构建时移除更多日志调用
-assumenosideeffects class android.util.Log {
    public static *** w(...);
    public static *** println(...);
}

# 保留ExoPlayer错误日志
-keep class androidx.media3.common.util.Log {
    public static *** e(...);
    public static *** w(...);
}

-keep class android.util.Log {
    public static *** e(...);
    public static *** wtf(...);
}

# ==========================================
# 腾讯地图 SDK ProGuard 规则
# 保留腾讯地图 SDK 类和原生库
# ==========================================

# 保留腾讯地图 SDK 核心类
-keep class com.tencent.tencentmap.mapsdk.** { *; }
-keep class com.tencent.map.geolocation.** { *; }
-keep class com.tencent.openmap.** { *; }

# 保留 native 库相关类
-keep class com.tencent.mapsdk.** { *; }
-keep class tencent.** { *; }

# 保留腾讯地图 SDK 的回调接口
-keep interface com.tencent.tencentmap.mapsdk.** { *; }
-keep interface com.tencent.map.geolocation.** { *; }

# 防止 ProGuard 移除 native 方法声明
-keepclasseswithmembernames class * {
    native <methods>;
}

# 保留 SDK 中的枚举类
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}