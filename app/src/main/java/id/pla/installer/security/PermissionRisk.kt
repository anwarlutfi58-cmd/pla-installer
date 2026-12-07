package id.pla.installer.security

/**
 * Peta permission berbahaya beserta penjelasan risikonya (bahasa Indonesia).
 * Bobot dipakai untuk skor risiko: 1 = sedang, 2 = tinggi, 3 = sangat berbahaya.
 */
object PermissionRisk {

    data class Risk(val weight: Int, val explanation: String)

    private val map: Map<String, Risk> = mapOf(
        "android.permission.READ_SMS" to Risk(3, "Bisa membaca semua SMS, termasuk kode OTP dan pesan bank."),
        "android.permission.RECEIVE_SMS" to Risk(3, "Bisa mencegat SMS masuk, termasuk kode verifikasi."),
        "android.permission.SEND_SMS" to Risk(3, "Bisa mengirim SMS tanpa sepengetahuan Anda, berpotensi menimbulkan biaya."),
        "android.permission.READ_CONTACTS" to Risk(3, "Bisa membaca seluruh kontak Anda."),
        "android.permission.WRITE_CONTACTS" to Risk(2, "Bisa mengubah atau menghapus kontak Anda."),
        "android.permission.RECORD_AUDIO" to Risk(3, "Bisa merekam suara dari mikrofon kapan saja."),
        "android.permission.CAMERA" to Risk(3, "Bisa mengambil foto/video dari kamera."),
        "android.permission.ACCESS_FINE_LOCATION" to Risk(3, "Bisa mengetahui lokasi persis Anda secara real-time."),
        "android.permission.ACCESS_COARSE_LOCATION" to Risk(2, "Bisa mengetahui perkiraan lokasi Anda."),
        "android.permission.ACCESS_BACKGROUND_LOCATION" to Risk(3, "Bisa melacak lokasi Anda walau aplikasi tidak dibuka."),
        "android.permission.READ_EXTERNAL_STORAGE" to Risk(2, "Bisa membaca file di penyimpanan, termasuk foto dan dokumen."),
        "android.permission.WRITE_EXTERNAL_STORAGE" to Risk(2, "Bisa mengubah atau menghapus file di penyimpanan."),
        "android.permission.READ_MEDIA_IMAGES" to Risk(2, "Bisa membaca foto Anda."),
        "android.permission.READ_MEDIA_VIDEO" to Risk(2, "Bisa membaca video Anda."),
        "android.permission.READ_MEDIA_AUDIO" to Risk(2, "Bisa membaca file audio Anda."),
        "android.permission.READ_CALL_LOG" to Risk(3, "Bisa membaca riwayat panggilan Anda."),
        "android.permission.CALL_PHONE" to Risk(3, "Bisa melakukan panggilan telepon tanpa konfirmasi."),
        "android.permission.PROCESS_OUTGOING_CALLS" to Risk(3, "Bisa memantau dan mengubah panggilan keluar."),
        "android.permission.SYSTEM_ALERT_WINDOW" to Risk(3, "Bisa menampilkan jendela di atas aplikasi lain (rawan penipuan tampilan)."),
        "android.permission.BIND_ACCESSIBILITY_SERVICE" to Risk(3, "SANGAT BERBAHAYA: bisa membaca layar dan mengklik atas nama Anda."),
        "android.permission.BIND_DEVICE_ADMIN" to Risk(3, "Bisa menjadi admin perangkat dan sulit dihapus."),
        "android.permission.REQUEST_INSTALL_PACKAGES" to Risk(3, "Bisa memasang aplikasi lain tanpa melalui Play Store."),
        "android.permission.INSTALL_PACKAGES" to Risk(3, "Bisa memasang aplikasi lain secara diam-diam."),
        "android.permission.READ_PHONE_STATE" to Risk(2, "Bisa membaca nomor telepon, IMEI, dan status panggilan."),
        "android.permission.BODY_SENSORS" to Risk(2, "Bisa membaca data sensor tubuh (denyut jantung, dll)."),
        "android.permission.BLUETOOTH_CONNECT" to Risk(1, "Bisa terhubung ke perangkat Bluetooth di sekitar."),
        "android.permission.NFC" to Risk(1, "Bisa memakai NFC untuk transaksi/komunikasi jarak dekat."),
        "android.permission.USE_BIOMETRIC" to Risk(1, "Bisa memakai sidik jari / wajah untuk autentikasi."),
        "android.permission.POST_NOTIFICATIONS" to Risk(1, "Bisa menampilkan notifikasi."),
        "android.permission.FOREGROUND_SERVICE" to Risk(1, "Bisa berjalan di latar belakang."),
        "android.permission.WAKE_LOCK" to Risk(1, "Bisa mencegah perangkat tidur, menguras baterai."),
        "android.permission.VIBRATE" to Risk(1, "Bisa menggetarkan perangkat."),
        "android.permission.INTERNET" to Risk(1, "Bisa mengakses internet dan mengirim data."),
        "android.permission.ACCESS_NETWORK_STATE" to Risk(1, "Bisa melihat status jaringan."),
        "android.permission.ACCESS_WIFI_STATE" to Risk(1, "Bisa melihat jaringan Wi-Fi yang tersimpan.")
    )

    fun lookup(permission: String): Risk? = map[permission]

    fun isDangerous(permission: String): Boolean = map.containsKey(permission)

    fun explanation(permission: String): String =
        map[permission]?.explanation
            ?: "Izin ini tidak masuk daftar berbahaya yang dikenal, tetapi tetap perlu diperhatikan."
}
