# kotlinx.serialization: keep generated serializers for backup DTOs
-keepattributes *Annotation*, InnerClasses
-keepclassmembers @kotlinx.serialization.Serializable class com.muwani.app.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.muwani.app.**$$serializer { *; }
