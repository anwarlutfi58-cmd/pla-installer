package id.pla.installer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import id.pla.design.PlaCheckRow
import id.pla.design.PlaEmptyState
import id.pla.design.PlaHairline
import id.pla.design.PlaIcons
import id.pla.design.PlaInfoRow
import id.pla.design.PlaLiveStatus
import id.pla.design.PlaLoading
import id.pla.design.PlaMenuRow
import id.pla.design.PlaPrimaryButton
import id.pla.design.PlaScreen
import id.pla.design.PlaSecondaryButton
import id.pla.design.PlaSectionTitle
import id.pla.design.PlaSpacing
import id.pla.design.PlaStateRow
import id.pla.design.PlaStatus
import id.pla.design.PlaStatusBanner
import id.pla.design.PlaTheme
import id.pla.design.PlaTopBar
import id.pla.installer.adb.AdbPairingNotifier
import id.pla.installer.adb.AdbPairingService
import id.pla.installer.adb.AdbPairingWorker
import id.pla.installer.adb.AdbStatus
import id.pla.installer.adb.InstallerAdb
import id.pla.installer.data.HistoryStore
import id.pla.installer.installer.PackageInstallerHelper
import id.pla.installer.model.HistoryEntry
import id.pla.installer.model.InstalledAppInfo
import id.pla.installer.model.PermissionInfo
import id.pla.installer.model.RiskLevel
import id.pla.installer.model.SecurityReport
import id.pla.installer.security.ApkAnalyzer
import id.pla.installer.security.ApkEntry
import id.pla.installer.security.ApkUnpacker
import id.pla.installer.security.InstalledAppsChecker
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class Screen { HOME, REPORT, HISTORY, INSTALLED, ADB, HELP, BONGKAR }

class MainActivity : ComponentActivity() {

    private var onInstallStatus: ((String) -> Unit)? = null

    /** Uri APK yang masuk dari aplikasi lain (ACTION_VIEW / ACTION_SEND). */
    private val incomingApkUri = mutableStateOf<Uri?>(null)

