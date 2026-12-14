package id.pla.installer.security

/**
 * Peta permission berbahaya beserta penjelasan risikonya (bahasa Indonesia).
 * Bobot dipakai untuk skor risiko: 1 = sedang, 2 = tinggi, 3 = sangat berbahaya.
 */
object PermissionRisk {

    data class Risk(val weight: Int, val explanation: String)

    private val map: Map<String, Risk> = mapOf(
        "android.permission.READ_SMS" to Risk(3, "Membaca SMS, termasuk kode OTP"),
        "android.permission.RECEIVE_SMS" to Risk(3, "Mencegat SMS masuk dan kode verifikasi"),
        "android.permission.SEND_SMS" to Risk(3, "Mengirim SMS tanpa sepengetahuan Anda"),
        "android.permission.READ_CONTACTS" to Risk(3, "Membaca seluruh kontak"),
        "android.permission.WRITE_CONTACTS" to Risk(2, "Mengubah atau menghapus kontak"),
        "android.permission.RECORD_AUDIO" to Risk(3, "Merekam suara dari mikrofon"),
        "android.permission.CAMERA" to Risk(3, "Mengambil foto dan video"),
        "android.permission.ACCESS_FINE_LOCATION" to Risk(3, "Mengetahui lokasi persis Anda"),
        "android.permission.ACCESS_COARSE_LOCATION" to Risk(2, "Mengetahui perkiraan lokasi"),
        "android.permission.ACCESS_BACKGROUND_LOCATION" to Risk(3, "Melacak lokasi di latar belakang"),
        "android.permission.READ_EXTERNAL_STORAGE" to Risk(2, "Membaca berkas, foto, dan dokumen"),
        "android.permission.WRITE_EXTERNAL_STORAGE" to Risk(2, "Mengubah atau menghapus berkas"),
        "android.permission.READ_MEDIA_IMAGES" to Risk(2, "Membaca foto"),
        "android.permission.READ_MEDIA_VIDEO" to Risk(2, "Membaca video"),
        "android.permission.READ_MEDIA_AUDIO" to Risk(2, "Membaca berkas audio"),
        "android.permission.READ_CALL_LOG" to Risk(3, "Membaca riwayat panggilan"),
        "android.permission.CALL_PHONE" to Risk(3, "Menelepon tanpa konfirmasi"),
        "android.permission.PROCESS_OUTGOING_CALLS" to Risk(3, "Memantau panggilan keluar"),
        "android.permission.SYSTEM_ALERT_WINDOW" to Risk(3, "Menampilkan jendela di atas aplikasi lain"),
        "android.permission.BIND_ACCESSIBILITY_SERVICE" to Risk(3, "Membaca layar dan mengklik atas nama Anda"),
        "android.permission.BIND_DEVICE_ADMIN" to Risk(3, "Menjadi admin perangkat, sulit dihapus"),
        "android.permission.REQUEST_INSTALL_PACKAGES" to Risk(3, "Memasang aplikasi lain"),
        "android.permission.INSTALL_PACKAGES" to Risk(3, "Memasang aplikasi secara diam-diam"),
        "android.permission.READ_PHONE_STATE" to Risk(2, "Membaca nomor, IMEI, status panggilan"),
        "android.permission.BODY_SENSORS" to Risk(2, "Membaca sensor tubuh"),
        "android.permission.BLUETOOTH_CONNECT" to Risk(1, "Terhubung ke Bluetooth sekitar"),
        "android.permission.NFC" to Risk(1, "Memakai NFC jarak dekat"),
        "android.permission.USE_BIOMETRIC" to Risk(1, "Memakai sidik jari dan wajah"),
        "android.permission.POST_NOTIFICATIONS" to Risk(1, "Menampilkan notifikasi"),
        "android.permission.FOREGROUND_SERVICE" to Risk(1, "Berjalan di latar belakang"),
        "android.permission.WAKE_LOCK" to Risk(1, "Mencegah tidur, menguras baterai"),
        "android.permission.VIBRATE" to Risk(1, "Menggetarkan perangkat"),
        "android.permission.INTERNET" to Risk(1, "Mengakses internet, mengirim data"),
        "android.permission.ACCESS_NETWORK_STATE" to Risk(1, "Melihat status jaringan"),
        "android.permission.ACCESS_WIFI_STATE" to Risk(1, "Melihat Wi-Fi tersimpan")
    )

    fun lookup(permission: String): Risk? = map[permission]

    fun isDangerous(permission: String): Boolean = map.containsKey(permission)

    fun explanation(permission: String): String =
        map[permission]?.explanation
            ?: "Tidak masuk daftar berbahaya dikenal"
}
