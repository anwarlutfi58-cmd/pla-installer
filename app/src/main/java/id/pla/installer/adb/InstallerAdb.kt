package id.pla.installer.adb

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import io.github.muntashirakon.adb.AdbPairingRequiredException
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.security.spec.PKCS8EncodedKeySpec

/**
 * Sambungan ADB saja (TANPA Shizuku) untuk PLA Installer.
 *
 * Diadaptasi dari pola ADB bawaan di repo pla-Manager
 * (anwarlutfi58-cmd/pla-Manager, util/RouteAdb.kt, RouteCertGen.kt,
 * RouteShellCmd.kt), yang di sana dipakai untuk Pemisah Suara Mode
 * Lanjutan. Pola itu sendiri diadaptasi dari proyek SplitAudio (MIT).
 * Pustaka libadb-android berlisensi ganda GPL-3.0 / Apache-2.0 dan
 * dipakai di sini di bawah Apache-2.0.
 *
 * Cara kerja: aplikasi menyimpan kunci RSA + sertifikat di folder
 * privatnya (filesDir), lalu tersambung lewat TLS ke adbd HP-nya
 * sendiri sesudah pengguna memasangkan lewat kode 6 digit di
 * Debugging Nirkabel. Sesudah tersambung, aplikasi bisa menjalankan
 * perintah shell sebagai pengguna shell (identitas ADB), misalnya
 * memeriksa sumber instalasi sebuah paket.
 *
 * Yang TIDAK dilakukan file ini: mengubah nama installer menjadi
 * com.android.vending secara diam-diam, menonaktifkan Play Protect,
 * atau memasang tanpa persetujuan pengguna. Instalasi tetap lewat
 * PackageInstaller resmi dan selalu minta persetujuan di layar sistem.
 */
data class AdbStatus(
    val devOptionsOn: Boolean,
    val wirelessDebugOn: Boolean,
    val paired: Boolean,
    val connected: Boolean,
    val secureGranted: Boolean,
    val lastError: String
)

/** Sertifikat X.509 v3 tanda tangan sendiri, ditulis tangan (hanya JDK, tanpa BouncyCastle). */
object InstallerCertGen {
    private fun len(n: Int): ByteArray = when {
        n < 0x80 -> byteArrayOf(n.toByte())
        n < 0x100 -> byteArrayOf(0x81.toByte(), n.toByte())
        else -> byteArrayOf(0x82.toByte(), (n shr 8).toByte(), n.toByte())
    }
    private fun tlv(tag: Int, body: ByteArray): ByteArray = byteArrayOf(tag.toByte()) + len(body.size) + body
    private fun seq(vararg parts: ByteArray) = tlv(0x30, parts.fold(ByteArray(0)) { a, b -> a + b })
    private fun set(vararg parts: ByteArray) = tlv(0x31, parts.fold(ByteArray(0)) { a, b -> a + b })
    private fun int(v: BigInteger) = tlv(0x02, v.toByteArray())
    private fun utf8(s: String) = tlv(0x0C, s.toByteArray(Charsets.UTF_8))
    private fun time(d: Date): ByteArray {
        val year = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { time = d }.get(java.util.Calendar.YEAR)
        val utc = year < 2050
        val f = SimpleDateFormat(if (utc) "yyMMddHHmmss'Z'" else "yyyyMMddHHmmss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        return tlv(if (utc) 0x17 else 0x18, f.format(d).toByteArray(Charsets.US_ASCII))
    }
    private val SHA256_RSA_ALG = seq(tlv(0x06, byteArrayOf(0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 0x01, 0x01, 0x0B)), tlv(0x05, ByteArray(0)))
    private fun name(cn: String) = seq(set(seq(tlv(0x06, byteArrayOf(0x55, 0x04, 0x03)), utf8(cn))))

    /** Tanda tangani sendiri [kp] menjadi satu sertifikat, berlaku 30 tahun. */
    fun selfSigned(kp: KeyPair, cn: String, now: Date = Date()): X509Certificate {
        val start = Date(now.time - 86_400_000L)
        val end = Date(now.time + 30L * 365 * 86_400_000L)
        val tbs = seq(
            tlv(0xA0, int(BigInteger.valueOf(2))),
            int(BigInteger(63, java.security.SecureRandom()).add(BigInteger.ONE)),
            SHA256_RSA_ALG, name(cn), seq(time(start), time(end)), name(cn),
            kp.public.encoded,
        )
        val sig = java.security.Signature.getInstance("SHA256withRSA").run { initSign(kp.private); update(tbs); sign() }
        val der = seq(tbs, SHA256_RSA_ALG, tlv(0x03, byteArrayOf(0) + sig))
        return CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(der)) as X509Certificate
    }
}

