// Top-level build file
// Catatan: plugin Compose compiler TIDAK dideklarasikan di sini.
// Plugin id "org.jetbrains.kotlin.plugin.compose" baru ada sejak Kotlin 2.0;
// untuk Kotlin 1.9.24 plugin itu tidak diterbitkan, sehingga Gradle gagal
// mencarinya ("Plugin was not found"). Sebagai gantinya, versi compiler
// Compose dipatok lewat composeOptions.kotlinCompilerExtensionVersion
// di app/build.gradle.kts (cara yang berlaku untuk Kotlin 1.9.x).
plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "1.9.24" apply false
}
