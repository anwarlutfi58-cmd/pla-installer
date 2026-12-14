package id.pla.installer.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import id.pla.installer.model.InstalledAppInfo
import id.pla.installer.model.PermissionInfo
import java.security.MessageDigest

/**
 * Memeriksa aplikasi yang sudah terpasang di perangkat.
 *
 * Yang dicek adalah hal yang diizinkan Android untuk aplikasi biasa:
 * nama, paket, versi, waktu instal dan update terakhir, sumber instalasi
 * (jujur, apa adanya), aktif/nonaktif, bisa dibuka atau tidak, izin
 * berbahaya, dan sidik jari signer.
 *
 * Yang TIDAK dicek: isi crash log aplikasi lain. Aplikasi biasa tidak
 * bisa membaca crash log aplikasi lain — izin READ_LOGS hanya untuk
 * aplikasi sistem. Jadi "error" di sini berarti status yang bisa
 * diamati (nonaktif, tidak bisa dibuka, sumber tidak diketahui dengan
 * banyak izin berbahaya), bukan isi log crash.
 *
 * Sumber instalasi TIDAK PERNAH dipalsukan: label berasal langsung dari
 * PackageManager.getInstallSourceInfo (API 30+) atau
 * getInstallerPackageName sebagai fallback. Kode ini tidak menyembunyikan
 * installer, tidak menonaktifkan Play Protect, dan tidak memasang
 * aplikasi diam-diam.
 */
class InstalledAppsChecker(private val context: Context) {

