# ECHO ProGuard Rules

# 1. Kotlinx Serialization
-keepattributes *Annotation*, EnclosingMethod, Signature
-keepclassmembers class ** {
    @kotlinx.serialization.Serializable *;
}
-keepclassmembers class ** {
    @kotlinx.serialization.SerialName *;
}
-keep class kotlinx.serialization.json.** { *; }

# 2. Supabase / Ktor
-keep class io.github.jan.supabase.** { *; }
-keep class io.ktor.** { *; }
-dontwarn io.ktor.**
-dontwarn java.lang.management.**

# 3. ECHO Data Models
-keep class com.echo.app.data.** { *; }
-keep @kotlinx.serialization.Serializable class com.echo.app.data.** { *; }

# 4. Coil
-keep class coil.** { *; }

# 5. Firebase
-keep class com.google.firebase.** { *; }

# 6. OSMDroid
-keep class org.osmdroid.** { *; }