    /** Ambil Uri APK dari intent masuk, atau null bila intent bukan APK. */
    private fun extractApkUri(intent: Intent?): Uri? {
        if (intent == null) return null
        val action = intent.action
        if (action != Intent.ACTION_VIEW && action != Intent.ACTION_SEND) return null
        if (action == Intent.ACTION_VIEW) {
            return intent.data
        }
        // ACTION_SEND: Uri ada di EXTRA_STREAM.
        @Suppress("DEPRECATION")
        val stream = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        if (stream != null) return stream
        @Suppress("DEPRECATION")
        val list = intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
        return list?.firstOrNull()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val uri = extractApkUri(intent)
        if (uri != null) incomingApkUri.value = uri
    }

    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)
            val text = when (status) {
                PackageInstaller.STATUS_SUCCESS -> "Terpasang"
                PackageInstaller.STATUS_FAILURE_ABORTED -> "Pemasangan dibatalkan"
                PackageInstaller.STATUS_FAILURE_BLOCKED -> "Diblokir sistem"
                PackageInstaller.STATUS_FAILURE_CONFLICT -> "Tanda tangan berbeda"
                PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "APK tidak cocok"
                PackageInstaller.STATUS_FAILURE_INVALID -> "APK tidak valid"
                PackageInstaller.STATUS_FAILURE_STORAGE -> "Penyimpanan penuh"
                PackageInstaller.STATUS_PENDING_USER_ACTION -> "Menunggu persetujuan sistem"
                else -> "Pemasangan gagal"
            }
            onInstallStatus?.invoke(text)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Bilah status mengikuti token latar PLA terang/gelap.
        val night = resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        @Suppress("DEPRECATION")
        window.statusBarColor = if (night) 0xFF101410.toInt() else 0xFFF7FAF5.toInt()
        WindowCompat.getInsetsController(window, window.decorView)
            .isAppearanceLightStatusBars = !night
        InstallerAdb.init(applicationContext)
        ContextCompat.registerReceiver(
            this, statusReceiver,
            IntentFilter(PackageInstallerHelper.ACTION_STATUS),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        handleIncomingIntent(intent)
        setContent {
            PlaInstallerApp(
                onInstallStatusSetter = { onInstallStatus = it },
                incomingApkUri = incomingApkUri,
                onIncomingConsumed = { incomingApkUri.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onDestroy() {
        try { unregisterReceiver(statusReceiver) } catch (_: Exception) { }
        super.onDestroy()
    }
}

@Composable
fun PlaInstallerApp(
    onInstallStatusSetter: ((String) -> Unit) -> Unit,
    incomingApkUri: State<Uri?> = mutableStateOf(null),
    onIncomingConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val analyzer = remember { ApkAnalyzer(context) }
    val historyStore = remember { HistoryStore(context) }
    val installer = remember { PackageInstallerHelper(context) }
    val installedChecker = remember { InstalledAppsChecker(context) }

    var screen by remember { mutableStateOf(Screen.HOME) }
    var report by remember { mutableStateOf<SecurityReport?>(null) }
    var cachedFile by remember { mutableStateOf<File?>(null) }
    var isAnalyzing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var installMessage by remember { mutableStateOf<String?>(null) }
    var history by remember { mutableStateOf(historyStore.load()) }
    var installedApps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }
    var selectedInstalledApp by remember { mutableStateOf<InstalledAppInfo?>(null) }
    var isLoadingInstalled by remember { mutableStateOf(false) }
    var installedError by remember { mutableStateOf<String?>(null) }
    var installedMessage by remember { mutableStateOf<String?>(null) }
    // Sambungan ADB (tanpa Shizuku).
    var adbStatus by remember { mutableStateOf(InstallerAdb.status()) }
    var adbBusy by remember { mutableStateOf(false) }
    var adbMessage by remember { mutableStateOf<String?>(null) }
    var pairCode by remember { mutableStateOf("") }
    var installUsedAdb by remember { mutableStateOf(false) }
    // Bila menu Bongkar APK diketuk sebelum ada APK, pilih APK dulu,
    // lalu langsung buka layar Bongkar sesudah analisis selesai.
    var openBongkarAfterPick by remember { mutableStateOf(false) }

    // Muat ulang status ADB (murah, aman dari benang UI).
    val refreshAdb: () -> Unit = {
        adbStatus = InstallerAdb.status()
    }

    // Muat daftar aplikasi terpasang di thread latar, lalu tampilkan layarnya.
    val loadInstalledApps: () -> Unit = {
        isLoadingInstalled = true
        installedError = null
        installedMessage = null
        selectedInstalledApp = null
        screen = Screen.INSTALLED
        Thread {
            try {
                val list = installedChecker.listUserInstalledApps()
                (context as? ComponentActivity)?.runOnUiThread {
                    installedApps = list
                    isLoadingInstalled = false
                }
            } catch (e: Exception) {
                (context as? ComponentActivity)?.runOnUiThread {
                    isLoadingInstalled = false
                    installedError = "Daftar gagal dimuat. Coba lagi."
                }
            }
        }.start()
    }

    onInstallStatusSetter { msg ->
        installMessage = msg
        val r = report
        if (r != null) {
            val result = when {
                msg == "Terpasang" -> "TERINSTAL"
                msg == "Pemasangan dibatalkan" -> "DIBATALKAN"
                msg == "Pemasangan gagal" || msg == "Diblokir sistem" ||
                    msg == "Tanda tangan berbeda" -> "GAGAL"
                else -> null
            }
            if (result != null) {
                historyStore.add(
                    HistoryEntry(
                        packageName = r.packageName, appName = r.appName,
                        versionName = r.versionName, sha256 = r.sha256,
                        riskLevel = r.riskLevel.label, riskScore = r.riskScore,
                        timestampMillis = System.currentTimeMillis(), result = result,
                        installMethod = if (installUsedAdb) "ADB" else "Biasa"
                    )
                )
                history = historyStore.load()
                // Bila pemasangan memakai jalur ADB dan berhasil, periksa
                // sumber pemasangan paket itu lewat shell ADB di benang latar.
                if (result == "TERINSTAL" && installUsedAdb) {
                    val pkg = r.packageName
                    Thread {
                        try {
                            val checked = InstallerAdb.installerNameViaShell(pkg)
                            val note = if (checked != null) {
                                "Sumber menurut ADB: $checked"
                            } else {
                                "Sumber ADB tidak terbaca"
                            }
                            (context as? ComponentActivity)?.runOnUiThread {
                                installMessage = (installMessage ?: "") + "\n" + note
                            }
                        } catch (_: Exception) {
                        }
                    }.start()
                }
            }
        }
    }

    // Analisis satu Uri APK: salin ke cache internal, periksa, lalu
    // tampilkan layar Hasil Pemeriksaan (atau layar Bongkar bila diminta).
    // Dipakai pemilih berkas DAN intent APK dari aplikasi lain.
    val analyzeUri: (Uri) -> Unit = { uri ->
        isAnalyzing = true
        error = null
        installMessage = null
        Thread {
            try {
                val name = queryDisplayName(context, uri) ?: "aplikasi.apk"
                val input = analyzer.copyToCache(uri, name)
                val rep = analyzer.analyze(input)
                cachedFile = input.cachedFile
                report = rep
                historyStore.add(
                    HistoryEntry(
                        packageName = rep.packageName, appName = rep.appName,
                        versionName = rep.versionName, sha256 = rep.sha256,
                        riskLevel = rep.riskLevel.label, riskScore = rep.riskScore,
                        timestampMillis = System.currentTimeMillis(), result = "DIPERIKSA"
                    )
                )
                history = historyStore.load()
                (context as? ComponentActivity)?.runOnUiThread {
                    isAnalyzing = false
                    screen = if (openBongkarAfterPick) Screen.BONGKAR else Screen.REPORT
                    openBongkarAfterPick = false
                }
            } catch (e: Exception) {
                (context as? ComponentActivity)?.runOnUiThread {
                    isAnalyzing = false
                    openBongkarAfterPick = false
                    error = "APK gagal diperiksa. Pilih berkas lain."
                    screen = Screen.HOME
                }
            }
        }.start()
    }

    // APK yang masuk dari aplikasi lain (ACTION_VIEW / ACTION_SEND):
    // proses lewat state Activity supaya onNewIntent yang datang
    // sesudah setContent tetap tertangani.
    val incomingUri = incomingApkUri.value
    LaunchedEffect(incomingUri) {
        if (incomingUri != null) {
            onIncomingConsumed()
            analyzeUri(incomingUri)
        }
    }

    // Pemilih berkas APK lewat Storage Access Framework (OpenDocument).
    val pickApk = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) {
            openBongkarAfterPick = false
            return@rememberLauncherForActivityResult
        }
        analyzeUri(uri)
    }
    val launchPickApk: () -> Unit = {
        pickApk.launch(
            arrayOf("application/vnd.android.package-archive", "application/octet-stream")
        )
    }

    // Minta izin pemasangan (REQUEST_INSTALL_PACKAGES) bila belum ada.
    val requestInstallPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { /* kembali dari Pengaturan; dicek ulang saat tombol Pasang ditekan */ }

    val goHome: () -> Unit = { screen = Screen.HOME }
    val goBack: () -> Unit = {
        if (screen == Screen.INSTALLED && selectedInstalledApp != null) {
            selectedInstalledApp = null
        } else {
            screen = Screen.HOME
        }
    }
    BackHandler(enabled = screen != Screen.HOME) { goBack() }

    val topTitle = when (screen) {
        Screen.HOME -> "PLA Installer"
        Screen.REPORT -> "Hasil pemeriksaan"
        Screen.HISTORY -> "Riwayat"
        Screen.INSTALLED -> selectedInstalledApp?.appName ?: "Aplikasi terpasang"
        Screen.ADB -> "Sambungan ADB"
        Screen.HELP -> "Bantuan"
        Screen.BONGKAR -> "Bongkar APK"
    }

    // Nama panel unik per layar (Standar Akses PLA): pindah layar
    // terdengar di pembaca layar mana pun.
    val paneTitle = when (screen) {
        Screen.HOME -> "Beranda PLA Installer"
        Screen.REPORT -> "Hasil pemeriksaan"
        Screen.HISTORY -> "Riwayat PLA Installer"
        Screen.INSTALLED -> selectedInstalledApp?.let { "Detail ${it.appName}" }
            ?: "Aplikasi terpasang"
        Screen.ADB -> "Sambungan ADB"
        Screen.HELP -> "Bantuan PLA Installer"
        Screen.BONGKAR -> "Bongkar APK"
    }

    PlaTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            key(paneTitle) {
            PlaScreen(title = paneTitle) {
            Column(modifier = Modifier.fillMaxSize()) {
                PlaTopBar(
                    title = topTitle,
                    onBack = if (screen == Screen.HOME) null else goBack
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = PlaSpacing.screenMargin)
                ) {
                    when (screen) {
                        Screen.HOME -> HomeScreen(
                            isAnalyzing = isAnalyzing,
                            error = error,
                            canInstall = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                context.packageManager.canRequestPackageInstalls()
                            } else true,
                            onPick = launchPickApk,
                            onHistory = { history = historyStore.load(); screen = Screen.HISTORY },
                            onInstalled = { loadInstalledApps() },
                            onAdb = { refreshAdb(); screen = Screen.ADB },
                            onHelp = { screen = Screen.HELP },
                            onBongkar = {
                                if (cachedFile != null && report != null) {
                                    screen = Screen.BONGKAR
                                } else {
                                    openBongkarAfterPick = true
                                    launchPickApk()
                                }
                            }
                        )
                        Screen.HELP -> HelpScreen()
                        Screen.BONGKAR -> {
                            val file = cachedFile
                            val rep = report
                            if (file != null && rep != null) {
                                BongkarScreen(
                                    apkFile = file,
                                    report = rep,
                                    onReport = { screen = Screen.REPORT }
                                )
                            } else {
                                Column {
                                    PlaEmptyState(
                                        text = "Belum ada APK dipilih",
                                        buttonText = "Pilih APK",
                                        onButton = {
                                            openBongkarAfterPick = true
                                            launchPickApk()
                                        }
                                    )
                                }
                            }
                        }
                        Screen.REPORT -> report?.let { rep ->
                            ReportScreen(
                                report = rep,
                                installMessage = installMessage,
                                onPickOther = launchPickApk,
                                onInstall = {
                                    val file = cachedFile ?: return@ReportScreen
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                                        !context.packageManager.canRequestPackageInstalls()
                                    ) {
                                        installMessage =
                                            "Aktifkan izin pasang di Pengaturan"
                                        requestInstallPermission.launch(
                                            Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                                                .setData(Uri.parse("package:${context.packageName}"))
                                        )
                                        return@ReportScreen
                                    }
                                    installMessage = "Menunggu persetujuan sistem"
                                    // Catat apakah ADB tersambung saat pemasangan dimulai.
                                    installUsedAdb = InstallerAdb.connected() && InstallerAdb.paired()
                                    try {
                                        installer.installWithSession(file)
                                    } catch (e: Exception) {
                                        // Cadangan: Intent ACTION_VIEW + FileProvider.
                                        installMessage = "Jalur sesi gagal, memakai Intent"
                                        try {
                                            context.startActivity(installer.installWithIntent(file))
                                        } catch (e2: Exception) {
                                            installMessage = "Pemasangan gagal dimulai"
                                        }
                                    }
                                }
                            )
                        }
                        Screen.HISTORY -> HistoryScreen(
                            entries = history,
                            onClear = { historyStore.clear(); history = emptyList() }
                        )
                        Screen.INSTALLED -> InstalledScreen(
                            apps = installedApps,
                            isLoading = isLoadingInstalled,
                            error = installedError,
                            message = installedMessage,
                            selected = selectedInstalledApp,
                            onSelect = { selectedInstalledApp = it },
                            onRefresh = { loadInstalledApps() },
                            onOpenApp = { app ->
                                val launch = context.packageManager
                                    .getLaunchIntentForPackage(app.packageName)
                                if (launch != null) {
                                    context.startActivity(launch)
                                } else {
                                    installedMessage = "Aplikasi tidak bisa dibuka"
                                }
                            }
                        )
                        Screen.ADB -> AdbScreen(
                            status = adbStatus,
                            isBusy = adbBusy,
                            message = adbMessage,
                            pairCode = pairCode,
                            onPairCodeChange = {
                                pairCode = it.filter { c -> c.isDigit() }.take(6)
                            },
                            onRefresh = { refreshAdb() },
                            onOpenWirelessSettings = {
                                if (!openWirelessDebugSettings(context)) {
                                    adbMessage = "Pengaturan tidak bisa dibuka"
                                }
                            },
                            onEnableWireless = {
                                adbBusy = true
                                adbMessage = null
                                Thread {
                                    val ok = InstallerAdb.enableWirelessDebug()
                                    (context as? ComponentActivity)?.runOnUiThread {
                                        adbBusy = false
                                        adbMessage = if (ok) {
                                            "Debugging nirkabel menyala"
                                        } else {
                                            "Belum bisa dinyalakan sendiri. Nyalakan manual."
                                        }
                                        refreshAdb()
                                    }
                                }.start()
                            },
                            onShowCodeNotification = {
                                AdbPairingNotifier.showCodeEntry(context)
                                adbMessage = "Kolom kode ada di notifikasi"
                            },
                            onPair = {
                                if (pairCode.length != 6) {
                                    adbMessage = "Kode harus 6 angka"
                                } else {
                                    adbBusy = true
                                    adbMessage = "Memasangkan, jendela kode tetap terbuka"
                                    val code = pairCode
                                    Thread {
                                        val ok = AdbPairingWorker.run(
                                            context.applicationContext, code
                                        )
                                        (context as? ComponentActivity)?.runOnUiThread {
                                            adbBusy = false
                                            adbMessage = if (ok) {
                                                "ADB berpasangan dan tersambung"
                                            } else {
                                                "Belum berhasil. Cek notifikasi, coba lagi."
                                            }
                                            refreshAdb()
                                        }
                                    }.start()
                                }
                            },
                            onConnect = {
                                adbBusy = true
                                adbMessage = null
                                Thread {
                                    val ok = InstallerAdb.ensure(15_000)
                                    (context as? ComponentActivity)?.runOnUiThread {
                                        adbBusy = false
                                        adbMessage = if (ok) {
                                            "ADB tersambung"
                                        } else {
                                            "Belum tersambung. Cek pairing dan debugging."
                                        }
                                        refreshAdb()
                                    }
                                }.start()
                            },
                            onDisconnect = {
                                InstallerAdb.disconnect()
                                adbMessage = "ADB diputuskan"
                                refreshAdb()
                            },
                            onGrantSecure = {
                                adbBusy = true
                                adbMessage = null
                                Thread {
                                    val ok = InstallerAdb.grantSecure()
                                    (context as? ComponentActivity)?.runOnUiThread {
                                        adbBusy = false
                                        adbMessage = if (ok) {
                                            "Izin secure diberikan"
                                        } else {
                                            "Sambungkan ADB dulu, lalu coba lagi"
                                        }
                                        refreshAdb()
                                    }
                                }.start()
                            },
                            onStartPairingService = {
                                // Cadangan: pairing lewat layanan latar
                                // (dipakai bila kode diketik dari notifikasi).
                                if (pairCode.length == 6) {
                                    val svc = Intent(context, AdbPairingService::class.java)
                                        .putExtra(AdbPairingService.EXTRA_CODE, pairCode)
                                    try {
                                        ContextCompat.startForegroundService(context, svc)
                                        adbMessage = "Pairing berjalan di latar"
                                    } catch (e: Exception) {
                                        adbMessage = "Layanan pairing gagal dimulai"
                                    }
                                } else {
                                    adbMessage = "Kode harus 6 angka"
                                }
                            }
                        )
                    }
                }
            }
            }
            }
        }
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String? {
    return try {
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (c.moveToFirst() && idx >= 0) c.getString(idx) else null
        }
    } catch (_: Exception) { null }
}

