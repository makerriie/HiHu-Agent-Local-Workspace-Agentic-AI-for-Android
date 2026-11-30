# ---------------------------------------------------------------------------
# HiHu Agent - R8 / ProGuard rules (release build)
# ---------------------------------------------------------------------------

# --- Hardening: nama kelas & anggota diacak total --------------------------
-repackageclasses ''
-allowaccessmodification
-renamesourcefileattribute SourceFile
-dontusemixedcaseclassnames
-adaptclassstrings

# Log debug/info dibuang dari build release (tidak bisa dipakai intip isi).
-assumenosideeffects class android.util.Log {
    public static *** v(...);
    public static *** d(...);
    public static *** i(...);
    public static *** w(...);
}

# Keep annotation metadata (needed by kotlinx.serialization & Room).
-keepattributes *Annotation*, InnerClasses, Signature, RuntimeVisibleAnnotations

# --- Kotlin serialization -------------------------------------------------
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.local.hihuagent.**$$serializer { *; }
-keepclassmembers class com.local.hihuagent.** {
    *** Companion;
}
-keepclasseswithmembers class com.local.hihuagent.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.local.hihuagent.data.model.** { *; }

# --- Room -----------------------------------------------------------------
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-dontwarn androidx.room.paging.**

# --- OkHttp / Okio --------------------------------------------------------
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**

# --- DataStore ------------------------------------------------------------
-keep class androidx.datastore.*.** { *; }

# --- Compose --------------------------------------------------------------
-dontwarn androidx.compose.**

# --- Misc -----------------------------------------------------------------
-keepclassmembers class * implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    !static !transient <fields>;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}
