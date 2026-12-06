# Keep stack traces readable in the probe logs
-keepattributes SourceFile,LineNumberTable
# TDLib: native code creates these classes by name (JNI)
-keep class org.drinkless.tdlib.** { *; }
