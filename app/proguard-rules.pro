-keepattributes *Annotation*,InnerClasses,Signature
-keep @kotlinx.serialization.Serializable class * { *; }
-keepclassmembers class * {
    @kotlinx.serialization.Serializer <fields>;
}
-dontwarn org.maplibre.**
-keep class org.maplibre.** { *; }