/** Buka layar Debugging Nirkabel; false bila Pengaturan tidak bisa dibuka. */
private fun openWirelessDebugSettings(context: Context): Boolean {
    val candidates = listOf(
        // Konstanta Settings.ACTION_WIRELESS_DEBUG_SETTINGS baru ada di API 35,
        // jadi pakai string aksi yang sama ("android.settings.WIRELESS_DEBUG_SETTINGS").
        Intent("android.settings.WIRELESS_DEBUG_SETTINGS"),
        Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
    )
    for (intent in candidates) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return true
        } catch (_: Exception) {
        }
    }
    return false
}

private fun formatSize(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
    }
}

/** Pesan status singkat di bawah tindakan, warna dari token. */
/**
 * Pesan status: hasil penting diumumkan sopan lewat live region
 * (Standar Akses PLA), bukan Toast. Pesan statis yang memang
 * tinggal di layar memakai live = false supaya tidak mengoceh.
 */
@Composable
private fun PlaMessage(text: String, isError: Boolean = false, live: Boolean = true) {
    if (live) {
        PlaLiveStatus(text, isError = isError)
    } else {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (isError) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = PlaSpacing.s)
        )
    }
}

/** Baris izin: nama pendek, keterangan risiko bila berbahaya. */
@Composable
private fun PermissionRow(p: PermissionInfo) {
    val shortName = p.name.substringAfterLast('.')
    val description = if (p.isDangerous) {
        "Izin berbahaya $shortName, ${p.riskExplanation}"
    } else {
        "Izin $shortName"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = PlaSpacing.touchMin)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(vertical = PlaSpacing.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            if (p.isDangerous) PlaIcons.Warning else PlaIcons.Check,
            contentDescription = null,
            tint = if (p.isDangerous) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(PlaSpacing.m))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                shortName,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (p.isDangerous) {
                Text(
                    p.riskExplanation,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PermissionSection(permissions: List<PermissionInfo>, dangerousCount: Int) {
    PlaSectionTitle("Izin (${permissions.size}, berbahaya $dangerousCount)")
    if (permissions.isEmpty()) {
        PlaMessage("Tidak ada izin diminta", live = false)
    } else {
        // Izin berbahaya di atas, supaya yang penting terbaca dulu.
        val sorted = permissions.sortedByDescending { it.isDangerous }
        sorted.forEachIndexed { index, p ->
            PermissionRow(p)
            if (index < sorted.lastIndex) PlaHairline()
        }
    }
}

@Composable
private fun HomeScreen(
    isAnalyzing: Boolean,
    error: String?,
    canInstall: Boolean,
    onPick: () -> Unit,
    onHistory: () -> Unit,
    onInstalled: () -> Unit,
    onAdb: () -> Unit,
    onHelp: () -> Unit,
    onBongkar: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = PlaSpacing.l)
    ) {
        PlaStatusBanner(
            status = if (canInstall) PlaStatus.HIJAU else PlaStatus.MERAH,
            title = if (canInstall) "Siap memasang" else "Izin belum aktif",
            message = if (canInstall) "Izin pasang sudah aktif"
            else "Aktifkan izin pasang di Pengaturan"
        )
        Spacer(Modifier.height(PlaSpacing.m))
        PlaPrimaryButton(
            text = if (isAnalyzing) "Memeriksa" else "Pilih APK",
            onClick = onPick,
            enabled = !isAnalyzing,
            icon = PlaIcons.FileApk
        )
        if (isAnalyzing) {
            Spacer(Modifier.height(PlaSpacing.m))
            PlaLoading("Memeriksa APK")
        }
        error?.let { PlaMessage(it, isError = true) }

        PlaSectionTitle("Menu")
        PlaMenuRow(PlaIcons.History, "Riwayat", "Pemeriksaan dan pemasangan lalu", onClick = onHistory)
        PlaHairline()
        PlaMenuRow(PlaIcons.Apps, "Aplikasi terpasang", "Versi, sumber, dan izin", onClick = onInstalled)
        PlaHairline()
        PlaMenuRow(PlaIcons.Plug, "Sambungan ADB", "Debugging nirkabel HP ini", onClick = onAdb)
        PlaHairline()
        PlaMenuRow(PlaIcons.Archive, "Bongkar APK", "Isi arsip APK", onClick = onBongkar)
        PlaHairline()
        PlaMenuRow(PlaIcons.Help, "Bantuan", "Perlindungan dan arti warna", onClick = onHelp)
    }
}

@Composable
private fun HelpSection(title: String, lines: List<String>) {
    PlaSectionTitle(title)
    lines.forEachIndexed { index, line ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = PlaSpacing.touchMin)
                .semantics(mergeDescendants = true) { contentDescription = line }
                .padding(vertical = PlaSpacing.s),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
            Spacer(Modifier.width(PlaSpacing.m))
            Text(line, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        }
        if (index < lines.lastIndex) PlaHairline()
    }
}

