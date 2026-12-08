package id.pla.installer.adb

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import kotlin.concurrent.thread

/**
 * Penerima kode penyambungan ADB yang diketik pengguna di KOLOM
 * NOTIFIKASI (RemoteInput) — diadaptasi dari AdbPairingCodeReceiver
 * di repo pla-Manager. Pengguna TIDAK meninggalkan layar kode di
 * Debugging Nirkabel; ia menarik tirai notifikasi, mengetik kode
 * 6 angka di notifikasi PLA Installer, dan kode itu tiba di sini.
 *
 * Kode yang sah diteruskan ke [AdbPairingService] (layanan latar
 * depan) yang menjalankan pemasangan; bila layanan itu ditolak
 * sistem, pekerjaan dijalankan langsung di benang latar penerima
 * ini lewat goAsync sebagai cadangan.
 */
class AdbPairingCodeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AdbPairingNotifier.ACTION_CODE) return
        val results = RemoteInput.getResultsFromIntent(intent) ?: return
        val code = results.getCharSequence(AdbPairingNotifier.KEY_CODE)
            ?.toString()?.trim().orEmpty()
        if (code.length != 6 || !code.all { it.isDigit() }) {
            AdbPairingNotifier.showCodeEntry(
                context,
                "Kodenya harus 6 angka persis seperti di jendela penyambungan. " +
                    "Ketik ulang kodenya lewat tombol Kirim Kode di notifikasi ini."
            )
            return
        }
        AdbPairingNotifier.showProgress(context)
        val svc = Intent(context, AdbPairingService::class.java)
            .putExtra(AdbPairingService.EXTRA_CODE, code)
        try {
            ContextCompat.startForegroundService(context, svc)
        } catch (_: Throwable) {
            val pending = goAsync()
            thread {
                try {
                    AdbPairingWorker.run(context.applicationContext, code)
                } finally {
                    pending.finish()
                }
            }
        }
    }
}
