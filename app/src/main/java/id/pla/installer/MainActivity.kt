package id.pla.installer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import id.pla.installer.data.HistoryStore
import id.pla.installer.installer.PackageInstallerHelper
import id.pla.installer.model.HistoryEntry
import id.pla.installer.model.InstalledAppInfo
import id.pla.installer.model.RiskLevel
import id.pla.installer.model.SecurityReport
import id.pla.installer.security.ApkAnalyzer
import id.pla.installer.security.InstalledAppsChecker
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class Screen { HOME, REPORT, HISTORY, INSTALLED }

class MainActivity : ComponentActivity() {

    private var onInstallStatus: ((String) -> Unit)? = null

    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)
            val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
            val text = when (status) {
                PackageInstaller.STATUS_SUCCESS -> "Instalasi berhasil."
                PackageInstaller.STATUS_FAILURE -> "Instalasi gagal: ${msg ?: "tidak diketahui"}"
                PackageInstaller.STATUS_FAILURE_ABORTED -> "Instalasi dibatalkan pengguna."
                PackageInstaller.STATUS_FAILURE_BLOCKED -> "Instalasi diblokir sistem: ${msg ?: ""}"
                PackageInstaller.STATUS_FAILURE_CONFLICT -> "Instalasi konflik (paket sudah ada / tanda tangan berbeda)."
                PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "APK tidak kompatibel dengan perangkat ini."
                PackageInstaller.STATUS_FAILURE_INVALID -> "APK tidak valid: ${msg ?: ""}"
                PackageInstaller.STATUS_FAILURE_STORAGE -> "Penyimpanan tidak cukup."
                PackageInstaller.STATUS_PENDING_USER_ACTION -> "Menunggu persetujuan Anda di layar sistem…"
                else -> "Status instalasi: $status ${msg ?: ""}"
            }
            onInstallStatus?.invoke(text)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ContextCompat.registerReceiver(
            this, statusReceiver,
            IntentFilter(PackageInstallerHelper.ACTION_STATUS),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        setContent { PlaInstallerApp(onInstallStatusSetter = { onInstallStatus = it }) }
    }

    override fun onDestroy() {
        try { unregisterReceiver(statusReceiver) } catch (_: Exception) { }
        super.onDestroy()
    }
}