@Composable
private fun HelpScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = PlaSpacing.l)
    ) {
        HelpSection(
            "Perlindungan",
            listOf(
                "Pemasangan memakai PackageInstaller resmi Android",
                "Selalu minta persetujuan di layar sistem",
                "Tidak ada pemasangan diam-diam",
                "APK diperiksa dulu sebelum dipasang",
                "Pemeriksaan: SHA-256, izin, tanda tangan, versi",
                "Sumber pemasangan ditampilkan apa adanya",
                "Nama installer tetap PLA Installer",
                "Sumber paket ditandai STORE di Android 12 ke atas",
                "PLA Installer memang bertindak sebagai toko",
                "Aplikasi ini bukan antivirus"
            )
        )
        HelpSection(
            "Arti warna",
            listOf(
                "HIJAU, lolos pemeriksaan, siap dipasang",
                "KUNING, hati-hati, baca alasannya",
                "MERAH, bermasalah, perbaiki dulu"
            )
        )
        HelpSection(
            "Sambungan ADB",
            listOf(
                "ADB bawaan ke HP sendiri, tanpa Shizuku",
                "Lewat debugging nirkabel, kode 6 angka",
                "Bisa memeriksa sumber pemasangan paket",
                "Pemasangan dicatat sebagai jalur ADB di Riwayat",
                "Sambungan mati sesudah HP menyala ulang",
                "Sambungkan lagi sesudah menyala ulang"
            )
        )
        HelpSection(
            "Batasan",
            listOf(
                "Nama installer tidak diubah jadi Play Store",
                "Di Android 14 ke atas asal paket tidak bisa diubah",
                "Hasil bisa berbeda tiap HP",
                "Play Protect tidak dinonaktifkan",
                "Bongkar APK menampilkan isi arsip apa adanya",
                "Bongkar APK bukan decompiler kode"
            )
        )
    }
}

