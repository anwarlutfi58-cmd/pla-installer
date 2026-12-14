package id.pla.installer.security

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import id.pla.installer.model.InstalledComparison
import id.pla.installer.model.PermissionInfo
import id.pla.installer.model.RiskLevel
import id.pla.installer.model.SecurityReport
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.security.MessageDigest

/**
 * Menganalisis file APK sebelum instalasi.
 *
 * Langkah: salin Uri SAF ke file cache -> hitung SHA-256 ->
 * getPackageArchiveInfo -> daftar permission -> info signer ->
 * bandingkan dengan aplikasi terinstal -> skor risiko.
 */
class ApkAnalyzer(private val context: Context) {

    data class AnalysisInput(val cachedFile: File, val fileName: String, val fileSizeBytes: Long)

    /** Salin Uri (SAF) ke cache internal agar bisa dibaca PackageManager. */
    fun copyToCache(uri: Uri, displayName: String): AnalysisInput {
        val safeName = displayName.ifBlank { "apk_${System.currentTimeMillis()}.apk" }
        val dir = File(context.cacheDir, "apk").apply { mkdirs() }
        val out = File(dir, safeName)
        context.contentResolver.openInputStream(uri)?.use { input ->
            out.outputStream().use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("Tidak bisa membaca file APK yang dipilih.")
        return AnalysisInput(out, safeName, out.length())
    }

    fun sha256(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(8192)
        var read: Int
        while (input.read(buffer).also { read = it } != -1) {
            digest.update(buffer, 0, read)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun analyze(input: AnalysisInput): SecurityReport {
        val sha = FileInputStream(input.cachedFile).use { sha256(it) }
        val pm = context.packageManager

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

        val archiveInfo: PackageInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(input.cachedFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(input.cachedFile.absolutePath, flags)
        }
        requireNotNull(archiveInfo) { "File bukan APK yang valid atau rusak." }

        val appInfo = archiveInfo.applicationInfo
        val appName = appInfo?.let { pm.getApplicationLabel(it).toString() } ?: archiveInfo.packageName
        val versionName = archiveInfo.versionName
        val versionCode: Long = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            archiveInfo.versionCode.toLong()
        }

        // --- Permission ---
        val requested = archiveInfo.requestedPermissions?.toList().orEmpty()
        val permissions = requested.map { name ->
            val risk = PermissionRisk.lookup(name)
            PermissionInfo(
                name = name,
                isDangerous = risk != null,
                riskExplanation = PermissionRisk.explanation(name)
            )
        }
        val dangerous = permissions.filter { it.isDangerous }
        val veryDangerous = requested.filter {
            (PermissionRisk.lookup(it)?.weight ?: 0) >= 3
        }

        // --- Signer ---
        val signerInfo = describeSigner(archiveInfo)

        // --- Perbandingan dengan aplikasi terinstal ---
        val comparison = compareInstalled(archiveInfo.packageName, versionName, versionCode)

        // --- Skor risiko 0-100 ---
        var score = 0
        val reasons = mutableListOf<String>()

        dangerous.forEach { p ->
            score += (PermissionRisk.lookup(p.name)?.weight ?: 1) * 5
        }
        if (veryDangerous.isNotEmpty()) {
            reasons.add("${veryDangerous.size} izin sangat berbahaya")
        }
        if (dangerous.isNotEmpty()) {
            reasons.add("${dangerous.size} izin berbahaya dari ${requested.size} izin")
        } else {
            reasons.add("Tidak ada izin berbahaya dikenal")
        }
        if (signerInfo.contains("tidak diketahui", ignoreCase = true) ||
            signerInfo.contains("tidak tersedia", ignoreCase = true)
        ) {
            score += 15
            reasons.add("Tanda tangan tidak terverifikasi")
        } else {
            reasons.add("Tanda tangan terbaca")
        }
        when (comparison.comparison) {
            "LAMA" -> {
                score += 10
                reasons.add("Versi lebih lama, downgrade berisiko")
            }
            "SAMA" -> reasons.add("Versi sama dengan terpasang")
            "BARU" -> reasons.add("Versi lebih baru dari terpasang")
            "BELUM_TERINSTAL" -> reasons.add("Belum pernah terpasang")
        }
        if (input.fileSizeBytes <= 0L) {
            score += 5
            reasons.add("Ukuran berkas tidak terbaca")
        }

        val level = when {
            score >= 50 -> RiskLevel.BERISIKO
            score >= 20 -> RiskLevel.HATI_HATI
            else -> RiskLevel.AMAN
        }
        val finalScore = score.coerceIn(0, 100)

        return SecurityReport(
            packageName = archiveInfo.packageName,
            appName = appName,
            versionName = versionName,
            versionCode = versionCode,
            sha256 = sha,
            fileName = input.fileName,
            fileSizeBytes = input.fileSizeBytes,
            permissions = permissions,
            dangerousCount = dangerous.size,
            signerInfo = signerInfo,
            comparison = comparison,
            riskLevel = level,
            riskScore = finalScore,
            reasons = reasons
        )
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
            "Tidak dapat dibaca"
        }
    }

    private fun compareInstalled(
        packageName: String,
        versionName: String?,
        versionCode: Long
    ): InstalledComparison {
        return try {
            val pm = context.packageManager
            val installed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0)
            }
            val installedCode: Long = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                installed.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                installed.versionCode.toLong()
            }
            val cmp = when {
                versionCode > installedCode -> "BARU"
                versionCode < installedCode -> "LAMA"
                else -> "SAMA"
            }
            InstalledComparison(
                isInstalled = true,
                installedVersionName = installed.versionName,
                installedVersionCode = installedCode,
                comparison = cmp
            )
        } catch (_: PackageManager.NameNotFoundException) {
            InstalledComparison(
                isInstalled = false,
                installedVersionName = null,
                installedVersionCode = null,
                comparison = "BELUM_TERINSTAL"
            )
        }
    }
}
