# kotlinx.serialization: keep generated serializers for DTOs and navigation routes.
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions
-dontnote kotlinx.serialization.**
-keepclassmembers @kotlinx.serialization.Serializable class ph.kuhadala.app.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class ph.kuhadala.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Retrofit interfaces are used via reflection.
-keep,allowobfuscation,allowshrinking interface ph.kuhadala.app.data.remote.** { *; }
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