/** Logika murni untuk menjalankan perintah lewat sambungan ADB bawaan. */
object InstallerShellCmd {
    /** Panjang satu potongan base64 dalam satu perintah shell. */
    const val CHUNK = 3000
    private val SAFE_PATH = Regex("^/[A-Za-z0-9_./-]+$")

    /** Perintah ditambah penanda kode hasil di akhir keluarannya. */
    fun withRc(cmd: String): String = "$cmd; echo \"__rc=\$?\""

    /** Ambil kode hasil dari keluaran; -5 = penanda tidak ditemukan. */
    fun parseRc(out: String): Pair<Int, String> {
        val i = out.lastIndexOf("__rc=")
        if (i < 0) return Pair(-5, out)
        val rc = out.substring(i + 5).trim().takeWhile { it.isDigit() }.toIntOrNull() ?: return Pair(-5, out)
        return Pair(rc, out.substring(0, i))
    }

    /** Daftar perintah untuk menulis [data] ke [path]. */
    fun writeFileCmds(path: String, data: ByteArray, mode: String = "644", chunk: Int = CHUNK): List<String> {
        require(SAFE_PATH.matches(path)) { "unsafe path" }
        require(mode.matches(Regex("^[0-7]{3}$")))
        val b64 = Base64.getEncoder().encodeToString(data)
        val cmds = ArrayList<String>()
        cmds += ": > $path.b64"
        var i = 0
        while (i < b64.length) {
            val part = b64.substring(i, minOf(b64.length, i + chunk))
            cmds += "printf %s '$part' >> $path.b64"
            i += chunk
        }
        cmds += "base64 -d $path.b64 > $path.new && chmod $mode $path.new && mv -f $path.new $path; r=\$?; rm -f $path.b64 $path.new; [ \$r = 0 ]"
        return cmds
    }
}

/** Pengelola sambungan libadb-android: kunci RSA + sertifikat di filesDir. */
class InstallerAdbManager(ctx: Context) : AbsAdbConnectionManager() {
    private val priv: PrivateKey
    private val cert: Certificate

    init {
        setApi(Build.VERSION.SDK_INT)
        setTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        val kf = File(ctx.filesDir, "plaInstaller_adbkey.pk8")
        val cf = File(ctx.filesDir, "plaInstaller_adbkey.crt")
        var p: PrivateKey? = null
        var c: Certificate? = null
        try {
            if (kf.exists() && cf.exists()) {
                p = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(kf.readBytes()))
                c = CertificateFactory.getInstance("X.509").generateCertificate(cf.inputStream())
            }
        } catch (_: Exception) {
            p = null
            c = null
        }
        if (p == null || c == null) {
            val kp: KeyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            p = kp.private
            c = InstallerCertGen.selfSigned(kp, "PlaInstaller")
            kf.writeBytes(p.encoded)
            cf.writeBytes(c.encoded)
            // Kunci baru = pasangan lama tidak berlaku lagi.
            InstallerAdb.prefs(ctx).edit().putBoolean("paired", false).apply()
        }
        priv = p!!
        cert = c!!
    }

    override fun getPrivateKey(): PrivateKey = priv
    override fun getCertificate(): Certificate = cert
    override fun getDeviceName(): String = "PlaInstaller"
}