@Composable
fun PlaInstallerApp(onInstallStatusSetter: ((String) -> Unit) -> Unit) {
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

    // Muat daftar aplikasi terinstal di thread latar, lalu tampilkan layar Aplikasi Terinstal.
    val loadInstalledApps: () -> Unit = {
        isLoadingInstalled = true
        installedError = null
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
                    installedError = "Gagal memuat daftar aplikasi: ${e.message}"
                }
            }
        }.start()
    }

    onInstallStatusSetter { msg ->
        installMessage = msg
        val r = report
        if (r != null) {
            val result = when {
                msg.startsWith("Instalasi berhasil") -> "TERINSTAL"
                msg.startsWith("Instalasi dibatalkan") -> "DIBATALKAN"
                msg.startsWith("Instalasi gagal") || msg.startsWith("Instalasi diblokir") ||
                    msg.startsWith("Instalasi konflik") -> "GAGAL"
                else -> null
            }
            if (result != null) {
                historyStore.add(
                    HistoryEntry(
                        packageName = r.packageName, appName = r.appName,
                        versionName = r.versionName, sha256 = r.sha256,
                        riskLevel = r.riskLevel.label, riskScore = r.riskScore,
                        timestampMillis = System.currentTimeMillis(), result = result
                    )
                )
                history = historyStore.load()
            }
        }
    }

    // Pemilih file APK lewat Storage Access Framework (OpenDocument).
    val pickApk = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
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
                    screen = Screen.REPORT
                }
            } catch (e: Exception) {
                (context as? ComponentActivity)?.runOnUiThread {
                    isAnalyzing = false
                    error = "Gagal memeriksa APK: ${e.message}"
                }
            }
        }.start()
    }

    // Minta izin instalasi (REQUEST_INSTALL_PACKAGES) bila belum ada.
    val requestInstallPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { /* kembali dari Settings; dicek ulang saat tombol Instal ditekan */ }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("PLA Installer", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { history = historyStore.load(); screen = Screen.HISTORY }) {
                        Text("Riwayat")
                    }
                }
                Spacer(Modifier.height(8.dp))
                when (screen) {
                    Screen.HOME -> HomeScreen(
                        isAnalyzing = isAnalyzing,
                        error = error,
                        canInstall = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            context.packageManager.canRequestPackageInstalls()
                        } else true,
                        onPick = { pickApk.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) },
                        onHistory = { history = historyStore.load(); screen = Screen.HISTORY },
                        onInstalled = { loadInstalledApps() }
                    )
                    Screen.REPORT -> report?.let { rep ->
                        ReportScreen(
                            report = rep,
                            installMessage = installMessage,
                            onBack = { screen = Screen.HOME },
                            onInstall = {
                                val file = cachedFile ?: return@ReportScreen
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                                    !context.packageManager.canRequestPackageInstalls()
                                ) {
                                    Toast.makeText(context, "Aktifkan dulu 'Izinkan instalasi dari sumber ini' di Pengaturan.", Toast.LENGTH_LONG).show()
                                    requestInstallPermission.launch(
                                        Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                                            .setData(Uri.parse("package:${context.packageName}"))
                                    )
                                    return@ReportScreen
                                }
                                installMessage = "Memulai instalasi… ikuti layar persetujuan sistem."
                                try {
                                    installer.installWithSession(file)
                                } catch (e: Exception) {
                                    // Fallback: Intent ACTION_VIEW + FileProvider.
                                    installMessage = "PackageInstaller gagal (${e.message}), memakai jalur Intent."
                                    try {
                                        context.startActivity(installer.installWithIntent(file))
                                    } catch (e2: Exception) {
                                        installMessage = "Instalasi gagal dimulai: ${e2.message}"
                                    }
                                }
                            }
                        )
                    }
                    Screen.HISTORY -> HistoryScreen(
                        entries = history,
                        onBack = { screen = Screen.HOME },
                        onClear = { historyStore.clear(); history = emptyList() }
                    )
                    Screen.INSTALLED -> InstalledScreen(
                        apps = installedApps,
                        isLoading = isLoadingInstalled,
                        error = installedError,
                        selected = selectedInstalledApp,
                        onSelect = { selectedInstalledApp = it },
                        onBackToList = { selectedInstalledApp = null },
                        onBack = { screen = Screen.HOME },
                        onRefresh = { loadInstalledApps() },
                        onOpenApp = { app ->
                            val launch = context.packageManager.getLaunchIntentForPackage(app.packageName)
                            if (launch != null) {
                                context.startActivity(launch)
                            } else {
                                Toast.makeText(context, "Aplikasi tidak bisa dibuka.", Toast.LENGTH_LONG).show()
                            }
                        }
                    )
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

/**
 * Indikator status — arti warna (sama di semua layar):
 * - HIJAU = sudah lolos pemeriksaan, siap diinstal / diunduh.
 * - MERAH = ada masalah / belum lolos pemeriksaan, harus diperbaiki dulu.
 */