@Composable
private fun BongkarScreen(
    apkFile: File,
    report: SecurityReport,
    onReport: () -> Unit
) {
    val context = LocalContext.current
    val unpacker = remember { ApkUnpacker() }
    var entries by remember { mutableStateOf<List<ApkEntry>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var selectedName by remember { mutableStateOf<String?>(null) }
    var selectedDetail by remember { mutableStateOf<String?>(null) }
    var isLoadingDetail by remember { mutableStateOf(false) }

    LaunchedEffect(apkFile) {
        Thread {
            try {
                val list = unpacker.listEntries(apkFile)
                (context as? ComponentActivity)?.runOnUiThread {
                    entries = list
                    isLoading = false
                }
            } catch (e: Exception) {
                (context as? ComponentActivity)?.runOnUiThread {
                    isLoading = false
                    loadError = "Isi APK gagal dibaca. Coba lagi."
                }
            }
        }.start()
    }

    val filtered = remember(entries, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) entries else entries.filter { it.name.lowercase().contains(q) }
    }
    val totalSize = entries.sumOf { it.size }
    val dexCount = entries.count { it.name.endsWith(".dex") }
    val soCount = entries.count { it.name.endsWith(".so") }

    val showEntry: (ApkEntry) -> Unit = { entry ->
        selectedName = entry.name
        if (entry.isDirectory) {
            selectedDetail = "Folder"
        } else if (entry.name == "AndroidManifest.xml") {
            selectedDetail = "Manifest biner, tidak ditampilkan mentah.\n" +
                "Paket: ${report.packageName}\n" +
                "Aplikasi: ${report.appName}\n" +
                "Versi: ${report.versionName ?: "-"} (${report.versionCode})\n" +
                "Izin: ${report.permissions.size}, berbahaya ${report.dangerousCount}\n" +
                "Tanda tangan: ${report.signerInfo}"
        } else if (ApkUnpacker.isTextEntry(entry.name)) {
            isLoadingDetail = true
            selectedDetail = null
            Thread {
                try {
                    val text = unpacker.readTextEntry(apkFile, entry.name)
                    (context as? ComponentActivity)?.runOnUiThread {
                        isLoadingDetail = false
                        selectedDetail = when {
                            text == null -> "Berkas biner, tidak ditampilkan"
                            text.isEmpty() -> "Berkas teks kosong"
                            else -> text
                        }
                    }
                } catch (e: Exception) {
                    (context as? ComponentActivity)?.runOnUiThread {
                        isLoadingDetail = false
                        selectedDetail = "Berkas biner, tidak ditampilkan"
                    }
                }
            }.start()
        } else {
            selectedDetail = "Berkas biner, tidak ditampilkan"
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.weight(1f)) {
            PlaInfoRow("Berkas", "${report.fileName}, ${formatSize(report.fileSizeBytes)}")
            if (isLoading) {
                Spacer(Modifier.height(PlaSpacing.m))
                PlaLoading("Membaca isi APK")
            }
            loadError?.let { PlaMessage(it, isError = true) }
            if (!isLoading && loadError == null) {
                PlaSectionTitle("Ringkasan")
                PlaInfoRow("Jumlah berkas", "${entries.size}")
                PlaHairline(insetStart = false)
                PlaInfoRow("Total ukuran", formatSize(totalSize))
                PlaHairline(insetStart = false)
                PlaInfoRow("Berkas dex", "$dexCount")
                PlaHairline(insetStart = false)
                PlaInfoRow("Pustaka native", "$soCount")

                Spacer(Modifier.height(PlaSpacing.m))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Cari berkas") },
                    leadingIcon = { Icon(PlaIcons.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                selectedName?.let { name ->
                    Spacer(Modifier.height(PlaSpacing.m))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(PlaSpacing.m)
                                .heightIn(max = 240.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(PlaSpacing.s))
                            if (isLoadingDetail) {
                                PlaLoading("Membaca berkas")
                            } else {
                                selectedDetail?.let {
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                }
                PlaMessage(
                    if (query.isBlank()) "${filtered.size} berkas"
                    else "${filtered.size} dari ${entries.size} berkas",
                    live = false
                )
                if (filtered.isEmpty()) {
                    PlaEmptyState("Tidak ada berkas cocok")
                } else {
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        itemsIndexed(filtered) { index, entry ->
                            val subtitle = "${formatSize(entry.size)}, ${entry.methodLabel}"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = PlaSpacing.menuRow)
                                    .semantics(mergeDescendants = true) {
                                        contentDescription = entry.name
                                        stateDescription = subtitle
                                        role = Role.Button
                                    }
                                    .clickable(
                                        onClickLabel = "Lihat isi ${entry.name}"
                                    ) { showEntry(entry) }
                                    .padding(vertical = PlaSpacing.s),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        entry.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        subtitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                Icon(
                                    PlaIcons.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            if (index < filtered.lastIndex) PlaHairline(insetStart = false)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(PlaSpacing.m))
        PlaSecondaryButton("Hasil pemeriksaan", onReport, icon = PlaIcons.Shield)
        Spacer(Modifier.height(PlaSpacing.m))
    }
}

@Composable
private fun ReportScreen(
    report: SecurityReport,
    installMessage: String?,
    onPickOther: () -> Unit,
    onInstall: () -> Unit
) {
    var confirmed by remember { mutableStateOf(false) }
    val needsExplicitConfirm = report.riskLevel == RiskLevel.BERISIKO ||
        report.permissions.any { it.isDangerous && it.name.contains("ACCESSIBILITY") } ||
        report.riskScore >= 50
    val canInstall = !needsExplicitConfirm || confirmed

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            PlaStatusBanner(
                status = when (report.riskLevel) {
                    RiskLevel.AMAN -> PlaStatus.HIJAU
                    RiskLevel.HATI_HATI -> PlaStatus.KUNING
                    RiskLevel.BERISIKO -> PlaStatus.MERAH
                },
                title = when (report.riskLevel) {
                    RiskLevel.AMAN -> "Aman dipasang"
                    RiskLevel.HATI_HATI -> "Hati-hati"
                    RiskLevel.BERISIKO -> "Berisiko"
                },
                message = when (report.riskLevel) {
                    RiskLevel.AMAN -> "Lolos pemeriksaan keamanan"
                    RiskLevel.HATI_HATI -> "Baca alasan, lalu putuskan"
                    RiskLevel.BERISIKO -> "Jangan pasang bila sumber tidak dikenal"
                },
                announce = true
            )

            PlaSectionTitle("Skor risiko")
            PlaInfoRow("Skor", "${report.riskScore} dari 100, ${report.riskLevel.label}")
            report.reasons.forEach { reason ->
                PlaHairline(insetStart = false)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = PlaSpacing.touchMin)
                        .semantics(mergeDescendants = true) { contentDescription = reason }
                        .padding(vertical = PlaSpacing.s),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    Spacer(Modifier.width(PlaSpacing.m))
                    Text(reason, style = MaterialTheme.typography.bodyLarge)
                }
            }

            if (needsExplicitConfirm) {
                Spacer(Modifier.height(PlaSpacing.m))
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(PlaSpacing.m)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(PlaIcons.Warning, contentDescription = null)
                            Spacer(Modifier.width(PlaSpacing.s))
                            Text(
                                "Risiko tinggi",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(PlaSpacing.s))
                        Text(
                            "Sumber tidak dikenal? Jangan pasang.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        PlaCheckRow(
                            text = "Saya paham risikonya",
                            checked = confirmed,
                            onCheckedChange = { confirmed = it }
                        )
                    }
                }
            }

            PlaSectionTitle("Aplikasi")
            PlaInfoRow("Nama", report.appName)
            PlaHairline(insetStart = false)
            PlaInfoRow("Paket", report.packageName)
            PlaHairline(insetStart = false)
            PlaInfoRow("Versi", "${report.versionName ?: "-"} (${report.versionCode})")
            PlaHairline(insetStart = false)
            PlaInfoRow("Berkas", "${report.fileName}, ${formatSize(report.fileSizeBytes)}")
            PlaHairline(insetStart = false)
            PlaInfoRow(
                "Sudah terpasang",
                if (report.comparison.isInstalled) {
                    val relation = when (report.comparison.comparison) {
                        "BARU" -> "APK ini lebih baru"
                        "LAMA" -> "APK ini lebih lama"
                        "SAMA" -> "Versi sama"
                        else -> report.comparison.comparison
                    }
                    "${report.comparison.installedVersionName ?: "-"}, $relation"
                } else "Belum terpasang"
            )
            PlaHairline(insetStart = false)
            PlaInfoRow("Tanda tangan", report.signerInfo)
            PlaHairline(insetStart = false)
            PlaInfoRow("SHA-256", report.sha256)

            PermissionSection(report.permissions, report.dangerousCount)
            Spacer(Modifier.height(PlaSpacing.l))
        }

        if (needsExplicitConfirm && !confirmed) {
            PlaMessage("Centang dulu untuk memasang", live = false)
        }
        installMessage?.let { PlaMessage(it) }
        PlaPrimaryButton(
            text = "Pasang sekarang",
            onClick = onInstall,
            enabled = canInstall,
            icon = PlaIcons.Install
        )
        Spacer(Modifier.height(PlaSpacing.s))
        PlaSecondaryButton("Pilih APK lain", onPickOther, icon = PlaIcons.FileApk)
        Spacer(Modifier.height(PlaSpacing.m))
    }
}

@Composable
private fun HistoryScreen(
    entries: List<HistoryEntry>,
    onClear: () -> Unit
) {
    val fmt = remember { SimpleDateFormat("dd MMM yyyy HH:mm", Locale("id", "ID")) }
    var expandedIndex by remember { mutableStateOf(-1) }
    var showClearDialog by remember { mutableStateOf(false) }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Hapus riwayat?") },
            text = { Text("Semua catatan dihapus.") },
            confirmButton = {
                TextButton(onClick = { showClearDialog = false; onClear() }) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Batal") }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (entries.isEmpty()) {
            PlaEmptyState("Belum ada riwayat")
        } else {
            LazyColumn(modifier = Modifier.weight(1f)) {
                itemsIndexed(entries) { index, e ->
                    val passed = e.result == "TERINSTAL" ||
                        (e.result == "DIPERIKSA" && e.riskLevel == "Aman")
                    val resultWord = when (e.result) {
                        "TERINSTAL" -> "Terpasang"
                        "DIPERIKSA" -> "Diperiksa"
                        "DIBATALKAN" -> "Dibatalkan"
                        "GAGAL" -> "Gagal"
                        else -> e.result
                    }
                    val statusWord = if (passed) "HIJAU" else "MERAH"
                    val subtitle = "$statusWord, ${e.riskLevel} ${e.riskScore} dari 100, $resultWord"
                    val date = fmt.format(Date(e.timestampMillis))
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = PlaSpacing.menuRow)
                                .semantics(mergeDescendants = true) {
                                    contentDescription = e.appName
                                    stateDescription = "$subtitle, $date"
                                    role = Role.Button
                                }
                                .clickable(
                                    onClickLabel = if (expandedIndex == index) {
                                        "Tutup detail ${e.appName}"
                                    } else {
                                        "Lihat detail ${e.appName}"
                                    }
                                ) {
                                    expandedIndex = if (expandedIndex == index) -1 else index
                                }
                                .padding(vertical = PlaSpacing.s),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (passed) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.errorContainer
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (passed) PlaIcons.Check else PlaIcons.Warning,
                                    contentDescription = null,
                                    tint = if (passed) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    },
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(Modifier.width(PlaSpacing.m))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    e.appName,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                date,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (expandedIndex == index) {
                            Column(modifier = Modifier.padding(start = 56.dp)) {
                                PlaInfoRow("Paket", e.packageName)
                                PlaHairline(insetStart = false)
                                PlaInfoRow("Versi", e.versionName ?: "-")
                                PlaHairline(insetStart = false)
                                PlaInfoRow("Jalur", e.installMethod)
                                PlaHairline(insetStart = false)
                                PlaInfoRow("SHA-256", e.sha256.take(16) + "…")
                            }
                        }
                    }
                    if (index < entries.lastIndex) PlaHairline()
                }
            }
            Spacer(Modifier.height(PlaSpacing.m))
            PlaSecondaryButton(
                "Hapus riwayat",
                onClick = { showClearDialog = true },
                icon = PlaIcons.Trash
            )
            Spacer(Modifier.height(PlaSpacing.m))
        }
    }
}

