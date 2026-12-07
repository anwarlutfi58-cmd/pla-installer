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
   - Fallback: `Intent.ACTION_VIEW` + `FileProvider` bila Session gagal dimulai.
   - Meminta izin `REQUEST_INSTALL_PACKAGES` (`canRequestPackageInstalls()`):
     bila belum diizinkan, pengguna diarahkan ke
     Pengaturan → *Izinkan instalasi dari sumber ini*.
4. **Riwayat** — log pemeriksaan & instalasi (nama paket, versi, SHA-256,
   skor, waktu, hasil: DIPERIKSA / TERINSTAL / GAGAL / DIBATALKAN) disimpan
   di `SharedPreferences` sebagai JSON (maks. 100 entri, terbaru di depan)
   dan ditampilkan di layar Riwayat. Bisa dihapus dari layar tersebut.
5. **UI** — Jetpack Compose, 3 layar dalam satu `MainActivity`:
   Beranda (pilih APK) → Hasil Pemeriksaan Keamanan → Riwayat.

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

Untuk release (tanpa signing, perlu konfigurasi keystore sendiri):

```bash
./gradlew assembleRelease
```

### Build otomatis oleh robot GitHub (tanpa perlu build di komputer sendiri)

Setiap push ke cabang `main` menjalankan workflow **Android CI**
(`.github/workflows/android.yml`): robot GitHub menyiapkan JDK 17 +
Android SDK, menjalankan `./gradlew assembleDebug`, lalu mengunggah
`app-debug.apk` sebagai artifact bernama **app-debug**. Caranya:

1. Buka repo di GitHub → tab **Actions** → pilih run **Android CI**
   terbaru → bila hijau, unduh artifact **app-debug**.
2. Di dalam artifact ada `app-debug.apk`, siap dipasang di perangkat
   Android (min. Android 8.0 / API 26).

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
            ├── MainActivity.kt            # Compose: Beranda, Hasil, Riwayat
            ├── model/Models.kt            # SecurityReport, HistoryEntry, RiskLevel
            ├── security/ApkAnalyzer.kt    # SHA-256, PackageInfo, signer, skor
            ├── security/PermissionRisk.kt  # Daftar izin berbahaya + penjelasan
            ├── installer/PackageInstallerHelper.kt  # Session + fallback + receiver
            └── data/HistoryStore.kt       # Riwayat (SharedPreferences/JSON)
```

## Batasan

- **Bukan antivirus:** tidak memindai malware dengan database virus, tidak
  menjalankan APK di sandbox, dan tidak menjamin APK 100% aman. Skor risiko
  hanya berdasarkan izin, signer, dan versi.
- **Tidak bisa instal diam-diam:** Android selalu meminta persetujuan
  pengguna di layar sistem; `USER_ACTION_REQUIRED` disetel pada Session.
- **APK rusak / bukan APK** akan gagal di `getPackageArchiveInfo` dan
  ditolak dengan pesan error sebelum tombol Instal muncul.
- **Downgrade** (APK lebih lama dari yang terinstal) umumnya ditolak sistem
  Android walau pengguna menyetujui.
- **Android 14+** membatasi instalasi aplikasi yang menargetkan API sangat
  lama; sistem dapat memblokirnya (`STATUS_FAILURE_BLOCKED`).
- Riwayat hanya tersimpan lokal di perangkat (SharedPreferences) dan
  terhapus bila data aplikasi dihapus.

## Lisensi

Proyek contoh untuk pembelajaran. Gunakan dengan tanggung jawab.
