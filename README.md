# PLA Installer

Aplikasi Android pemasang aplikasi (APK installer) dengan **pemeriksaan keamanan sebelum instalasi**.
Dibuat dengan Kotlin + Jetpack Compose, minSdk 26, targetSdk 34. Bahasa UI: Indonesia.

> **Penting:** aplikasi ini bukan antivirus dan tidak menggantikan antivirus.
> Aplikasi ini juga **tidak bisa memaksa instalasi tanpa persetujuan pengguna** —
> itu aturan Android: setiap instalasi APK selalu menampilkan layar persetujuan sistem.

## Fitur

1. **Pilih APK** lewat Storage Access Framework (SAF) — `OpenDocument`
   (`application/vnd.android.package-archive`). File disalin ke cache internal
   agar bisa dibaca `PackageManager`.
2. **Pemeriksaan keamanan SEBELUM instalasi** — tombol **Instal hanya aktif
   setelah pemeriksaan selesai**:
   - SHA-256 file APK (ditampilkan lengkap, disimpan di riwayat).
   - `PackageManager.getPackageArchiveInfo`: nama paket, nama aplikasi,
     `versionName`, `versionCode`.
   - Daftar semua permission yang diminta APK. Permission berbahaya ditandai
     (mis. `READ_SMS`, `SEND_SMS`, `READ_CONTACTS`, `RECORD_AUDIO`, `CAMERA`,
     `ACCESS_FINE_LOCATION`, `READ_EXTERNAL_STORAGE`, `SYSTEM_ALERT_WINDOW`,
     `BIND_ACCESSIBILITY_SERVICE`, dll.) beserta penjelasan risikonya.
   - Info signer / tanda tangan APK bila tersedia (sidik jari SHA-256 signer).
   - Perbandingan dengan aplikasi yang sudah terinstal: belum terinstal /
     versi lebih baru / sama / lebih lama (downgrade diberi skor risiko).
   - **Skor risiko 0–100** dan label **Aman / Hati-hati / Berisiko** beserta
     alasan yang jelas. Bila ada permission sangat berbahaya atau skor ≥ 50,
     tampil peringatan tegas dan minta **konfirmasi eksplisit (checkbox)**
     sebelum tombol Instal aktif.
3. **Instalasi**
   - Jalur utama: **PackageInstaller API (Session)** — `PackageInstaller.SessionParams(MODE_FULL_INSTALL)`,
     status instalasi diterima lewat `BroadcastReceiver` (`STATUS_SUCCESS`,
     `STATUS_FAILURE`, `STATUS_FAILURE_ABORTED`, `STATUS_FAILURE_BLOCKED`, dll.)
     dan ditampilkan ke pengguna.
   - Sumber paket yang jujur (Android 12 / API 31 ke atas): sesi instalasi
     memanggil `SessionParams.setPackageSource(PackageInstaller.PACKAGE_SOURCE_STORE)`,
     karena PLA Installer memang bertindak sebagai toko. Nama installer
     TETAP `id.pla.installer` (PLA Installer) dan TIDAK diubah menjadi
     Play Store. Mengubah nama installer menjadi `com.android.vending`
     tidak bisa dilakukan aplikasi biasa: `PackageManager.setInstallerPackageName`
     melempar `SecurityException` bila nama installer tidak ditandatangani
     dengan sertifikat yang sama, dan pemalsuan hanya bisa di perangkat
     yang sudah di-root. Aplikasi ini tidak mencoba cara itu.
   - Fallback: `Intent.ACTION_VIEW` + `FileProvider` bila Session gagal dimulai.
   - Meminta izin `REQUEST_INSTALL_PACKAGES` (`canRequestPackageInstalls()`):
     bila belum diizinkan, pengguna diarahkan ke
     Pengaturan → *Izinkan instalasi dari sumber ini*.
4. **Riwayat** — log pemeriksaan & instalasi (nama paket, versi, SHA-256,
   skor, waktu, hasil: DIPERIKSA / TERINSTAL / GAGAL / DIBATALKAN) disimpan
   di `SharedPreferences` sebagai JSON (maks. 100 entri, terbaru di depan)
   dan ditampilkan di layar Riwayat. Bisa dihapus dari layar tersebut.
