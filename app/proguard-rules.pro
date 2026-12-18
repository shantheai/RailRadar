-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keep,includedescriptorclasses class com.railradar.android.data.remote.**$$serializer { *; }
-keep,includedescriptorclasses class com.railradar.android.data.local.**$$serializer { *; }
-keep,includedescriptorclasses class com.railradar.android.domain.model.**$$serializer { *; }

-dontwarn io.ktor.**
-dontwarn org.slf4j.**
-keep class org.maplibre.** { *; }
-dontwarn org.maplibre.**
-keep class androidx.glance.** { *; }
