package id.pla.installer.security

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/**
 * Membongkar APK sebagai arsip ZIP: daftar isi arsip apa adanya.
 *
 * Ini BUKAN decompiler: hanya menampilkan nama, ukuran, dan isi teks
 * entri yang memang berupa teks. Kode Java / DEX tidak bisa
 * di-decompile dari sini.
 */
data class ApkEntry(
    val name: String,
    val size: Long,
    val compressedSize: Long,
    val method: Int
) {
    val methodLabel: String
        get() = when (method) {
            ZipEntry.STORED -> "STORED"
            ZipEntry.DEFLATED -> "DEFLATED"
            else -> "Metode $method"
        }
    val isDirectory: Boolean
        get() = name.endsWith("/")
}

class ApkUnpacker {

    /** Daftar lengkap semua entri arsip, diurutkan berdasarkan path. */
    fun listEntries(apkFile: File): List<ApkEntry> {
        ZipFile(apkFile).use { zip ->
            return zip.entries().asSequence()
                .map { e ->
                    ApkEntry(
                        name = e.name,
                        size = e.size.coerceAtLeast(0L),
                        compressedSize = e.compressedSize.coerceAtLeast(0L),
                        method = e.method
                    )
                }
                .sortedBy { it.name }
                .toList()
        }
    }

    /**
     * Baca isi teks satu entri, dibatasi [maxBytes] (bawaan 200 KB).
     * Mengembalikan null bila entri tidak ada, berupa direktori,
     * atau isinya bukan teks yang bisa dibaca.
     */
    fun readTextEntry(apkFile: File, entryName: String, maxBytes: Int = 200 * 1024): String? {
        ZipFile(apkFile).use { zip ->
            val entry = zip.getEntry(entryName) ?: return null
            if (entry.isDirectory) return null
            zip.getInputStream(entry).use { input ->
                // Baca manual dengan batas (tanpa readNBytes yang baru
                // ada di API 33, supaya tetap jalan di minSdk 26).
                val buffer = ByteArray(8192)
                val out = java.io.ByteArrayOutputStream()
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    val take = minOf(read, maxBytes + 1 - total)
                    if (take > 0) {
                        out.write(buffer, 0, take)
                        total += take
                    }
                    if (total > maxBytes) break
                }
                val bytes = out.toByteArray()
                if (bytes.isEmpty()) return ""
                if (bytes.size > maxBytes) {
                    return String(bytes, 0, maxBytes, Charsets.UTF_8) +
                        "\n\n[Isi dipotong, hanya 200 KB pertama yang ditampilkan.]"
                }
                // Bila ada byte nol, isinya biner, bukan teks.
                if (bytes.any { it == 0.toByte() }) return null
                return String(bytes, Charsets.UTF_8)
            }
        }
    }

    companion object {
        /** Ekstensi yang isinya teks dan aman ditampilkan apa adanya. */
        fun isTextEntry(name: String): Boolean {
            val lower = name.lowercase()
            return lower.endsWith(".txt") || lower.endsWith(".json") ||
                lower.endsWith(".properties") || lower.endsWith(".mf") ||
                lower.endsWith(".xml")
        }
    }
}