5. **Aplikasi Terinstal** — menu baru untuk memeriksa aplikasi yang sudah
   terpasang di perangkat (bukan aplikasi sistem). Daftar menampilkan
   nama, paket, versi, sumber instalasi, dan titik hijau/merah. Ketuk
   satu aplikasi untuk melihat detail: `versionName`/`versionCode`,
   waktu instalasi dan update terakhir, sumber instalasi yang jujur
   (Play Store / PLA Installer / Sumber lain / Tidak diketahui), status
   aktif atau nonaktif, bisa dibuka atau tidak, daftar izin berbahaya,
   sidik jari signer, dan penilaian sehat atau perlu diperiksa beserta
   alasannya. Ada tombol **Buka Aplikasi** bila aplikasi bisa dibuka,
   dan tombol **Muat Ulang** untuk memuat ulang daftar.
6. **Bantuan** — penjelasan lengkap Perlindungan dan arti warna status
   pindah ke layar Bantuan (menu kecil di Beranda), supaya Beranda
   bersih: hanya satu baris singkat tentang status izin instalasi.
   Isinya sama: memakai PackageInstaller resmi dari Android, setiap
   instalasi selalu meminta persetujuan pengguna di layar sistem
   (tidak ada instalasi diam-diam), APK selalu diperiksa dulu sebelum
   dipasang, dan sumber instalasi selalu ditampilkan apa adanya.
   Nama installer tetap PLA Installer, tidak diubah menjadi Play Store;
   sumber paket saat instalasi ditandai STORE (Android 12 ke atas),
   karena PLA Installer memang bertindak sebagai toko.
7. **Buka APK dari aplikasi lain** — PLA Installer muncul di pilihan
   saat membuka file APK dari aplikasi lain (intent `ACTION_VIEW` dan
   `ACTION_SEND`, scheme `file`/`content`, pola `*.apk`). APK yang
   masuk langsung disalin ke cache internal dan diperiksa seperti
   memilih file, lalu layar Hasil Pemeriksaan langsung tampil.
8. **Bongkar APK** — menu 5 di Beranda. Menampilkan daftar lengkap isi
   arsip APK apa adanya (nama path lengkap, ukuran asli, ukuran
   terkompresi, metode STORED/DEFLATED), ringkasan (jumlah file, total
   ukuran, jumlah `classes.dex`, jumlah file `.so`), kolom cari, dan
   isi teks entri teks (`.txt`, `.json`, `.properties`, `.MF`, `.xml`).
   `AndroidManifest.xml` (biner) tidak ditampilkan mentah — yang
   ditampilkan info yang sudah didecode dari hasil pemeriksaan.
   Jujur: ini daftar isi arsip, bukan decompiler, dan tidak bisa
   decompile kode Java.
9. **Sambungan ADB (tanpa Shizuku)** — menu baru untuk menyambungkan
   PLA Installer ke ADB HP sendiri lewat debugging nirkabel, dengan
   pola yang sama seperti Pemisah Suara Mode Lanjutan di repo
   pla-Manager (Shizuku TIDAK dipakai; hanya ADB bawaan lewat
   libadb-android). Layarnya menampilkan status Opsi Pengembang,
   Debugging Nirkabel, Sudah Berpasangan, Tersambung, dan
   WRITE_SECURE_SETTINGS, dengan tombol besar: Buka Debugging
   Nirkabel, Tampilkan Kolom Kode di Notifikasi, Pasangkan (kode
   6 angka), Sambungkan, Pasangkan Lewat Layanan Latar, Beri Izin
   Secure, Aktifkan Debugging Nirkabel, dan Putuskan. Sesudah
   tersambung, instalasi yang dimulai dicatat di Riwayat sebagai
   jalur ADB, dan sesudah instalasi berhasil sumber instalasi paket
   itu diperiksa lewat shell ADB (`pm list packages -i`) bila
   memungkinkan. Jujur: lewat shell ADB, nama installer bisa diubah
   di Android sebelum 14, tapi di Android 14 ke atas paket asal
   tidak bisa diubah lagi, jadi hasilnya bisa berbeda tiap HP.
   PLA Installer tidak mengubah nama installer menjadi Play Store
   secara diam-diam, tidak menonaktifkan Play Protect, dan tidak
   memasang tanpa persetujuan pengguna.
10. **UI** — Jetpack Compose, 7 layar dalam satu `MainActivity`:
   Beranda (pilih APK) → Hasil Pemeriksaan Keamanan → Riwayat →
   Aplikasi Terinstal → Sambungan ADB → Bantuan → Bongkar APK.