@Composable
private fun StatusBanner(passed: Boolean, title: String, message: String) {
    val bg = if (passed) Color(0xFF2E7D32) else Color(0xFFC62828)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = bg)
    ) {
        Row(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Titik status besar, mudah dilihat seperti lampu lalu lintas.
            Box(
                modifier = Modifier.size(20.dp).background(Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (passed) "✓" else "!",
                    color = bg, fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    (if (passed) "● HIJAU — " else "● MERAH — ") + title,
                    color = Color.White, fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(message, color = Color.White, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/**
 * Baris menu ala WhatsApp: satu kolom sendiri, area sentuh besar (min. 64dp),
 * judul + keterangan, bisa ditekan di seluruh baris.
 */
@Composable
private fun MenuRow(title: String, subtitle: String, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(56.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Color.Gray)
            }
            Text("›", style = MaterialTheme.typography.headlineMedium, color = Color.Gray)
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
    onInstalled: () -> Unit
) {
    // Setiap menu punya kolomnya sendiri, tombol besar dan mudah ditekan (ala WhatsApp).
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Kolom 1 — Status izin instalasi.
        StatusBanner(
            passed = canInstall,
            title = if (canInstall) "Siap Diinstal" else "Belum Lolos",
            message = if (canInstall) {
                "Izin instalasi dari sumber ini sudah aktif."
            } else {
                "Izin instalasi belum aktif — harus diperbaiki dulu di Pengaturan."
            }
        )
        // Kolom 2 — Pilih APK.
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("1. Pilih File APK", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Aplikasi akan memeriksa APK dulu sebelum memasang: SHA-256, nama paket & versi, " +
                        "daftar izin berbahaya, tanda tangan, dan perbandingan versi.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Button(
                    onClick = onPick, enabled = !isAnalyzing,
                    modifier = Modifier.fillMaxWidth().height(64.dp)
                ) {
                    Text(if (isAnalyzing) "Memeriksa…" else "Pilih File APK", style = MaterialTheme.typography.titleMedium)
                }
                if (isAnalyzing) CircularProgressIndicator()
                error?.let { Text(it, color = Color.Red) }
            }
        }
        // Kolom 3 — Riwayat.
        MenuRow(
            title = "2. Riwayat",
            subtitle = "Lihat hasil pemeriksaan dan instalasi sebelumnya",
            onClick = onHistory
        )
        // Kolom 4 — Aplikasi Terinstal.
        MenuRow(
            title = "3. Aplikasi Terinstal",
            subtitle = "Periksa aplikasi yang sudah terpasang: versi, sumber, izin, dan status sehatnya",
            onClick = onInstalled
        )
        // Kolom 5 — Perlindungan.
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Perlindungan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("• Installer memakai PackageInstaller resmi dari Android.", style = MaterialTheme.typography.bodyMedium)
                Text("• Setiap instalasi selalu minta persetujuan Anda di layar sistem — tidak ada instalasi diam-diam.", style = MaterialTheme.typography.bodyMedium)
                Text("• APK selalu diperiksa dulu: SHA-256, izin berbahaya, tanda tangan, dan versi.", style = MaterialTheme.typography.bodyMedium)
                Text("• Sumber instalasi selalu ditampilkan apa adanya: Play Store, PLA Installer, atau sumber lain.", style = MaterialTheme.typography.bodyMedium)
                Text("• Nama installer tetap PLA Installer, tidak diubah menjadi Play Store. Sumber paket saat instalasi ditandai STORE (Android 12 ke atas), karena PLA Installer memang bertindak sebagai toko.", style = MaterialTheme.typography.bodyMedium)
            }
        }
        // Kolom 6 — Arti warna status.
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Arti Warna Status", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("● HIJAU — sudah lolos pemeriksaan, siap diinstal / diunduh.", style = MaterialTheme.typography.bodyMedium)
                Text("● MERAH — ada masalah / belum lolos, harus diperbaiki dulu.", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "Catatan: aplikasi ini bukan antivirus. Instalasi tetap membutuhkan " +
                        "persetujuan Anda di layar sistem Android.",
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray
                )
            }
        }
    }
}

