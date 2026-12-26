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

# kotlinx.serialization Companion / serializer() safety
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1>$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,allowobfuscation,allowshrinking interface kotlinx.serialization.KSerializer
-keep class kotlinx.serialization.Serializable
-keep class kotlinx.serialization.SerialName

# Navigation Compose @Serializable routes (including data objects and Companion)
-keep @kotlinx.serialization.Serializable class com.railradar.android.*Route {
    public static ** INSTANCE;
    public static ** Companion;
    kotlinx.serialization.KSerializer serializer();
}
-keep class com.railradar.android.*Route$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room Database and generated *_Impl constructors
-keep class * extends androidx.room.RoomDatabase {
    public <init>();
}
-keep class com.railradar.android.data.local.*_Impl {
    public <init>();
}

# WorkManager CoroutineWorker reflective constructor
-keep class com.railradar.android.data.remote.RailSyncWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Ktor ServiceLoader extension provider for kotlinx.serialization.json
-keep class io.ktor.serialization.kotlinx.KotlinxSerializationExtensionProvider
-keep class io.ktor.serialization.kotlinx.json.KotlinxSerializationJsonExtensionProvider {
    public <init>();
}
