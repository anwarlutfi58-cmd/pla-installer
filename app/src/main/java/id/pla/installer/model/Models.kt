package id.pla.installer.model

import org.json.JSONArray
import org.json.JSONObject

/** Tingkat risiko hasil pemeriksaan keamanan. */
enum class RiskLevel(val label: String) {
    AMAN("Aman"),
    HATI_HATI("Hati-hati"),
    BERISIKO("Berisiko")
}

data class PermissionInfo(
    val name: String,
    val isDangerous: Boolean,
    val riskExplanation: String
)

data class InstalledComparison(
    val isInstalled: Boolean,
    val installedVersionName: String?,
    val installedVersionCode: Long?,
    /** "BARU" = APK lebih baru, "LAMA" = APK lebih lama, "SAMA" = versi sama, "BELUM_TERINSTAL". */
    val comparison: String
)

data class SecurityReport(
    val packageName: String,
    val appName: String,
    val versionName: String?,
    val versionCode: Long,
    val sha256: String,
    val fileName: String,
    val fileSizeBytes: Long,
    val permissions: List<PermissionInfo>,
    val dangerousCount: Int,
    val signerInfo: String,
    val comparison: InstalledComparison,
    val riskLevel: RiskLevel,
    val riskScore: Int, // 0-100, makin tinggi makin berisiko
    val reasons: List<String>,
    val checkedAtMillis: Long = System.currentTimeMillis()
)

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val versionName: String?,
    val versionCode: Long,
    val firstInstallTimeMillis: Long,
    val lastUpdateTimeMillis: Long,
    /** Label jujur dari sumber instalasi: "Play Store", "PLA Installer", "Sumber lain", atau "Tidak diketahui". */
    val installSourceLabel: String,
    /** Nama paket installer aslinya bila diketahui, contoh "com.android.vending". */
    val installSourcePackage: String?,
    val isEnabled: Boolean,
    val canLaunch: Boolean,
    val permissions: List<PermissionInfo>,
    val dangerousCount: Int,
    val signerInfo: String,
    val isHealthy: Boolean,
    val healthReasons: List<String>
)

data class HistoryEntry(
    val packageName: String,
    val appName: String,
    val versionName: String?,
    val sha256: String,
    val riskLevel: String,
    val riskScore: Int,
    val timestampMillis: Long,
    /** "DIPERIKSA", "TERINSTAL", "GAGAL", "DIBATALKAN" */
    val result: String,
    /** Jalur instalasi yang dipakai: "Biasa" atau "ADB" (ADB tersambung saat instalasi dimulai). */
    val installMethod: String = "Biasa"
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("packageName", packageName)
        put("appName", appName)
        put("versionName", versionName ?: "")
        put("sha256", sha256)
        put("riskLevel", riskLevel)
        put("riskScore", riskScore)
        put("timestampMillis", timestampMillis)
        put("result", result)
        put("installMethod", installMethod)
    }

    companion object {
        fun fromJson(o: JSONObject) = HistoryEntry(
            packageName = o.optString("packageName"),
            appName = o.optString("appName"),
            versionName = o.optString("versionName").ifEmpty { null },
            sha256 = o.optString("sha256"),
            riskLevel = o.optString("riskLevel"),
            riskScore = o.optInt("riskScore"),
            timestampMillis = o.optLong("timestampMillis"),
            result = o.optString("result"),
            installMethod = o.optString("installMethod", "Biasa").ifEmpty { "Biasa" }
        )

        fun listToJson(list: List<HistoryEntry>): String {
            val arr = JSONArray()
            list.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }

        fun listFromJson(raw: String): List<HistoryEntry> {
            if (raw.isBlank()) return emptyList()
            return try {
                val arr = JSONArray(raw)
                (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}
