-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keep,includedescriptorclasses class com.example.data.remote.**$$serializer { *; }
-keep,includedescriptorclasses class com.example.data.local.**$$serializer { *; }
-keep,includedescriptorclasses class com.example.domain.model.**$$serializer { *; }

-dontwarn io.ktor.**
-dontwarn org.slf4j.**
-keep class org.maplibre.** { *; }
-dontwarn org.maplibre.**
