# Keep generated serializers for persisted protocol/audit models.
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keep,includedescriptorclasses class com.gytech.gyresus.**$$serializer { *; }
-keepclasseswithmembers class com.gytech.gyresus.** {
    *** Companion;
}
-keepclasseswithmembers class com.gytech.gyresus.** {
    kotlinx.serialization.KSerializer serializer(...);
}