## Tampilan: mudah disentuh ala WhatsApp & indikator merah/hijau

UI dibuat seperti WhatsApp: **setiap menu punya kolomnya sendiri** (kartu
terpisah dengan judul dan keterangan), dan **semua tombol besar dan mudah
ditekan** — tombol utama setinggi 64dp, tombol lain minimal 56dp, dan baris
menu bisa ditekan di seluruh barisnya (bukan hanya teksnya). Jadi tidak perlu
menekan dengan tepat di tombol kecil.

### Arti warna status (berlaku sama di semua layar)

| Warna | Arti | Tindakan |
|---|---|---|
| 🟢 **HIJAU** | **Sudah lolos pemeriksaan, siap diinstal / diunduh.** | Silakan lanjut instal. |
| 🔴 **MERAH** | **Ada masalah / belum lolos pemeriksaan, harus diperbaiki.** | Jangan instal dulu. Baca alasan di layar, perbaiki masalahnya (mis. aktifkan izin instalasi, atau batalkan bila APK mencurigakan), lalu periksa ulang. |

Tempat indikator ini muncul:

- **Beranda** — banner status izin instalasi (hijau bila izin sudah aktif,
  merah bila belum dan harus diperbaiki di Pengaturan).
- **Hasil pemeriksaan** — banner besar di atas hasil: hijau “Lolos — Siap
  Diinstal”, merah “Belum Lolos — Harus Diperbaiki”. Skor Aman (< 20) =
  hijau; Hati-hati (20–49) dan Berisiko (≥ 50) = merah.
- **Riwayat** — tiap entri punya titik warna: hijau bila lolos/terinstal,
  merah bila bermasalah/gagal.
- **Aplikasi Terinstal** — tiap aplikasi punya titik warna: hijau bila
  sehat, merah bila perlu diperiksa (nonaktif, tidak bisa dibuka, atau
  sumber tidak diketahui dengan banyak izin berbahaya).

## Cara build

Persyaratan: JDK 17, Android SDK (API 34, build-tools 34), `ANDROID_HOME` /
`ANDROID_SDK_ROOT` terisi, dan koneksi internet untuk mengunduh dependensi
Gradle pertama kali.

```bash
cd pla-installer
./gradlew assembleDebug
# APK hasil build:
# app/build/outputs/apk/debug/app-debug.apk
```

## Versi rilis (compact)

Build rilis (`assembleRelease`) memakai R8: `isMinifyEnabled = true`
dan `isShrinkResources = true`, jadi APK rilis lebih kecil dari APK
debug karena hanya kode dan resource yang tidak terpakai yang dibuang.
Tidak ada fitur yang dihapus: `proguard-rules.pro` menjaga semua kelas
aplikasi (Compose, libadb-android, Conscrypt, ADB, PackageInstaller,
model, pemeriksaan keamanan, dan pembongkar APK).

Rilis ditandatangani lewat `signingConfig plaRelease` di
`app/build.gradle.kts` yang membaca keystore dari environment
(`PLA_KEYSTORE_FILE`, `PLA_KEYSTORE_PASSWORD`, `PLA_KEY_ALIAS`,
`PLA_KEY_PASSWORD`) — pola yang sama seperti pla-Manager / TTS 2.
Di GitHub Actions, keystore didekode dari secret repo
`PLA_KEYSTORE_BASE64` sebelum build. Ukuran terverifikasi di run hijau
48046328793 (2026-12-08): `app-debug.apk` 21.421.065 byte,
`app-release.apk` 13.390.926 byte — rilis 37,5% lebih kecil
(hemat 8.030.139 byte).

