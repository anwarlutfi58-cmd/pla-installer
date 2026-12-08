package id.pla.installer.adb

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import id.pla.installer.MainActivity

/**
 * Notifikasi penyambungan ADB PLA Installer — diadaptasi dari
 * AdbPairingNotifier di repo pla-Manager.
 *
 * Masalah yang diatasi: kode 6 angka hanya bisa dibaca di layar
 * Debugging Nirkabel (Opsi Pengembang), tetapi harus diketik di kolom
 * DALAM aplikasi — begitu pengguna keluar dari layar kode itu untuk
 * membuka aplikasi, jendela penyambungan bisa tertutup dan pairing
 * gagal. Alur ini memasang NOTIFIKASI berisi KOLOM ISIAN KODE
 * (RemoteInput): pengguna menarik tirai notifikasi dan mengetik
 * kodenya DI NOTIFIKASI ITU tanpa meninggalkan layar kode.
 */
object AdbPairingNotifier {

    const val ACTION_CODE = "id.pla.installer.ADB_PAIRING_CODE"
    const val KEY_CODE = "pair_code"
    const val NOTIF_ID = 7701
    const val CHANNEL_ID = "pla_installer_pairing_channel"

    private fun manager(ctx: Context): NotificationManager =
        ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    /** Kanal khusus pairing (kepentingan tinggi agar mudah ditemukan TalkBack). */
    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID, "Penyambungan ADB",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Kolom kode dan hasil penyambungan ADB PLA Installer"
                setShowBadge(false)
            }
            manager(ctx).createNotificationChannel(ch)
        }
    }

    private fun openScreenIntent(ctx: Context): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            ctx, 7702, i,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    /** PendingIntent siaran eksplisit ke penerima kode (MUTABLE agar RemoteInput bisa menyelipkan teks). */
    private fun codePendingIntent(ctx: Context): PendingIntent {
        val i = Intent(ctx, AdbPairingCodeReceiver::class.java).setAction(ACTION_CODE)
        return PendingIntent.getBroadcast(
            ctx, NOTIF_ID, i,
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun codeAction(ctx: Context): NotificationCompat.Action {
        val remoteInput = RemoteInput.Builder(KEY_CODE)
            .setLabel("Kode penyambungan 6 angka")
            .build()
        return NotificationCompat.Action.Builder(
            android.R.drawable.ic_dialog_info, "Kirim Kode", codePendingIntent(ctx)
        ).addRemoteInput(remoteInput).build()
    }

    private fun baseBuilder(ctx: Context, text: String): NotificationCompat.Builder =
        NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Sambungkan ADB — PLA Installer")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openScreenIntent(ctx))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

    /** Pasang notifikasi berisi kolom kode. [note] menggantikan teks petunjuk bawaan. */
    fun showCodeEntry(ctx: Context, note: String? = null) {
        ensureChannel(ctx)
        val text = note
            ?: "Kode 6 angka sedang tampil di layar Debugging Nirkabel. " +
            "Ketik kodenya lewat tombol Kirim Kode di notifikasi ini — " +
            "Anda tidak perlu keluar dari layar kode itu. Bila jendela " +
            "kodenya belum tampil: di Debugging Nirkabel, ketuk " +
            "\"Sambungkan perangkat dengan kode penyambungan\"."
        val notif = baseBuilder(ctx, text)
            .addAction(codeAction(ctx))
            .setOngoing(true)
            .setAutoCancel(false)
            .build()
        try {
            manager(ctx).notify(NOTIF_ID, notif)
        } catch (_: Throwable) {
        }
    }

    /** Bangun notifikasi tahap "sedang memasangkan" (dipakai juga sebagai notifikasi layanan latar). */
    fun buildProgress(ctx: Context): Notification {
        ensureChannel(ctx)
        return baseBuilder(
            ctx,
            "Kode diterima. Sedang memasangkan dan menyambung ADB di latar… " +
                "Biarkan jendela kode di Debugging Nirkabel tetap terbuka sampai ada pemberitahuan hasil."
        )
            .setOngoing(true)
            .setAutoCancel(false)
            .build()
    }

    fun showProgress(ctx: Context) {
        try {
            manager(ctx).notify(NOTIF_ID, buildProgress(ctx))
        } catch (_: Throwable) {
        }
    }

    /** Batalkan notifikasi pairing (dipanggil begitu ADB tersambung). */
    fun cancel(ctx: Context) {
        try {
            manager(ctx).cancel(NOTIF_ID)
        } catch (_: Throwable) {
        }
    }
}