@Composable
private fun InstalledScreen(
    apps: List<InstalledAppInfo>,
    isLoading: Boolean,
    error: String?,
    message: String?,
    selected: InstalledAppInfo?,
    onSelect: (InstalledAppInfo) -> Unit,
    onRefresh: () -> Unit,
    onOpenApp: (InstalledAppInfo) -> Unit
) {
    if (selected != null) {
        InstalledDetailScreen(app = selected, message = message, onOpenApp = onOpenApp)
        return
    }
    Column(modifier = Modifier.fillMaxSize()) {
        if (isLoading) {
            Spacer(Modifier.height(PlaSpacing.m))
            PlaLoading("Memuat aplikasi terpasang")
        }
        error?.let { PlaMessage(it, isError = true) }
        message?.let { PlaMessage(it, isError = true) }
        if (!isLoading && error == null && apps.isEmpty()) {
            PlaEmptyState("Belum ada aplikasi pengguna")
        } else if (!isLoading && error == null) {
            val problemCount = apps.count { !it.isHealthy }
            PlaStatusBanner(
                status = if (problemCount == 0) PlaStatus.HIJAU else PlaStatus.MERAH,
                title = if (problemCount == 0) "Semua sehat" else "$problemCount perlu diperiksa",
                message = "${apps.size} aplikasi pengguna",
                announce = true
            )
            Spacer(Modifier.height(PlaSpacing.s))
            LazyColumn(modifier = Modifier.weight(1f)) {
                itemsIndexed(apps) { index, app ->
                    val statusWord = if (app.isHealthy) "HIJAU, sehat" else "MERAH, perlu diperiksa"
                    val subtitle = "${app.versionName ?: "-"}, ${app.installSourceLabel}"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = PlaSpacing.menuRow)
                            .semantics(mergeDescendants = true) {
                                contentDescription = app.appName
                                stateDescription = "$subtitle, $statusWord"
                                role = Role.Button
                                if (app.canLaunch) {
                                    customActions = listOf(
                                        CustomAccessibilityAction(
                                            "Buka ${app.appName}"
                                        ) { onOpenApp(app); true }
                                    )
                                }
                            }
                            .clickable(
                                onClickLabel = "Lihat detail ${app.appName}"
                            ) { onSelect(app) }
                            .padding(vertical = PlaSpacing.s),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    if (app.isHealthy) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.errorContainer
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                app.appName.firstOrNull()?.uppercase() ?: "?",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (app.isHealthy) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onErrorContainer
                                }
                            )
                        }
                        Spacer(Modifier.width(PlaSpacing.m))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                app.appName,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            PlaIcons.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (index < apps.lastIndex) PlaHairline()
                }
            }
        }
        Spacer(Modifier.height(PlaSpacing.m))
        PlaSecondaryButton("Muat ulang", onRefresh, enabled = !isLoading, icon = PlaIcons.Refresh)
        Spacer(Modifier.height(PlaSpacing.m))
    }
}

