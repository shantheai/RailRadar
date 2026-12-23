-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,JavascriptInterface
-keepattributes SourceFile,LineNumberTable

-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
    @android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keep,includedescriptorclasses class com.railradar.android.data.remote.**$$serializer { *; }
-keep,includedescriptorclasses class com.railradar.android.data.local.**$$serializer { *; }
-keep,includedescriptorclasses class com.railradar.android.domain.model.**$$serializer { *; }
-keep,includedescriptorclasses class com.railradar.android.**$$serializer { *; }
-keep @kotlinx.serialization.Serializable class com.railradar.android.*Route { *; }

-dontwarn io.ktor.**
-dontwarn org.slf4j.**
-keep class androidx.glance.** { *; }