> **Penting — secret kunci belum ada di repo ini:** saat ini repo
> `anwarlutfi58-cmd/pla-installer` punya **0 secret** (dicek langsung
> lewat GitHub API). Repo pla-Manager dan tts2 masing-masing punya 7
> secret yang sama namanya, termasuk `PLA_KEYSTORE_BASE64`,
> `PLA_KEYSTORE_PASSWORD`, `PLA_KEY_ALIAS`, dan `PLA_KEY_PASSWORD`.
> Isi secret tidak pernah ditampilkan GitHub kepada siapa pun, jadi
> isinya tidak bisa disalin antar repo lewat API — tidak ada keystore
> baru yang dibuat. Selama secret itu belum ada di pla-installer,
> build rilis tetap jalan, tapi memakai **kunci debug sebagai
> fallback** — tanda tangannya belum sama dengan pla-Manager / TTS 2.
> Supaya tanda tangan benar-benar sama, Bos harus menambahkan secret
> yang sama dari repo pla-Manager ke repo pla-installer:
> GitHub → repo pla-installer → Settings → Secrets and variables →
> Actions → New repository secret, tambahkan keempat secret ini
> dengan nilai yang sama persis seperti di repo pla-Manager:
> `PLA_KEYSTORE_BASE64`, `PLA_KEYSTORE_PASSWORD`, `PLA_KEY_ALIAS`,
> `PLA_KEY_PASSWORD`. Jangan membuat keystore baru. Sesudah secret
> ditambahkan, push berikutnya otomatis membangun rilis dengan kunci
> yang sama. Nilai secret tidak pernah bisa dibaca atau disalin oleh
> siapa pun dari GitHub — hanya namanya yang bisa dicek.

Untuk release lokal (tanpa secret, memakai kunci debug sebagai fallback):

```bash
./gradlew assembleRelease
# APK hasil build:
# app/build/outputs/apk/release/app-release.apk
```

### Build otomatis oleh robot GitHub (tanpa perlu build di komputer sendiri)

Setiap push ke cabang `main` menjalankan workflow **Android CI**
(`.github/workflows/android.yml`): robot GitHub menyiapkan JDK 17 +
Android SDK, mendekode keystore rilis dari secret bila ada,
menjalankan `./gradlew assembleDebug assembleRelease`, lalu mengunggah
dua artifact: `app-debug.apk` (artifact **app-debug**) dan
`app-release.apk` yang compact (artifact **app-release**). Caranya:

1. Buka repo di GitHub → tab **Actions** → pilih run **Android CI**
   terbaru → bila hijau, unduh artifact **app-debug** atau
   **app-release**.
2. Di dalam artifact ada `app-debug.apk` / `app-release.apk`, siap
   dipasang di perangkat Android (min. Android 8.0 / API 26).
   Untuk pemakaian sehari-hari, pakai **app-release** (lebih kecil);
   **app-debug** untuk memeriksa bila rilis bermasalah.

> **Catatan status build:** lihat `BUILD_STATUS.md` untuk status build
> terakhir (🟢 hijau = sudah lolos dan siap diunduh, 🔴 merah = belum lolos
> dan harus diperbaiki dulu). Di lingkungan yang memblokir koneksi TCP
> mentah (mis. sandbox dengan `other_tcp = Deny`), build Gradle tidak bisa
> berjalan karena daemon Gradle berkomunikasi lewat TCP loopback — ubah dulu
> izin tersebut (Muse settings → Permissions → Direct network protocols →
> `other_tcp` ke `Ask`), atau biarkan robot GitHub yang membungkusnya
> lewat workflow di atas.

## Cara pakai

1. Instal `app-debug.apk` di perangkat Android (min. Android 8.0 / API 26).
2. Buka **PLA Installer** → **Pilih File APK** → pilih file `.apk`.
3. Tunggu pemeriksaan selesai, lalu lihat banner statusnya: **hijau berarti
   lolos dan siap diinstal, merah berarti belum lolos dan harus diperbaiki**.
   Baca juga skor risiko, izin berbahaya, SHA-256, dan perbandingan versi.
4. Bila muncul peringatan tegas, baca baik-baik dan centang konfirmasi
   hanya bila Anda yakin dengan sumber APK tersebut.
5. Tekan **Instal Sekarang** → ikuti layar persetujuan sistem Android.
6. Hasil instalasi (berhasil / gagal / dibatalkan) tampil di layar dan
   tersimpan di **Riwayat**.
7. Untuk memeriksa aplikasi yang sudah terpasang, buka menu
   **3. Aplikasi Terinstal** di Beranda → ketuk satu aplikasi untuk
   melihat detailnya (versi, sumber instalasi, status aktif, bisa
   dibuka, izin berbahaya, tanda tangan, dan penilaian sehatnya).
