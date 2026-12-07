# Status Build — PLA Installer

## Status: 🔴 MERAH — Belum lolos (build belum berhasil diverifikasi)

> **Jangan laporkan proyek ini sebagai "siap diunduh" sebelum status berubah
> menjadi 🟢 HIJAU.** Proyek sudah lengkap secara kode, tetapi APK
> `assembleDebug` belum berhasil dibuat di VM ini.

## Yang sudah diverifikasi (hijau)

- ✅ Struktur proyek Gradle (Kotlin DSL) lengkap: `settings.gradle.kts`,
  `build.gradle.kts`, `app/build.gradle.kts`, `gradle.properties`,
  `gradlew` + `gradlew.bat` + `gradle-wrapper.jar` (Gradle 8.5).
- ✅ Semua file Kotlin seimbang (kurung `{}`/`()`/`[]` = 0) dan semua file
  XML (`AndroidManifest.xml`, `file_paths.xml`, `themes.xml`) valid.
- ✅ JDK 17 (Temurin 17.0.21.1) terpasang di `/opt/jdk17` dan berfungsi.
- ✅ Android SDK terpasang di `/opt/android-sdk`: `platforms;android-34`
  (`android.jar`), `build-tools;34.0.0` (`aapt2`), `platform-tools` (`adb`),
  `cmdline-tools` — diunduh langsung dan diverifikasi keberadaan filenya.
- ✅ Gradle 8.5 berjalan (`gradle --version` sukses).
- ✅ UI sudah menerapkan indikator merah/hijau dan tombol besar ala WhatsApp
  (lihat README bagian "Tampilan").

## Yang gagal (merah) — dan penyebabnya

Perintah `./gradlew assembleDebug` (dan `gradle assembleDebug`) gagal di VM ini
dengan error:

```
FAILURE: Build failed with an exception.
* What went wrong:
Could not receive a message from the daemon.
Caused by: java.lang.IllegalArgumentException: Unexpected type tag 109 found.
```

Penyelidikan (tes socket Java di VM ini) membuktikan penyebabnya **bukan
kode proyek**, melainkan lingkungan: **semua koneksi TCP mentah dari proses
Java di-intercept oleh sandbox**. Bahkan koneksi Java ke `127.0.0.1:9`
(port tertutup) dijawab oleh sandbox dengan pesan:

```
muse: Other TCP connections is turned off for this assistant. To allow it,
ask the user to open Muse settings -> Permissions -> Direct network protocols
and switch other_tcp from Deny to Ask.
```

Gradle **wajib** berkomunikasi dengan daemon-nya lewat TCP loopback
(`127.0.0.1`), sehingga daemon tidak pernah bisa tersambung di VM ini —
bukan karena kode, dependensi, atau SDK.

## Yang harus dilakukan supaya hijau

**Diperlukan tindakan pengguna (tidak bisa dilakukan agen sendiri):**

1. Buka **Muse settings → Permissions → Direct network protocols**.
2. Ubah **`other_tcp` dari `Deny` menjadi `Ask`** (lalu izinkan saat diminta).
3. Setelah itu jalankan ulang di VM ini:

```bash
cd pla-installer
./gradlew assembleDebug
```

**Alternatif tanpa mengubah izin:** build di mesin normal (PC/laptop Bos rasa,
atau Android Studio) — di sana `./gradlew assembleDebug` tidak terhalang
sandbox seperti di sini. APK hasil build ada di
`app/build/outputs/apk/debug/app-debug.apk`.

## Setelah build berhasil

- Ubah status di file ini menjadi 🟢 **HIJAU — Lolos, siap diunduh**,
  cantumkan tanggal, ukuran APK, dan perintah yang dipakai.
- Baru setelah itu laporkan ke Bos rasa bahwa aplikasi sudah siap diunduh.
