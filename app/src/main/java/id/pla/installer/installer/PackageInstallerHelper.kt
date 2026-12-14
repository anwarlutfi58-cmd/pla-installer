package id.pla.installer.installer

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream

/**
 * Instalasi memakai PackageInstaller API (Session) sebagai jalur utama.
 * Fallback: Intent ACTION_VIEW + FileProvider.
 *
 * Catatan: instalasi di Android SELALU membutuhkan persetujuan pengguna
 * (layar sistem). Aplikasi ini tidak bisa memaksa instalasi diam-diam.
 *
 * Sumber paket yang jujur (Android 12 / API 31 ke atas): sesi instalasi
 * menandai sumber paket sebagai STORE lewat
 * SessionParams.setPackageSource(PackageInstaller.PACKAGE_SOURCE_STORE),
 * karena PLA Installer memang bertindak sebagai toko. Nama installer
 * TETAP "PLA Installer" (id.pla.installer) dan TIDAK diubah menjadi
 * Play Store. Mengubah nama installer menjadi com.android.vending
 * tidak bisa dilakukan aplikasi biasa: PackageManager.setInstallerPackageName
 * melempar SecurityException bila nama installer tidak ditandatangani
 * dengan sertifikat yang sama, dan pemalsuan hanya bisa di perangkat
 * yang sudah di-root. Kode ini tidak mencoba cara itu.
 */
class PackageInstallerHelper(private val context: Context) {

    companion object {
        const val ACTION_STATUS = "id.pla.installer.INSTALL_STATUS"
        const val EXTRA_SESSION_ID = "session_id"
    }

    sealed interface InstallResult {
        data class Started(val sessionId: Int) : InstallResult
        data class Fallback(val reason: String) : InstallResult
    }

    /** Jalur utama: PackageInstaller Session. */
    fun installWithSession(apkFile: File): InstallResult {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Jujur: PLA Installer bertindak sebagai toko, jadi sumber paket ditandai STORE.
            // Nama installer tetap id.pla.installer, tidak diubah menjadi Play Store.
            // setPackageSource baru ada di API 33.
            params.setPackageSource(PackageInstaller.PACKAGE_SOURCE_STORE)
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            FileInputStream(apkFile).use { input ->
                session.openWrite("package", 0, apkFile.length()).use { output ->
                    input.copyTo(output)
                    session.fsync(output)
                }
            }
            val intent = Intent(ACTION_STATUS).apply {
                setPackage(context.packageName)
                putExtra(EXTRA_SESSION_ID, sessionId)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val pi = PendingIntent.getBroadcast(context, sessionId, intent, flags)
            session.commit(pi.intentSender)
        }
        return InstallResult.Started(sessionId)
    }

    /** Fallback: Intent ACTION_VIEW dengan FileProvider. */
    fun installWithIntent(apkFile: File): Intent {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}

/** Menerima callback status dari PackageInstaller Session. */
class InstallStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != PackageInstallerHelper.ACTION_STATUS) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        val sessionId = intent.getIntExtra(PackageInstallerHelper.EXTRA_SESSION_ID, -1)
        // Hasil diteruskan lagi sebagai broadcast lokal agar MainActivity bisa menampilkan.
        // MainActivity mendaftarkan receiver dinamis untuk ACTION yang sama dengan extra ini.
        // Di sini kita hanya mencatat; status final juga diproses di MainActivity
        // melalui receiver dinamis yang didaftarkan di sana.
        android.util.Log.i(
            "PLAInstaller",
            "Install status session=$sessionId status=$status message=$message"
        )
        @Suppress("UNUSED_VARIABLE")
        val ignored = status
    }
}