8. Untuk menyambungkan ADB, buka menu **4. Sambungan ADB** di
   Beranda → ketuk **Buka Debugging Nirkabel** → di layar itu ketuk
   "Sambungkan perangkat dengan kode penyambungan" sampai kode
   6 angka tampil → ketik kode itu di kolom PLA Installer lalu
   ketuk **Pasangkan** (jendela kodenya harus tetap terbuka), atau
   ketuk **Tampilkan Kolom Kode di Notifikasi** lalu ketik kodenya
   dari tirai notifikasi. Sesudah tersambung, ketuk **Beri Izin
   Secure** bila diminta. Sambungan ADB mati sesudah HP dinyalakan
   ulang dan harus disambungkan lagi.

## Cara kerja pemeriksaan keamanan

```
Pilih APK (SAF)
  → salin ke cache internal
  → hitung SHA-256 (MessageDigest, streaming 8 KB)
  → getPackageArchiveInfo (GET_PERMISSIONS | GET_SIGNING_CERTIFICATES)
  → petakan setiap permission ke daftar berbahaya + bobot risiko
  → baca signer APK (apkContentsSigners → sidik jari SHA-256)
  → getPackageInfo(paket) untuk membandingkan versi terinstal
  → skor = Σ(bobot izin berbahaya × 5) + 15 bila signer tak terverifikasi
          + 10 bila downgrade + 5 bila ukuran tak terbaca (dibatasi 0–100)
  → label: skor < 20 Aman, 20–49 Hati-hati, ≥ 50 Berisiko
```

Skor ini **heuristik sederhana**, bukan vonis mutlak. APK dari sumber resmi
(Play Store / situs resmi pengembang) dengan izin yang wajar umumnya Aman.
APK yang meminta SMS, kontak, aksesibilitas, dan lokasi latar belakang
sekaligus patut dicurigai — apalagi bila sumbernya tidak dikenal.

## Permission di AndroidManifest

| Permission | Kegunaan |
|---|---|
| `REQUEST_INSTALL_PACKAGES` | Menginstal paket lain (wajib). |
| `QUERY_ALL_PACKAGES` | Membandingkan versi aplikasi terinstal. |
| `READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE` (maxSdk 32) | Membaca file APK yang dipilih. |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Umum (unduhan APK). |
| `FOREGROUND_SERVICE` | Layanan latar bila diperlukan. |
| `FOREGROUND_SERVICE_DATA_SYNC` | Layanan latar depan singkat penyambungan ADB. |
| `POST_NOTIFICATIONS` | Notifikasi kolom kode penyambungan ADB. |
| `ACCESS_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE` | Penemuan mDNS layanan Debugging Nirkabel (sambungan ADB). |
| `WRITE_SECURE_SETTINGS` | Diberikan ke diri sendiri lewat ADB yang sudah berpasangan, hanya untuk menyalakan lagi Debugging Nirkabel sesudah HP dinyalakan ulang. |

FileProvider (`${applicationId}.fileprovider`, `res/xml/file_paths.xml`)
dipakai untuk jalur fallback instalasi via Intent.

## Struktur proyek

```
pla-installer/
├── .github/workflows/android.yml   # Robot GitHub: build APK tiap push ke main
├── settings.gradle.kts, build.gradle.kts, gradle.properties
├── gradle/wrapper/gradle-wrapper.properties
├── gradlew, gradlew.bat
├── README.md
└── app/
    ├── build.gradle.kts
    ├── proguard-rules.pro
    └── src/main/
        ├── AndroidManifest.xml
        ├── res/
        │   ├── drawable/ic_launcher_foreground.xml
        │   ├── mipmap-anydpi-v26/ic_launcher.xml, ic_launcher_round.xml
        │   ├── values/themes.xml, values/colors.xml
        │   └── xml/file_paths.xml
        └── java/id/pla/installer/
            ├── MainActivity.kt            # Compose: Beranda, Hasil, Riwayat, Aplikasi Terinstal, Sambungan ADB
            ├── adb/InstallerAdb.kt        # Sambungan ADB bawaan (libadb-android, kunci RSA, TLS, shell) — tanpa Shizuku
            ├── adb/AdbPairingWorker.kt    # Pairing kode 6 digit lewat mDNS
            ├── adb/AdbPairingNotifier.kt  # Notifikasi kolom kode (RemoteInput)
            ├── adb/AdbPairingService.kt   # Layanan latar depan singkat pairing
            ├── adb/AdbPairingCodeReceiver.kt  # Penerima kode dari notifikasi
            ├── model/Models.kt            # SecurityReport, HistoryEntry, InstalledAppInfo, RiskLevel
            ├── security/ApkAnalyzer.kt    # SHA-256, PackageInfo, signer, skor
            ├── security/InstalledAppsChecker.kt  # Daftar + detail aplikasi terinstal, sumber jujur
            ├── security/PermissionRisk.kt  # Daftar izin berbahaya + penjelasan
            ├── installer/PackageInstallerHelper.kt  # Session (sumber paket STORE) + fallback + receiver
            └── data/HistoryStore.kt       # Riwayat (SharedPreferences/JSON)
```