    /** Daftar aplikasi yang dipasang pengguna (bukan aplikasi sistem), diurutkan berdasarkan nama. */
    fun listUserInstalledApps(): List<InstalledAppInfo> {
        val pm = context.packageManager
        val packages = installedPackages(pm)
        return packages.mapNotNull { info ->
            val appInfo = info.applicationInfo ?: return@mapNotNull null
            // Lewati aplikasi sistem, kecuali yang sudah diperbarui pengguna.
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val isUpdatedSystem = (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            if (isSystem && !isUpdatedSystem) return@mapNotNull null
            buildInfo(pm, info)
        }.sortedBy { it.appName.lowercase() }
    }

    /** Detail satu aplikasi terinstal, atau null bila tidak ditemukan. */
    fun getInstalledApp(packageName: String): InstalledAppInfo? {
        return try {
            val pm = context.packageManager
            val info = packageInfo(pm, packageName) ?: return null
            buildInfo(pm, info)
        } catch (_: Exception) {
            null
        }
    }

    private fun installedPackages(pm: PackageManager): List<PackageInfo> {
        // SigningInfo baru ada di API 28; di bawahnya pakai
        // GET_SIGNATURES lama supaya minSdk 26 tidak jatuh.
        val flags = PackageManager.GET_PERMISSIONS or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                @Suppress("DEPRECATION")
                PackageManager.GET_SIGNATURES
            }) or
            PackageManager.GET_META_DATA
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledPackages(flags)
        }
    }

    private fun packageInfo(pm: PackageManager, packageName: String): PackageInfo? {
        // SigningInfo baru ada di API 28; di bawahnya pakai
        // GET_SIGNATURES lama supaya minSdk 26 tidak jatuh.
        val flags = PackageManager.GET_PERMISSIONS or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                @Suppress("DEPRECATION")
                PackageManager.GET_SIGNATURES
            }) or
            PackageManager.GET_META_DATA
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, flags)
            }
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    private fun buildInfo(pm: PackageManager, info: PackageInfo): InstalledAppInfo {
        val appInfo = info.applicationInfo
        val appName = appInfo?.let { pm.getApplicationLabel(it).toString() } ?: info.packageName
        val versionName = info.versionName
        val versionCode: Long = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
        val isEnabled = appInfo?.enabled ?: true
        val canLaunch = pm.getLaunchIntentForPackage(info.packageName) != null

        val requested = info.requestedPermissions?.toList().orEmpty()
        val permissions = requested.map { name ->
            PermissionInfo(
                name = name,
                isDangerous = PermissionRisk.lookup(name) != null,
                riskExplanation = PermissionRisk.explanation(name)
            )
        }
        val dangerousCount = permissions.count { it.isDangerous }
        val signerInfo = describeSigner(info)
        val (sourceLabel, sourcePackage) = installSource(pm, info.packageName)

        // Penilaian sehat: merah hanya bila ada masalah yang bisa diamati.
        val reasons = mutableListOf<String>()
        var healthy = true
        if (!isEnabled) {
            healthy = false
            reasons.add("Nonaktif, aktifkan di Pengaturan")
        } else {
            reasons.add("Aktif")
        }
        if (!canLaunch) {
            healthy = false
            reasons.add("Tidak bisa dibuka")
        } else {
            reasons.add("Bisa dibuka")
        }
        if (sourceLabel == "Tidak diketahui" && dangerousCount >= 3) {
            healthy = false
            reasons.add(
                "Sumber tidak diketahui, $dangerousCount izin berbahaya"
            )
        } else if (sourceLabel == "Tidak diketahui") {
            reasons.add("Sumber tidak diketahui")
        } else {
            reasons.add("Sumber: $sourceLabel")
        }
        if (dangerousCount == 0) {
            reasons.add("Tidak ada izin berbahaya dikenal")
        } else {
            reasons.add("$dangerousCount izin berbahaya dari ${permissions.size} izin")
        }
        if (signerInfo.contains("tidak diketahui", ignoreCase = true) ||
            signerInfo.contains("tidak tersedia", ignoreCase = true)
        ) {
            reasons.add("Tanda tangan tidak terverifikasi")
        } else {
            reasons.add("Tanda tangan terbaca")
        }

        return InstalledAppInfo(
            packageName = info.packageName,
            appName = appName,
            versionName = versionName,
            versionCode = versionCode,
            firstInstallTimeMillis = info.firstInstallTime,
            lastUpdateTimeMillis = info.lastUpdateTime,
            installSourceLabel = sourceLabel,
            installSourcePackage = sourcePackage,
            isEnabled = isEnabled,
            canLaunch = canLaunch,
            permissions = permissions,
            dangerousCount = dangerousCount,
            signerInfo = signerInfo,
            isHealthy = healthy,
            healthReasons = reasons
        )
    }

    /**
     * Sumber instalasi yang jujur. Tidak ada pemetaan palsu: paket
     * "com.android.vending" adalah Play Store, paket PLA Installer
     * adalah aplikasi ini sendiri, sisanya dilaporkan sebagai
     * "Sumber lain" beserta nama paket aslinya.
     */
    private fun installSource(pm: PackageManager, packageName: String): Pair<String, String?> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val source = pm.getInstallSourceInfo(packageName)
                val installerPkg = source.installingPackageName
                    ?: source.initiatingPackageName
                    ?: source.originatingPackageName
                return labelFor(installerPkg) to installerPkg
            } catch (_: Exception) {
                // Lanjut ke fallback di bawah.
            }
        }
        return try {
            @Suppress("DEPRECATION")
            val installerPkg = pm.getInstallerPackageName(packageName)
            labelFor(installerPkg) to installerPkg
        } catch (_: Exception) {
            "Tidak diketahui" to null
        }
    }

    private fun labelFor(installerPackage: String?): String {
        return when (installerPackage) {
            null -> "Tidak diketahui"
            "com.android.vending" -> "Play Store"
            "id.pla.installer" -> "PLA Installer"
            else -> "Sumber lain"
        }
    }

    private fun describeSigner(info: PackageInfo): String {
        return try {
            val certs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.signingInfo?.apkContentsSigners
            } else {
                @Suppress("DEPRECATION")
                info.signatures
            }
            if (certs.isNullOrEmpty()) {
                "Tidak tersedia / tidak diketahui"
            } else {
                val first = certs.first()
                val md = MessageDigest.getInstance("SHA-256")
                val fp = md.digest(first.toByteArray())
                    .joinToString("") { "%02x".format(it) }
                "Terbaca, SHA-256 ${fp.take(16)}…"
            }
        } catch (e: Exception) {
            "Tidak dapat dibaca: ${e.message}"
        }
    }
}
