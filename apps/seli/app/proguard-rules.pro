# kotlinx.serialization (suggestions.json lu par core)
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class tech.bagaly.seli.core.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class tech.bagaly.seli.core.**$$serializer { *; }
