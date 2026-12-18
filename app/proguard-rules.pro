-keep class com.hydrogen.ff.nativebridge.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
-keep class com.hydrogen.ff.model.** { *; }
-repackageclasses 'h'
-allowaccessmodification
-optimizationpasses 5
