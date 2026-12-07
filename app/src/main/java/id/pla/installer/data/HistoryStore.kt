package id.pla.installer.data

import android.content.Context
import android.content.SharedPreferences
import id.pla.installer.model.HistoryEntry

/**
 * Riwayat pemeriksaan & instalasi, disimpan sederhana di SharedPreferences
 * sebagai JSON (tanpa dependensi Room, agar build ringan dan andal).
 * Entri terbaru di depan, maksimal 100 entri.
 */
class HistoryStore(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("pla_installer_history", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_ENTRIES = "entries"
        private const val MAX_ENTRIES = 100
    }

    fun load(): List<HistoryEntry> =
        HistoryEntry.listFromJson(prefs.getString(KEY_ENTRIES, "") ?: "")
            .sortedByDescending { it.timestampMillis }

    fun add(entry: HistoryEntry) {
        val updated = (listOf(entry) + load()).take(MAX_ENTRIES)
        prefs.edit().putString(KEY_ENTRIES, HistoryEntry.listToJson(updated)).apply()
    }

    fun clear() {
        prefs.edit().remove(KEY_ENTRIES).apply()
    }
}
