# Aturan R8 untuk rilis compact PLA Installer.
# Prinsip: buang hanya kode dan resource yang tidak terpakai.
# Semua fitur aplikasi dijaga supaya tidak ada yang hilang.

# Seluruh kode aplikasi sendiri: jangan dihapus atau diubah namanya.
-keep class id.pla.installer.** { *; }
-keepclassmembers class id.pla.installer.** { *; }

# Model, pemeriksaan keamanan, pembongkar APK, ADB, installer, riwayat.
-keep class id.pla.installer.model.** { *; }
-keep class id.pla.installer.security.** { *; }
-keep class id.pla.installer.adb.** { *; }
-keep class id.pla.installer.installer.** { *; }
-keep class id.pla.installer.data.** { *; }

# Kelas yang dirujuk AndroidManifest (receiver, service, FileProvider).
-keep class * extends android.content.BroadcastReceiver
-keep class * extends android.app.Service

# Jetpack Compose: simpan anotasi, signature, dan composable.
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-keep class androidx.compose.** { *; }
-keepclassmembers class androidx.compose.** { *; }
-keep class androidx.activity.** { *; }
-keep class androidx.lifecycle.** { *; }

# Sambungan ADB bawaan (libadb-android) + penyedia TLS-nya (Conscrypt):
# dipakai lewat refleksi dan JNI, jadi jangan dihapus.
-keep class io.github.muntashirakon.adb.** { *; }
-keep class org.conscrypt.** { *; }
-dontwarn io.github.muntashirakon.adb.**
-dontwarn org.conscrypt.**

# PackageInstaller dan API Android lainnya.
-keep class android.content.pm.PackageInstaller { *; }

# Enum dan data class: nama field dipakai saat menyimpan riwayat (JSON).
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Jangan beri peringatan untuk pustaka yang memang tidak dipakai penuh.
# R8 menggagalkan build bila menemukan kelas yang dirujuk pustaka
# tapi tidak ada di classpath Android (mis. referensi internal
# libadb-android / Conscrypt ke sun.*, dalvik.*, libcore.*).
-dontwarn java.lang.invoke.**
-dontwarn kotlin.**
-dontwarn sun.**
-dontwarn javax.annotation.**
-dontwarn javax.inject.**
-dontwarn dalvik.**
-dontwarn libcore.**
-dontwarn com.android.internal.**
-dontwarn org.apache.http.**
-dontwarn org.bouncycastle.**
-dontwarn com.google.common.**
