package id.pla.installer.adb

import android.content.Context
import io.github.muntashirakon.adb.android.AdbMdns
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Pekerjaan penyambungan ADB: dijalankan di benang latar oleh
 * AdbPairingService (atau langsung dari layar Sambungan ADB).
 * Diadaptasi dari AdbPairingWorker di repo pla-Manager.
 *
 * Alurnya: temukan jendela penyambungan lewat mDNS (layanan TLS
 * pairing yang diiklankan Android selama jendela kode di Debugging
 * Nirkabel terbuka), lalu [InstallerAdb.pair], [InstallerAdb.ensure],
 * [InstallerAdb.grantSecure].
 *
 * Panggil HANYA dari benang latar: fungsi ini memblokir sampai
 * penemuan selesai atau habis waktu (paling lama ±25 detik),
 * ditambah waktu pemasangan dan penyambungan.
 *
 * Mengembalikan true bila pairing + sambungan berhasil.
 */
object AdbPairingWorker {

    fun run(ctx: Context, code: String): Boolean {
        val appCtx = ctx.applicationContext
        InstallerAdb.init(appCtx)
        AdbPairingNotifier.showProgress(appCtx)

        // ---- temukan jendela penyambungan lewat mDNS ----
        val foundHost = AtomicReference<String?>(null)
        val foundPort = AtomicInteger(-1)
        val latch = CountDownLatch(1)
        val mdns = AdbMdns(appCtx, AdbMdns.SERVICE_TYPE_TLS_PAIRING) { host, port ->
            if (host != null && port > 0) {
                foundHost.set(host.hostAddress)
                foundPort.set(port)
                latch.countDown()
            }
        }
        var started = false
        try {
            mdns.start()
            started = true
        } catch (_: Throwable) {
        }
        if (started) {
            try {
                latch.await(25, TimeUnit.SECONDS)
            } catch (_: InterruptedException) {
            }
            try {
                mdns.stop()
            } catch (_: Throwable) {
            }
        }
        val port = foundPort.get()
        if (port <= 0) {
            AdbPairingNotifier.showCodeEntry(
                appCtx,
                "Penyambungan belum berhasil: jendela kode tidak ditemukan. " +
                    "Pastikan jendela kode 6 angka di Debugging Nirkabel MASIH TERBUKA, " +
                    "lalu ketik ulang kodenya lewat tombol Kirim Kode di notifikasi ini."
            )
            return false
        }
        val host = foundHost.get() ?: "127.0.0.1"

        // ---- pasangkan dengan kode ----
        val err = InstallerAdb.pair(host, port, code)
        if (err != null) {
            AdbPairingNotifier.showCodeEntry(
                appCtx,
                "Penyambungan belum berhasil ($err). Kodenya mungkin sudah kedaluwarsa " +
                    "karena jendela kode tertutup atau dibuka ulang — tampilkan kode baru " +
                    "di Debugging Nirkabel, lalu ketik kode barunya lewat tombol Kirim Kode " +
                    "di notifikasi ini."
            )
            return false
        }

        // ---- sambungkan dan beri izin ke diri sendiri ----
        val ok = InstallerAdb.ensure(15_000)
        if (ok) InstallerAdb.grantSecure()
        if (!ok) {
            AdbPairingNotifier.showCodeEntry(
                appCtx,
                "Kode diterima dan pemasangan berhasil, tetapi sambungan ADB belum jadi. " +
                    "Pastikan Debugging Nirkabel menyala, lalu ketuk Sambungkan di " +
                    "layar Sambungan ADB."
            )
            return false
        }

        // Notifikasi pairing TIDAK menetap: begitu ADB tersambung,
        // notifikasi kolom kode ini DIBATALKAN. Keadaan tersambung
        // terbaca di layar Sambungan ADB.
        AdbPairingNotifier.cancel(appCtx)
        return true
    }
}
