# R8 / ProGuard rules for PRO Files release builds.

# General Kotlin / generic / annotation preservation
-keepattributes Signature,InnerClasses,EnclosingMethod,AnnotationDefault,*Annotation*,Exceptions
-dontwarn kotlin.Metadata

# Preserve line numbers for readable crash stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Kotlin Coroutines
-dontwarn kotlinx.coroutines.**

# Room (2.7.0)
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface *
-keep class **_Impl { *; }
-dontwarn androidx.room.paging.**

# Google Auth, Play Services Auth, Credential Manager & Google ID
-keep class com.google.android.gms.auth.** { *; }
-keep class com.google.android.gms.common.api.** { *; }
-keep class com.google.android.gms.common.annotation.KeepName
-keepnames @com.google.android.gms.common.annotation.KeepName class *
-keepclassmembers class * {
    @com.google.android.gms.common.annotation.KeepName *;
}
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-dontwarn com.google.android.gms.**
-dontwarn androidx.credentials.**

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Coil
-keep class coil.decode.** { *; }
-dontwarn coil.**

# DataStore Preferences / Protobuf lite
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}
-dontwarn androidx.datastore.**

# AndroidX Biometric
-keep class androidx.biometric.** { *; }
-dontwarn androidx.biometric.**

# Android Parcelable creators
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}

# Preserve app cloud/auth, data models, and Room index entities/DAOs
-keep class com.example.cloud.** { *; }
-keep class com.example.model.** { *; }
-keep class com.example.data.index.** { *; }
