# Orbit Foundry R8 keep rules for kotlinx.serialization save models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.orbitfoundry.sim.**$$serializer { *; }
-keepclassmembers class com.orbitfoundry.sim.** {
    *** Companion;
}