@Composable
private fun ReportScreen(
    report: SecurityReport,
    installMessage: String?,
    onBack: () -> Unit,
    onInstall: () -> Unit
) {
    var confirmed by remember { mutableStateOf(false) }
    val needsExplicitConfirm = report.riskLevel == RiskLevel.BERISIKO ||
        report.permissions.any { it.isDangerous && it.name.contains("ACCESSIBILITY") } ||
        report.riskScore >= 50
    val canInstall = !needsExplicitConfirm || confirmed
    val levelColor = when (report.riskLevel) {
        RiskLevel.AMAN -> Color(0xFF2E7D32)
        RiskLevel.HATI_HATI -> Color(0xFFEF6C00)
        RiskLevel.BERISIKO -> Color(0xFFC62828)
    }

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Indikator status utama: HIJAU = lolos & siap diinstal, MERAH = belum lolos, harus diperbaiki.
        StatusBanner(
            passed = report.riskLevel == RiskLevel.AMAN,
            title = if (report.riskLevel == RiskLevel.AMAN) "Lolos — Siap Diinstal" else "Belum Lolos — Harus Diperbaiki",
            message = if (report.riskLevel == RiskLevel.AMAN) {
                "APK ini lolos pemeriksaan keamanan dan siap diinstal."
            } else {
                "APK ini belum lolos pemeriksaan. Baca alasan di bawah dan perbaiki dulu sebelum memasang."
            }
        )
        Card(colors = CardDefaults.cardColors(containerColor = levelColor.copy(alpha = 0.15f))) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    "Skor Risiko: ${report.riskScore}/100 — ${report.riskLevel.label}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold, color = levelColor
                )
                report.reasons.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
            }
        }
        if (needsExplicitConfirm) {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEBEE))) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "PERINGATAN TEGAS: APK ini meminta izin sangat berbahaya atau skor risikonya tinggi.",
                        fontWeight = FontWeight.Bold, color = Color(0xFFC62828)
                    )
                    Text(
                        "Jangan lanjutkan bila Anda tidak mengenal sumber APK ini. " +
                            "Centang di bawah ini hanya bila Anda benar-benar yakin dan memahami risikonya.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = confirmed, onCheckedChange = { confirmed = it })
                        Text("Saya memahami risikonya dan tetap ingin memasang APK ini.")
                    }
                }
            }
        }
        InfoCard("Aplikasi", "${report.appName}\nPaket: ${report.packageName}\nVersi: ${report.versionName ?: "-"} (${report.versionCode})\nFile: ${report.fileName} (${report.fileSizeBytes / 1024} KB)")
        InfoCard("SHA-256", report.sha256)
        InfoCard("Tanda tangan", report.signerInfo)
        InfoCard(
            "Aplikasi terinstal",
            if (report.comparison.isInstalled)
                "Sudah terinstal: ${report.comparison.installedVersionName} (${report.comparison.installedVersionCode}) — APK ini: ${report.comparison.comparison}"
            else "Belum terinstal di perangkat ini."
        )
        Text("Izin yang diminta (${report.permissions.size}, berbahaya: ${report.dangerousCount})", fontWeight = FontWeight.Bold)
        if (report.permissions.isEmpty()) {
            Text("Tidak ada izin yang diminta.", style = MaterialTheme.typography.bodySmall)
        } else {
            report.permissions.forEach { p ->
                Card(colors = CardDefaults.cardColors(
                    containerColor = if (p.isDangerous) Color(0xFFFFF3E0) else Color(0xFFF5F5F5)
                )) {
                    Column(Modifier.padding(10.dp)) {
                        Text(
                            (if (p.isDangerous) "⚠ " else "") + p.name,
                            style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold
                        )
                        if (p.isDangerous) Text(p.riskExplanation, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        installMessage?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        Button(
            onClick = onInstall, enabled = canInstall,
            modifier = Modifier.fillMaxWidth().height(64.dp),
            colors = ButtonDefaults.buttonColors(containerColor = levelColor)
        ) {
            Text(
                if (canInstall) "Instal Sekarang" else "Centang peringatan dulu untuk menginstal",
                style = MaterialTheme.typography.titleMedium
            )
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Pilih APK Lain") }
    }
}

@Composable
private fun InfoCard(title: String, body: String) {
    Card {
        Column(Modifier.padding(12.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(body, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun HistoryScreen(
    entries: List<HistoryEntry>,
    onBack: () -> Unit,
    onClear: () -> Unit
) {
    val fmt = remember { SimpleDateFormat("dd MMM yyyy HH:mm", Locale("id", "ID")) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Riwayat Pemeriksaan & Instalasi", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (entries.isEmpty()) {
            Text("Belum ada riwayat.")
        } else {
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(entries) { e ->
                    // Titik status: HIJAU = lolos/terinstal, MERAH = bermasalah/gagal.
                    val entryPassed = e.result == "TERINSTAL" ||
                        (e.result == "DIPERIKSA" && e.riskLevel == "Aman")
                    val entryColor = if (entryPassed) Color(0xFF2E7D32) else Color(0xFFC62828)
                    Card {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier.size(16.dp).background(entryColor, CircleShape)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("${e.appName} (${e.packageName})", fontWeight = FontWeight.Bold)
                                Text(
                                    (if (entryPassed) "● HIJAU — Lolos" else "● MERAH — Bermasalah") +
                                        " • ${e.riskLevel} (${e.riskScore}/100) • ${e.result}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text("Versi: ${e.versionName ?: "-"}")
                                Text("SHA-256: ${e.sha256.take(16)}…")
                                Text(fmt.format(Date(e.timestampMillis)), style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                            }
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f).height(56.dp)) { Text("Kembali") }
            OutlinedButton(onClick = onClear, modifier = Modifier.weight(1f).height(56.dp)) { Text("Hapus Riwayat") }
        }
    }
}

@Composable
private fun InstalledScreen(
    apps: List<InstalledAppInfo>,
    isLoading: Boolean,
    error: String?,
    selected: InstalledAppInfo?,
    onSelect: (InstalledAppInfo) -> Unit,
    onBackToList: () -> Unit,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenApp: (InstalledAppInfo) -> Unit
) {
    if (selected != null) {
        InstalledDetailScreen(
            app = selected,
            onBack = onBackToList,
            onOpenApp = onOpenApp
        )
        return
    }
    val fmt = remember { SimpleDateFormat("dd MMM yyyy HH:mm", Locale("id", "ID")) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Aplikasi Terinstal", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "Daftar aplikasi yang dipasang pengguna, bukan aplikasi sistem. " +
                "Ketuk satu aplikasi untuk melihat detailnya. Aplikasi biasa tidak bisa membaca " +
                "isi crash log aplikasi lain, jadi yang dicek adalah status aktif, bisa dibuka, " +
                "versi, sumber instalasi, tanda tangan, dan izin.",
            style = MaterialTheme.typography.bodySmall, color = Color.Gray
        )
        if (isLoading) {
            CircularProgressIndicator()
            Text("Memuat daftar aplikasi…", style = MaterialTheme.typography.bodyMedium)
        }
        error?.let { Text(it, color = Color.Red) }
        if (!isLoading && error == null && apps.isEmpty()) {
            Text("Belum ada aplikasi pengguna yang ditemukan.")
        } else if (!isLoading) {
            val problemCount = apps.count { !it.isHealthy }
            Text(
                "Total: ${apps.size} aplikasi • " +
                    if (problemCount == 0) "● HIJAU — semua sehat" else "● MERAH — $problemCount perlu diperiksa",
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold
            )
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(apps) { app ->
                    val dotColor = if (app.isHealthy) Color(0xFF2E7D32) else Color(0xFFC62828)
                    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = { onSelect(app) })) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier.size(16.dp).background(dotColor, CircleShape)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(app.appName, fontWeight = FontWeight.Bold)
                                Text(app.packageName, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "Versi: ${app.versionName ?: "-"} • Sumber: ${app.installSourceLabel} • " +
                                        if (app.isHealthy) "● HIJAU — Sehat" else "● MERAH — Perlu Diperiksa",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    "Diperbarui: ${fmt.format(Date(app.lastUpdateTimeMillis))}",
                                    style = MaterialTheme.typography.bodySmall, color = Color.Gray
                                )
                            }
                            Text("›", style = MaterialTheme.typography.headlineMedium, color = Color.Gray)
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f).height(56.dp)) { Text("Kembali") }
            OutlinedButton(onClick = onRefresh, modifier = Modifier.weight(1f).height(56.dp)) { Text("Muat Ulang") }
        }
    }
}

@Composable
private fun InstalledDetailScreen(
    app: InstalledAppInfo,
    onBack: () -> Unit,
    onOpenApp: (InstalledAppInfo) -> Unit
) {
    val fmt = remember { SimpleDateFormat("dd MMM yyyy HH:mm", Locale("id", "ID")) }
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        StatusBanner(
            passed = app.isHealthy,
            title = if (app.isHealthy) "Sehat" else "Perlu Diperiksa",
            message = if (app.isHealthy) {
                "Aplikasi ini aktif, bisa dibuka, dan tidak menunjukkan masalah yang bisa diamati."
            } else {
                "Aplikasi ini menunjukkan masalah. Baca alasan di bawah dan perbaiki dulu."
            }
        )
        Card {
            Column(Modifier.padding(16.dp)) {
                Text("Alasan penilaian", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                app.healthReasons.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
            }
        }
        InfoCard(
            "Aplikasi",
            "${app.appName}\nPaket: ${app.packageName}\nVersi: ${app.versionName ?: "-"} (${app.versionCode})"
        )
        InfoCard(
            "Instalasi",
            "Dipasang: ${fmt.format(Date(app.firstInstallTimeMillis))}\n" +
                "Terakhir diperbarui: ${fmt.format(Date(app.lastUpdateTimeMillis))}"
        )
        InfoCard(
            "Sumber instalasi (jujur, apa adanya)",
            "Sumber: ${app.installSourceLabel}\n" +
                "Paket installer: ${app.installSourcePackage ?: "tidak diketahui"}\n" +
                "Sumber ini dibaca dari sistem Android dan tidak diubah oleh aplikasi ini."
        )
        InfoCard(
            "Status",
            "Aktif: ${if (app.isEnabled) "Ya" else "Tidak — nonaktif"}\n" +
                "Bisa dibuka: ${if (app.canLaunch) "Ya" else "Tidak"}"
        )
        InfoCard("Tanda tangan", app.signerInfo)
        Text(
            "Izin yang diminta (${app.permissions.size}, berbahaya: ${app.dangerousCount})",
            fontWeight = FontWeight.Bold
        )
        if (app.permissions.isEmpty()) {
            Text("Tidak ada izin yang diminta.", style = MaterialTheme.typography.bodySmall)
        } else {
            app.permissions.forEach { p ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (p.isDangerous) Color(0xFFFFF3E0) else Color(0xFFF5F5F5)
                    )
                ) {
                    Column(Modifier.padding(10.dp)) {
                        Text(
                            (if (p.isDangerous) "⚠ " else "") + p.name,
                            style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold
                        )
                        if (p.isDangerous) Text(p.riskExplanation, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        if (app.canLaunch) {
            Button(
                onClick = { onOpenApp(app) },
                modifier = Modifier.fillMaxWidth().height(64.dp)
            ) {
                Text("Buka Aplikasi", style = MaterialTheme.typography.titleMedium)
            }
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Kembali ke Daftar") }
    }
}
