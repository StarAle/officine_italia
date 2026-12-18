# Retrofit + Gson (riflessione sui modelli)
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn javax.annotation.**
-dontwarn kotlin.Unit
-dontwarn retrofit2.KotlinExtensions
-dontwarn retrofit2.KotlinExtensions$*

# Gson: i modelli dati usano campi @SerializedName
-keep class net.officineitalia.app.data.model.** { *; }
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Il datepicker di Material non è usato dall'app; le sue utility edge-to-edge
# chiamano API deprecate su Android 15. R8 può rimuovere queste chiamate.
-assumenosideeffects class com.google.android.material.internal.EdgeToEdgeUtils {
    public static void setStatusBarColor(android.view.Window, int);
    public static void setNavigationBarColor(android.view.Window, int);
}