@Composable
private fun InstalledDetailScreen(
    app: InstalledAppInfo,
    message: String?,
    onOpenApp: (InstalledAppInfo) -> Unit
) {
    val fmt = remember { SimpleDateFormat("dd MMM yyyy HH:mm", Locale("id", "ID")) }
    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            PlaStatusBanner(
                status = if (app.isHealthy) PlaStatus.HIJAU else PlaStatus.MERAH,
                title = if (app.isHealthy) "Sehat" else "Perlu diperiksa",
                message = if (app.isHealthy) "Aktif dan bisa dibuka"
                else "Baca alasan di bawah"
            )

            PlaSectionTitle("Alasan")
            app.healthReasons.forEachIndexed { index, reason ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = PlaSpacing.touchMin)
                        .semantics(mergeDescendants = true) { contentDescription = reason }
                        .padding(vertical = PlaSpacing.s),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    Spacer(Modifier.width(PlaSpacing.m))
                    Text(reason, style = MaterialTheme.typography.bodyLarge)
                }
                if (index < app.healthReasons.lastIndex) PlaHairline(insetStart = false)
            }

            PlaSectionTitle("Aplikasi")
            PlaInfoRow("Nama", app.appName)
            PlaHairline(insetStart = false)
            PlaInfoRow("Paket", app.packageName)
            PlaHairline(insetStart = false)
            PlaInfoRow("Versi", "${app.versionName ?: "-"} (${app.versionCode})")
            PlaHairline(insetStart = false)
            PlaStateRow("Aktif", app.isEnabled, "Ya", "Tidak")
            PlaHairline(insetStart = false)
            PlaStateRow("Bisa dibuka", app.canLaunch, "Ya", "Tidak")

            PlaSectionTitle("Pemasangan")
            PlaInfoRow("Sumber", app.installSourceLabel)
            PlaHairline(insetStart = false)
            PlaInfoRow("Paket installer", app.installSourcePackage ?: "Tidak diketahui")
            PlaHairline(insetStart = false)
            PlaInfoRow("Dipasang", fmt.format(Date(app.firstInstallTimeMillis)))
            PlaHairline(insetStart = false)
            PlaInfoRow("Diperbarui", fmt.format(Date(app.lastUpdateTimeMillis)))
            PlaHairline(insetStart = false)
            PlaInfoRow("Tanda tangan", app.signerInfo)

            PermissionSection(app.permissions, app.dangerousCount)
            Spacer(Modifier.height(PlaSpacing.l))
        }
        message?.let { PlaMessage(it, isError = true) }
        if (app.canLaunch) {
            PlaPrimaryButton(
                "Buka aplikasi",
                onClick = { onOpenApp(app) },
                icon = PlaIcons.Open
            )
            Spacer(Modifier.height(PlaSpacing.m))
        }
    }
}

