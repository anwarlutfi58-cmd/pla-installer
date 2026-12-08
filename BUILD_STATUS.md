# Status Build — PLA Installer

## Status: 🟢 HIJAU — Lolos, siap diunduh

> **Aplikasi sudah siap diunduh.** Build HIJAU terverifikasi dari GitHub
> Actions (robot GitHub yang membungkus aplikasi — bukan komputer penulis
> kode).

- **Tanggal hijau:** 2026-12-08 (run selesai 2026-12-08T11:10:43Z)
- **Run GitHub Actions:** Android CI, run 48046328793,
  commit `4e6450161c7688453ee3c005652a3a4714d9c715`, cabang `main`,
  kesimpulan `success` — semua langkah berhasil, termasuk
  "Build APK debug", "Build APK release", "Unggah APK debug",
  dan "Unggah APK release".
- **Artifact debug:** `app-debug` (id 16161855605), arsip zip
  16.179.290 byte berisi `app-debug.apk` 21.421.065 byte.
- **Artifact rilis (compact):** `app-release` (id 16160617860), arsip
  zip 8.216.198 byte berisi `app-release.apk` 13.390.926 byte —
  37,5% lebih kecil dari debug (hemat 8.030.139 byte) berkat R8
  (`isMinifyEnabled = true`, `isShrinkResources = true`). Tidak ada
  fitur yang dihapus; `proguard-rules.pro` menjaga semua kelas
  aplikasi (Compose, libadb-android, Conscrypt, ADB, PackageInstaller,
  model, pemeriksaan keamanan, pembongkar APK).
- **Kunci rilis:** build rilis memakai **kunci debug sebagai fallback**
  (bukan kunci pla-Manager / TTS 2). Repo pla-installer punya **0 secret**
  (dicek langsung lewat GitHub API); secret `PLA_KEYSTORE_BASE64` dkk.
  ada di pla-Manager dan tts2 (7 secret tiap repo), tapi isi secret
  tidak pernah ditampilkan GitHub sehingga tidak bisa disalin lewat API.
  Supaya tanda tangan benar-benar sama, Bos harus menambahkan keempat
  secret yang sama (`PLA_KEYSTORE_BASE64`, `PLA_KEYSTORE_PASSWORD`,
  `PLA_KEY_ALIAS`, `PLA_KEY_PASSWORD`) ke repo pla-installer — lihat
  README bagian "Versi rilis (compact)". Workflow sudah siap memakai
  kunci itu begitu secret ditambahkan.
- **Perintah build di workflow:** `./gradlew assembleDebug` lalu
  `./gradlew assembleRelease` (Gradle 8.7, JDK 17, Android SDK 34).
  Heap Gradle dinaikkan ke 4 GB (`gradle.properties`) karena R8
  kehabisan memori pada 768 MiB — lihat riwayat merah di bawah.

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
  `./gradlew assembleDebug` dan `./gradlew assembleRelease` di robot
  GitHub dan mengunggah `app-debug.apk` dan `app-release.apk` sebagai
  artifact. Inilah yang membungkus aplikasi — bukan komputer penulis kode.
- ✅ Beranda bersih (2026-12-08): kartu "Perlindungan" dan "Arti Warna
  Status" dihapus dari Beranda; penjelasan lengkapnya pindah ke layar
  Bantuan baru. Beranda tinggal: banner status, tombol Pilih File APK,
  menu 1–5 (Riwayat, Aplikasi Terinstal, Sambungan ADB, Bongkar APK),
  menu Bantuan, dan satu baris singkat status izin instalasi.
- ✅ Muncul di pilihan saat membuka APK dari aplikasi lain (2026-12-08):
  intent-filter ACTION_VIEW (scheme file/content, pola `*.apk`,
  BROWSABLE) dan ACTION_SEND di manifest, `launchMode="singleTop"`,
  `onCreate` + `onNewIntent` membaca Uri APK dan langsung menganalisisnya
  seperti memilih file, lalu tampil layar Hasil Pemeriksaan.
- ✅ Menu Bongkar APK (2026-12-08): `ApkUnpacker` membaca APK sebagai
  arsip ZIP — daftar lengkap semua entri (nama path asli, ukuran asli,
  ukuran terkompresi, metode STORED/DEFLATED), ringkasan (jumlah file,
  total ukuran, jumlah classes.dex, jumlah .so), kolom cari, isi teks
  entri teks (maks. 200 KB), info decode untuk AndroidManifest.xml
  (biner), dan penanda jujur bahwa ini bukan decompiler.
- ✅ Rilis compact (2026-12-08): R8 + shrinkResources, signingConfig
  `plaRelease` pola pla-Manager (secret `PLA_KEYSTORE_BASE64` dkk.,
  fallback kunci debug bila secret belum ada), heap Gradle 4 GB.

## Riwayat merah yang sudah diperbaiki (untuk arsip)

Kegagalan run GitHub Actions sebelum hijau, semuanya sudah diperbaiki
di kode/workflow:

4. **Run 48037953405 dan 48039258205 (commit `27174232` dan `17dadd51`,
   2026-12-08):** langkah "Build APK release" gagal saat
   `minifyReleaseWithR8` — daemon Gradle berhenti karena "JVM garbage
   collector is thrashing": heap di `gradle.properties` hanya 768 MiB,
   sedangkan R8 butuh jauh lebih besar. Bukan salah kode dan bukan
   salah aturan ProGuard (langkah "Build APK debug" hijau di run yang
   sama). Diperbaiki dengan menaikkan heap menjadi `-Xmx4096m`
   (`gradle.properties`, commit `4e645016`), ditambah aturan
   `-dontwarn` untuk pustaka (libadb-android, Conscrypt, `sun.*`,
   `dalvik.*`, `libcore.*`). Run berikutnya (48046328793) hijau.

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
pilih run **Android CI** 48046328793 (commit `4e64501`), unduh artifact
**`app-release`** (dipakai sehari-hari, lebih kecil) atau **`app-debug`**
— di dalamnya ada `app-release.apk` / `app-debug.apk` yang siap dicoba
di perangkat Android (min. Android 8.0).

**Alternatif:** build di mesin normal (PC/laptop, atau Android Studio) —
di sana `./gradlew assembleDebug` tidak terhalang sandbox seperti di sini.
APK hasil build ada di `app/build/outputs/apk/debug/app-debug.apk`.
