# Status Build — PLA Installer

## Status: 🔴 MERAH (lokal) — build di GitHub Actions yang menentukan hijau

> **Jangan laporkan proyek ini sebagai "siap diunduh" sebelum ada build
> HIJAU yang terverifikasi** — baik dari GitHub Actions (tab Actions repo,
> file `app-debug.apk` sebagai artifact) maupun dari build lokal.
> Kode sudah lengkap dan sudah di-push ke GitHub.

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

## Yang gagal (merah) — dan penyebabnya (build lokal di VM ini)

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

## Yang harus dilakukan supaya hijau

**Jalur utama (tanpa perlu mengubah apa pun lagi di komputer ini):**
buka tab **Actions** di repo GitHub `anwarlutfi58-cmd/pla-installer`,
lihat hasil run workflow **Android CI** dari push terakhir. Bila run itu
hijau, unduh artifact **`app-debug`** — di dalamnya ada
`app-debug.apk` yang siap dicoba di perangkat Android (min. Android 8.0).

**Alternatif:** build di mesin normal (PC/laptop, atau Android Studio) —
di sana `./gradlew assembleDebug` tidak terhalang sandbox seperti di sini.
APK hasil build ada di `app/build/outputs/apk/debug/app-debug.apk`.

## Setelah build berhasil

- Ubah status di file ini menjadi 🟢 **HIJAU — Lolos, siap diunduh**,
  cantumkan tanggal, ukuran APK, dan dari mana build hijau itu berasal
  (GitHub Actions run / build lokal).
- Baru setelah itu laporkan bahwa aplikasi sudah siap diunduh.