/**
 * Layar Sambungan ADB (tanpa Shizuku). Semua aksi jaringan dipanggil
 * lewat lambda dari PlaInstallerApp dan berjalan di benang latar;
 * layar ini hanya menampilkan status dan tindakan.
 */
@Composable
private fun AdbScreen(
    status: AdbStatus,
    isBusy: Boolean,
    message: String?,
    pairCode: String,
    onPairCodeChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onOpenWirelessSettings: () -> Unit,
    onEnableWireless: () -> Unit,
    onShowCodeNotification: () -> Unit,
    onPair: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onGrantSecure: () -> Unit,
    onStartPairingService: () -> Unit
) {
    val ready = status.connected && status.paired
    // Baris tindakan tidak jalan selagi proses ADB berjalan.
    val guard: (() -> Unit) -> () -> Unit = { action -> { if (!isBusy) action() } }
    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            PlaStatusBanner(
                status = if (ready) PlaStatus.HIJAU else PlaStatus.MERAH,
                title = if (ready) "ADB tersambung" else "ADB belum tersambung",
                message = if (ready) "Pemasangan dicatat jalur ADB"
                else "Pasangkan kode, lalu sambungkan"
            )

            PlaSectionTitle("Status")
            PlaStateRow("Opsi pengembang", status.devOptionsOn, "Aktif", "Belum aktif")
            PlaHairline()
            PlaStateRow("Debugging nirkabel", status.wirelessDebugOn, "Aktif", "Belum aktif")
            PlaHairline()
            PlaStateRow("Berpasangan", status.paired, "Ya", "Belum")
            PlaHairline()
            PlaStateRow("Tersambung", status.connected, "Ya", "Belum")
            PlaHairline()
            PlaStateRow("Izin secure", status.secureGranted, "Diberikan", "Belum diberikan")
            if (status.lastError.isNotEmpty()) {
                PlaMessage("Catatan: ${status.lastError}", isError = true)
            }

            PlaSectionTitle("Langkah pairing")
            PlaInfoRow("Langkah 1", "Buka Debugging Nirkabel")
            PlaHairline(insetStart = false)
            PlaInfoRow("Langkah 2", "Ketuk sambungkan dengan kode")
            PlaHairline(insetStart = false)
            PlaInfoRow("Langkah 3", "Ketik kode 6 angka di bawah")

            Spacer(Modifier.height(PlaSpacing.m))
            OutlinedTextField(
                value = pairCode,
                onValueChange = onPairCodeChange,
                label = { Text("Kode 6 angka") },
                supportingText = { Text("Dari jendela penyambungan") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth()
            )
            if (isBusy) {
                Spacer(Modifier.height(PlaSpacing.m))
                PlaLoading("Proses ADB berjalan")
            }
            message?.let { PlaMessage(it) }

            PlaSectionTitle("Penyambungan")
            PlaMenuRow(
                PlaIcons.Plug, "Buka Debugging Nirkabel", "Di Pengaturan HP",
                onClickLabel = "Buka Debugging Nirkabel di Pengaturan",
                onClick = guard(onOpenWirelessSettings)
            )
            PlaHairline()
            PlaMenuRow(
                PlaIcons.Key, "Kolom kode di notifikasi", "Ketik tanpa keluar layar kode",
                onClickLabel = "Tampilkan kolom kode di notifikasi",
                onClick = guard(onShowCodeNotification)
            )
            PlaHairline()
            PlaMenuRow(
                PlaIcons.Refresh, "Pasangkan di latar", "Lewat layanan latar",
                onClickLabel = "Pasangkan ADB di latar",
                onClick = guard(onStartPairingService)
            )

            PlaSectionTitle("Sambungan")
            PlaMenuRow(PlaIcons.Check, "Sambungkan", "Ke ADB HP ini", onClickLabel = "Sambungkan ke ADB", onClick = guard(onConnect))
            PlaHairline()
            PlaMenuRow(PlaIcons.Unlink, "Putuskan", "Putus sambungan ADB", onClickLabel = "Putuskan sambungan ADB", onClick = guard(onDisconnect))
            PlaHairline()
            PlaMenuRow(PlaIcons.Refresh, "Muat ulang status", null, onClickLabel = "Muat ulang status ADB", onClick = guard(onRefresh))

            PlaSectionTitle("Lainnya")
            PlaMenuRow(
                PlaIcons.Key, "Beri izin secure", "WRITE_SECURE_SETTINGS",
                onClickLabel = "Beri izin secure",
                onClick = guard(onGrantSecure)
            )
            PlaHairline()
            PlaMenuRow(
                PlaIcons.Plug, "Aktifkan debugging", "Nyalakan debugging nirkabel",
                onClickLabel = "Aktifkan debugging nirkabel",
                onClick = guard(onEnableWireless)
            )
            Spacer(Modifier.height(PlaSpacing.l))
        }

        PlaPrimaryButton(
            text = if (!status.paired) "Pasangkan" else "Sambungkan",
            onClick = if (!status.paired) onPair else onConnect,
            enabled = !isBusy && (status.paired || pairCode.length == 6),
            icon = PlaIcons.Plug
        )
        Spacer(Modifier.height(PlaSpacing.m))
    }
}