/**
 * Sambungan ADB aplikasi ini ke adbd HP-nya sendiri (TANPA Shizuku).
 * run() mengembalikan (kode hasil, keluaran); kode negatif = masalah
 * sambungan: -2 belum berpasangan, -4 tidak tersambung, -1 habis waktu,
 * -5 keluaran tanpa penanda kode hasil, -3 pengecualian.
 *
 * Semua fungsi yang menyentuh jaringan HARUS dipanggil dari benang
 * latar, jangan dari benang UI.
 */
object InstallerAdb {
    private var appCtx: Context? = null
    @Volatile private var mgr: InstallerAdbManager? = null
    private val connLock = Any()
    @Volatile var lastError = ""

    fun init(c: Context) {
        appCtx = c.applicationContext
    }

    fun prefs(c: Context) = c.getSharedPreferences("installer_adb", Context.MODE_PRIVATE)

    private fun ctx(): Context? = appCtx

    fun paired(): Boolean {
        val c = ctx() ?: return false
        return prefs(c).getBoolean("paired", false)
    }

    fun setPaired(v: Boolean) {
        val c = ctx() ?: return
        prefs(c).edit().putBoolean("paired", v).apply()
    }

    fun manager(): InstallerAdbManager {
        val c = ctx() ?: throw IllegalStateException("InstallerAdb belum di-init")
        return mgr ?: synchronized(connLock) {
            mgr ?: InstallerAdbManager(c).also { mgr = it }
        }
    }

    fun connected(): Boolean = try {
        mgr?.isConnected == true
    } catch (_: Throwable) {
        false
    }

    fun secureGranted(): Boolean {
        val c = ctx() ?: return false
        return c.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == PackageManager.PERMISSION_GRANTED
    }

    fun wirelessDebugOn(): Boolean {
        val c = ctx() ?: return false
        return try {
            Settings.Global.getInt(c.contentResolver, "adb_wifi_enabled", 0) == 1
        } catch (_: Throwable) {
            false
        }
    }