## Batasan

- **Bukan antivirus:** tidak memindai malware dengan database virus, tidak
  menjalankan APK di sandbox, dan tidak menjamin APK 100% aman. Skor risiko
  hanya berdasarkan izin, signer, dan versi.
- **Tidak bisa instal diam-diam:** Android selalu meminta persetujuan
  pengguna di layar sistem; `USER_ACTION_REQUIRED` disetel pada Session.
- **Sumber instalasi jujur:** nama installer yang tercatat sistem adalah
  nama aplikasi pemasangnya apa adanya (di sini `id.pla.installer`).
  Yang ditandai STORE adalah sumber paket sesi instalasinya, lewat
  `setPackageSource(PACKAGE_SOURCE_STORE)` di Android 12 ke atas.
  Nama installer tidak diubah menjadi Play Store, dan aplikasi ini
  tidak memalsukan sumber instalasi.
- **Sambungan ADB (tanpa Shizuku):** pola ADB bawaan diadaptasi dari
  repo pla-Manager (Pemisah Suara Mode Lanjutan) dan proyek SplitAudio
  (MIT); libadb-android dipakai di bawah Apache-2.0. Sambungan ADB
  memakai debugging nirkabel dan kunci RSA di folder privat aplikasi,
  mati sesudah HP dinyalakan ulang, dan harus disambungkan lagi.
  Lewat shell ADB, nama installer bisa diubah di Android sebelum 14,
  tapi di Android 14 ke atas paket asal tidak bisa diubah lagi, jadi
  hasilnya bisa berbeda tiap HP. Aplikasi ini tidak mengubah nama
  installer menjadi Play Store secara diam-diam, tidak menonaktifkan
  Play Protect, dan tidak memasang tanpa persetujuan pengguna.
- **Tidak bisa membaca crash log aplikasi lain:** aplikasi biasa tidak
  bisa membaca isi crash log aplikasi lain — izin `READ_LOGS` hanya
  untuk aplikasi sistem. Menu Aplikasi Terinstal karena itu memeriksa
  status yang bisa diamati (aktif/nonaktif, bisa dibuka atau tidak,
  versi, sumber instalasi, tanda tangan, dan izin), bukan isi log crash.
- **APK rusak / bukan APK** akan gagal di `getPackageArchiveInfo` dan
  ditolak dengan pesan error sebelum tombol Instal muncul.
- **Downgrade** (APK lebih lama dari yang terinstal) umumnya ditolak sistem
  Android walau pengguna menyetujui.
- **Android 14+** membatasi instalasi aplikasi yang menargetkan API sangat
  lama; sistem dapat memblokirnya (`STATUS_FAILURE_BLOCKED`).
- Riwayat hanya tersimpan lokal di perangkat (SharedPreferences) dan
  terhapus bila data aplikasi dihapus.

## Sistem desain PLA

Antarmuka memakai sistem desain PLA bersama di
`app/src/main/java/id/pla/design/PlaDesign.kt`: token warna Material
Design 3 terang dan gelap dari warna benih hijau PLA, skala huruf
baku, bentuk, jarak kelipatan 8dp, ikon garis buatan sendiri, dan
komponen baris daftar, tombol, serta banner status HIJAU/KUNING/MERAH.
Layar hanya menyusun komponen itu; tidak ada warna mentah dan tidak
ada ukuran karangan di kode layar. Standarnya sekelas
WhatsApp/Facebook/TikTok/Telegram — menu rapi tanpa nomor, teks layar
kerja pendek, penjelasan di Bantuan — dirancang dari tangan
tunanetra: satu baris daftar satu perhentian pembaca layar, target
sentuh besar, makna tidak pernah hanya dari warna. Berkas yang sama
menjadi fondasi untuk aplikasi PLA lain.

## Lisensi

Proyek contoh untuk pembelajaran. Gunakan dengan tanggung jawab.
