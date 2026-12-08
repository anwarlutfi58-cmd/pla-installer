package id.pla.installer.adb

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import kotlin.concurrent.thread

/**
 * Layanan latar depan singkat yang menjalankan penyambungan ADB
 * lewat AdbPairingWorker. Diadaptasi dari AdbPairingService di repo
 * pla-Manager. Berjalan sebagai layanan latar depan tipe dataSync
 * agar proses tidak dibunuh sistem selama penemuan mDNS + pemasangan
 * (bisa belasan detik), sementara pengguna tetap berada di layar kode
 * Debugging Nirkabel.
 */
class AdbPairingService : Service() {

    companion object {
        const val EXTRA_CODE = "pair_code"
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val code = intent?.getStringExtra(EXTRA_CODE).orEmpty()
        val notif = AdbPairingNotifier.buildProgress(this)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    AdbPairingNotifier.NOTIF_ID, notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                @Suppress("DEPRECATION")
                startForeground(AdbPairingNotifier.NOTIF_ID, notif)
            }
        } catch (_: Throwable) {
            // Bila layanan latar depan ditolak sistem, pekerjaan tetap
            // dicoba di benang ini.
        }
        thread {
            try {
                if (code.length == 6) AdbPairingWorker.run(applicationContext, code)
            } finally {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        stopForeground(STOP_FOREGROUND_DETACH)
                    } else {
                        @Suppress("DEPRECATION")
                        stopForeground(false)
                    }
                } catch (_: Throwable) {
                }
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }
}
