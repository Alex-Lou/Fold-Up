# kotlinx.serialization: keep the generated serializers of our @Serializable classes.
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class app.foldup.** {
    *** Companion;
}
-keepclasseswithmembers class app.foldup.** {
    kotlinx.serialization.KSerializer serializer(...);
}
