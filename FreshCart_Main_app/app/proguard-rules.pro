# ════════════════════════════════════════════════════════════
#  FreshCart Main App ProGuard Rules — Production Release
# ════════════════════════════════════════════════════════════

# Preserve line numbers for readable stack traces in Firebase Crashlytics
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep all annotations
-keepattributes *Annotation*
-keepattributes Signature
-keepattributes Exceptions
-keepattributes InnerClasses
-keepattributes EnclosingMethod

# ── Firebase ──────────────────────────────────────────────
-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**

# Keep Firestore model classes (prevents field mapping from breaking)
-keep class com.example.freshcart.models.** { *; }
-keepclassmembers class com.example.freshcart.models.** {
    public <init>();
    public <fields>;
}

# ── Kotlin ────────────────────────────────────────────────
-keep class kotlin.** { *; }
-keep class kotlinx.** { *; }
-dontwarn kotlin.**
-keepclassmembers class **$WhenMappings { <fields>; }
-keepclassmembers class kotlin.Metadata {
    public <methods>;
}

# ── Kotlin Coroutines ─────────────────────────────────────
-keep class kotlinx.coroutines.** { *; }
-dontwarn kotlinx.coroutines.**

# ── Stripe ────────────────────────────────────────────────
-keep class com.stripe.android.** { *; }
-keep class com.stripe.android.model.** { *; }
-keepclassmembers class com.stripe.android.model.** {
    public <init>();
    <fields>;
}
-dontwarn com.stripe.android.**

# ── OkHttp ───────────────────────────────────────────────
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**

# ── Glide ─────────────────────────────────────────────────
-keep public class * implements com.bumptech.glide.module.GlideModule
-keep class * extends com.bumptech.glide.module.AppGlideModule {
    <init>(...);
}
-keep public enum com.bumptech.glide.load.ImageHeaderParser$** {
    **[] $VALUES;
    public *;
}
-dontwarn com.bumptech.glide.load.resource.bitmap.VideoDecoder

# ── OSMDroid ──────────────────────────────────────────────
-keep class org.osmdroid.** { *; }
-dontwarn org.osmdroid.**

# ── Lottie ────────────────────────────────────────────────
-keep class com.airbnb.lottie.** { *; }
-dontwarn com.airbnb.lottie.**

# ── ZXing ─────────────────────────────────────────────────
-keep class com.google.zxing.** { *; }
-keep class com.journeyapps.barcodescanner.** { *; }
-dontwarn com.google.zxing.**
-dontwarn com.journeyapps.barcodescanner.**

# ── Shimmer ───────────────────────────────────────────────
-keep class com.facebook.shimmer.** { *; }

# ── AndroidX ─────────────────────────────────────────────
-keep class androidx.** { *; }
-dontwarn androidx.**

# ── Material Components ───────────────────────────────────
-keep class com.google.android.material.** { *; }
-dontwarn com.google.android.material.**

# ── App Classes ───────────────────────────────────────────
-keep class com.example.freshcart.** { *; }
-keep class com.example.freshcart.firebase.** { *; }
-keep class com.example.freshcart.repository.** { *; }
-keep class com.example.freshcart.utils.** { *; }

# Keep enum values
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep Parcelable implementations
-keep class * implements android.os.Parcelable {
    public static final android.os.Parcelable$Creator *;
}

# Keep Serializable implementations
-keep class * implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}

# ── R8 Compatibility ──────────────────────────────────────
-allowaccessmodification
-repackageclasses ''