    fun devOptionsOn(): Boolean {
        val c = ctx() ?: return false
        return try {
            Settings.Global.getInt(c.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
        } catch (_: Throwable) {
            false
        }
    }

    /** Dengan WRITE_SECURE_SETTINGS, debugging nirkabel bisa dinyalakan sendiri. */
    fun enableWirelessDebug(): Boolean {
        val c = ctx() ?: return false
        return try {
            if (!secureGranted()) false else Settings.Global.putInt(c.contentResolver, "adb_wifi_enabled", 1)
        } catch (_: Throwable) {
            false
        }
    }

    /** Status lengkap untuk layar Sambungan ADB. Aman dipanggil dari benang UI. */
    fun status(): AdbStatus = AdbStatus(
        devOptionsOn = devOptionsOn(),
        wirelessDebugOn = wirelessDebugOn(),
        paired = paired(),
        connected = connected(),
        secureGranted = secureGranted(),
        lastError = lastError
    )

    /** Pastikan tersambung (bila perlu nyalakan debugging nirkabel dulu). Panggil dari benang latar. */
    fun ensure(timeoutMs: Long = 10_000): Boolean = synchronized(connLock) {
        val c = ctx() ?: return false
        val m = manager()
        if (m.isConnected) return true
        try {
            m.disconnect()
        } catch (_: Throwable) {
        }
        var t = timeoutMs
        if (!wirelessDebugOn() && enableWirelessDebug()) {
            Thread.sleep(1500)
            t += 5000
        }
        try {
            m.connectTls(c, t)
            if (m.isConnected) {
                lastError = ""
                true
            } else {
                lastError = "not_connected"
                false
            }
        } catch (e: AdbPairingRequiredException) {
            lastError = "pairing_required"
            setPaired(false)
            false
        } catch (e: Throwable) {
            lastError = e.javaClass.simpleName + ":" + (e.message ?: "").take(80)
            false
        }
    }

    fun disconnect() {
        try {
            mgr?.disconnect()
        } catch (_: Throwable) {
        }
    }

    /** Berpasangan (panggil dari benang latar). Sukses = null, gagal = sebabnya. */
    fun pair(host: String, port: Int, code: String): String? = synchronized(connLock) {
        try {
            val m = manager()
            if (m.pair(host, port, code)) {
                setPaired(true)
                null
            } else "rejected"
        } catch (e: Throwable) {
            e.javaClass.simpleName + ":" + (e.message ?: "").take(80)
        }
    }

    /** Sesudah tersambung, beri diri sendiri WRITE_SECURE_SETTINGS. */
    fun grantSecure(): Boolean {
        if (secureGranted()) return true
        val c = ctx() ?: return false
        val r = run("pm grant ${c.packageName} android.permission.WRITE_SECURE_SETTINGS", 20)
        return r.first == 0 && secureGranted()
    }

    /** Jalankan satu perintah shell; sambungan putus dicoba sambung ulang sekali. */
    fun run(cmd: String, timeoutSec: Int = 30): Pair<Int, String> {
        if (!paired()) return Pair(-2, "not_paired")
        var last = Pair(-4, "no_adb")
        for (attempt in 0..1) {
            if (!connected() && !ensure()) return Pair(-4, "no_adb:$lastError")
            try {
                return exec(cmd, timeoutSec)
            } catch (e: IOException) {
                last = Pair(-3, "io:" + (e.message ?: "").take(60))
                disconnect()
            } catch (e: Throwable) {
                return Pair(-3, e.javaClass.simpleName + ":" + (e.message ?: "").take(100))
            }
        }
        return last
    }

    private fun exec(cmd: String, timeoutSec: Int): Pair<Int, String> {
        val st = manager().openStream("shell:" + InstallerShellCmd.withRc(cmd))
        val bo = ByteArrayOutputStream()
        val t = Thread {
            try {
                val b = ByteArray(4096)
                while (bo.size() < 16384) {
                    val n = st.read(b, 0, b.size)
                    if (n < 0) break
                    synchronized(bo) { bo.write(b, 0, n) }
                }
            } catch (_: IOException) {
            }
        }
        t.isDaemon = true
        t.start()
        t.join(timeoutSec * 1000L)
        val done = !t.isAlive
        try {
            st.close()
        } catch (_: Throwable) {
        }
        if (!done) return Pair(-1, synchronized(bo) { bo.toString("UTF-8") }.take(200))
        t.join(500)
        return InstallerShellCmd.parseRc(synchronized(bo) { bo.toString("UTF-8") })
    }

    /** Tulis berkas ke path di HP (base64 berpotongan, .new lalu ganti nama). */
    fun writeFile(path: String, data: ByteArray, mode: String = "644"): Pair<Int, String> {
        for (c in InstallerShellCmd.writeFileCmds(path, data, mode)) {
            val r = run(c, 20)
            if (r.first != 0) return Pair(r.first, "write_fail ${r.second.trim().take(60)}")
        }
        return Pair(0, "")
    }

    /**
     * Periksa sumber instalasi sebuah paket lewat shell ADB.
     * Mengembalikan (kode hasil, keluaran mentah `pm list packages -i`).
     * Nama paket disaring dulu agar tidak bisa menyuntikkan perintah.
     */
    fun checkInstallerViaShell(packageName: String): Pair<Int, String> {
        if (!packageName.matches(Regex("^[A-Za-z0-9._]+$"))) {
            return Pair(-3, "nama paket tidak valid")
        }
        return run("pm list packages -i $packageName", 15)
    }

    /** Ambil nama installer dari keluaran `pm list packages -i`, atau null bila tidak terbaca. */
    fun installerNameViaShell(packageName: String): String? {
        val r = checkInstallerViaShell(packageName)
        if (r.first != 0) return null
        val line = r.second.lineSequence().firstOrNull { it.contains(packageName) } ?: return null
        val idx = line.indexOf("installer=")
        if (idx < 0) return null
        return line.substring(idx + "installer=".length).trim().ifEmpty { null }
    }
}
