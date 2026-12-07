# Status Build — PLA Installer

## Status: 🟢 HIJAU — Lolos, siap diunduh

> **Aplikasi sudah siap diunduh.** Build HIJAU terverifikasi dari GitHub
> Actions (robot GitHub yang membungkus aplikasi — bukan komputer penulis
> kode).

- **Tanggal hijau:** 2026-12-08 (run selesai 2026-12-07T23:10:46Z)
- **Run GitHub Actions:** Android CI, run 47941270690,
  commit `8bb52e4d8de0f458b297705bfa34816f63f0b49c`, cabang `main`,
  kesimpulan `success` — semua langkah berhasil, termasuk
  "Build APK debug" dan "Unggah APK debug".
- **Artifact:** `app-debug` (id 16113482941), ukuran 9.097.402 byte
  (arsip zip berisi `app-debug.apk`), dibuat 2026-12-07T23:10:38Z,
  kedaluwarsa 2027-03-07. Unduh dari tab **Actions** repo
  `anwarlutfi58-cmd/pla-installer`, run di atas, bagian Artifacts.
- **Perintah build di workflow:** `./gradlew assembleDebug`
  (Gradle 8.7, JDK 17, Android SDK 34).

## Yang sudah lengkap (bukan kerangka)

Audit file demi file (2026-12-08): semua fitur sudah berupa kode nyata,
bukan kerangka — tidak ada `TODO` / `FIXME` / stub di file `.kt`, `.kts`,
maupun `.xml`, dan semua file Kotlin seimbang kurungnya.

- ✅ Pilih APK lewat Storage Access Framework (`OpenDocument`), disalin ke
  cache internal (`ApkAnalyzer.copyToCache`).
- ✅ Pemeriksaan keamanan sebelum instalasi: SHA-256, nama paket / nama
  aplikasi / `versionName` / `versionCode` (`getPackageArchiveInfo`),
  daftar semua permission + 35 permission berbahaya beserta penjelasan
  risikonya (`PermissionRisk`), sidik jari SHA-256 signer, perbandingan
  versi dengan aplikasi terinstal (BARU / SAMA / LAMA / BELUM_TERINSTAL).
- ✅ Skor risiko 0–100 + label Aman / Hati-hati / Berisiko beserta alasan.
- ✅ Konfirmasi eksplisit (checkbox) wajib bila skor ≥ 50 atau ada izin
  sangat berbahaya — tombol Instal tidak aktif sebelum dicentang.
- ✅ Instalasi jalur utama PackageInstaller Session + callback status
  (`STATUS_SUCCESS`, `STATUS_FAILURE`, dll.), fallback Intent ACTION_VIEW +
  FileProvider, penanganan izin `REQUEST_INSTALL_PACKAGES`.
- ✅ Riwayat pemeriksaan & instalasi (maks. 100 entri, JSON di
  SharedPreferences), layar Riwayat dengan hapus riwayat.
- ✅ UI Jetpack Compose ala WhatsApp: tiap menu kolom/kartu sendiri,
  tombol besar (64dp / 56dp), banner status HIJAU / MERAH di Beranda,
  Hasil Pemeriksaan, dan Riwayat.
- ✅ Ikon launcher adaptive (`res/mipmap-anydpi-v26/ic_launcher.xml` dan
  `ic_launcher_round.xml` + `res/drawable/ic_launcher_foreground.xml` +
  `res/values/colors.xml`) — sebelumnya `AndroidManifest.xml` merujuk
  `@mipmap/ic_launcher` padahal file ikonnya belum ada, sehingga build
  akan gagal di tahap link resource. Sudah ditambahkan 2026-12-08.
- ✅ Workflow build otomatis GitHub Actions
  (`.github/workflows/android.yml`): setiap push ke `main` menjalankan
  `./gradlew assembleDebug` di robot GitHub dan mengunggah
  `app-debug.apk` sebagai artifact. Inilah yang membungkus aplikasi —
  bukan komputer penulis kode.

## Riwayat merah yang sudah diperbaiki (untuk arsip)

Tiga kegagalan run GitHub Actions sebelum hijau, semuanya sudah diperbaiki
di kode/workflow:

1. **Run 47939498732 (commit `0dafc01`):** langkah "Siapkan Android SDK"
   gagal — `android-actions/setup-android@v3` memakai paket default
   `tools` yang sudah tidak ada di repositori Android SDK
   (`sdkmanager` keluar kode 1: "Failed to find package 'tools'").
   Diperbaiki dengan mengganti langkah itu dengan `sdkmanager` eksplisit
   (`platform-tools`, `platforms;android-34`, `build-tools;34.0.0`)
   memakai SDK yang sudah terpasang di runner.
2. **Run 47940201572 (commit `77add7b`):** build gagal — plugin
   `org.jetbrains.kotlin.plugin.compose` versi `1.9.24` tidak ditemukan.
   Plugin itu baru diterbitkan sejak Kotlin 2.0; untuk Kotlin 1.9.24
   tidak ada. Diperbaiki dengan menghapus deklarasi plugin itu dari
   `build.gradle.kts` dan `app/build.gradle.kts`, dan memakai
   `composeOptions.kotlinCompilerExtensionVersion = "1.5.14"` (cara
   yang berlaku untuk Kotlin 1.9.x).
3. **Run 47940660402 (commit `69079b7`):** build gagal — AGP 8.5.2 butuh
   Gradle minimal 8.7, sedangkan wrapper masih Gradle 8.5
   ("Minimum supported Gradle version is 8.7").
   Diperbaiki dengan menaikkan wrapper ke Gradle 8.7
   (`gradle-wrapper.properties`).

## Catatan: build lokal di VM ini tetap merah (bukan kode)

Perintah `./gradlew assembleDebug` (dan `gradle assembleDebug`) gagal di VM
ini dengan error:

```
FAILURE: Build failed with an exception.
* What went wrong:
Could not receive a message from the daemon.
Caused by: java.lang.IllegalArgumentException: Unexpected type tag 109 found.
```

Penyelidikan (tes socket Java di VM ini) membuktikan penyebabnya **bukan
kode proyek**, melainkan lingkungan: **koneksi TCP mentah dari proses
Java di-intercept oleh sandbox**. Bahkan koneksi Java ke `127.0.0.1:9`
(port tertutup) dijawab oleh sandbox. Gradle **wajib** berkomunikasi
dengan daemon-nya lewat TCP loopback (`127.0.0.1`), sehingga daemon tidak
pernah bisa tersambung di VM ini — bukan karena kode, dependensi, atau SDK.

Pengguna sudah mengaktifkan semua Protokol jaringan langsung di situs web
Muse (termasuk Koneksi TCP lainnya / `other_tcp`). Pesan penolakan sandbox
sudah hilang, tetapi koneksi TCP loopback tetap langsung tertutup, dan
percobaan ulang — termasuk di sesi baru — tetap gagal dengan pola yang
sama. Kemungkinan perubahan izin itu butuh waktu / sesi VM yang
benar-benar baru agar berlaku penuh.

## Cara mengunduh APK (sudah hijau)

Buka tab **Actions** di repo GitHub `anwarlutfi58-cmd/pla-installer`,
pilih run **Android CI** 47941270690 (commit `8bb52e4`), unduh artifact
**`app-debug`** — di dalamnya ada `app-debug.apk` yang siap dicoba di
perangkat Android (min. Android 8.0).

**Alternatif:** build di mesin normal (PC/laptop, atau Android Studio) —
di sana `./gradlew assembleDebug` tidak terhalang sandbox seperti di sini.
APK hasil build ada di `app/build/outputs/apk/debug/app-debug.apk`.
