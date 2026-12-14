plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "id.pla.installer"
    compileSdk = 34

    defaultConfig {
        applicationId = "id.pla.installer"
        minSdk = 26
        targetSdk = 34
        versionCode = System.getenv("PLA_VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = System.getenv("PLA_VERSION_NAME") ?: "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        getByName("debug") {
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
            enableV4Signing = true
        }
        // Kunci rilis TETAP yang sama dengan pla-Manager / TTS 2:
        // dibaca dari environment yang diisi workflow dari secret repo
        // (PLA_KEYSTORE_BASE64 didekode menjadi PLA_KEYSTORE_FILE di CI).
        // Bila env tidak ada, rilis jatuh ke kunci debug seperti dulu,
        // jadi build tidak pernah gagal hanya karena kunci belum ada.
        create("plaRelease") {
            val keystorePath = System.getenv("PLA_KEYSTORE_FILE")
            if (!keystorePath.isNullOrBlank()) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("PLA_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("PLA_KEY_ALIAS")
                keyPassword = System.getenv("PLA_KEY_PASSWORD") ?: System.getenv("PLA_KEYSTORE_PASSWORD")
            }
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
            enableV4Signing = true
        }
    }

    buildTypes {
        // Rilis compact: R8 membuang kode dan resource yang tidak
        // terpakai saja. Semua fitur dijaga proguard-rules.pro, jadi
        // tidak ada menu atau kemampuan yang hilang.
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (System.getenv("PLA_KEYSTORE_FILE").isNullOrBlank())
                signingConfigs.getByName("debug")
            else
                signingConfigs.getByName("plaRelease")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    // Uji semantik Standar Akses PLA berjalan di JVM (Robolectric)
    // di CI, tanpa emulator: pohon semantik yang sama yang dibaca
    // pembaca layar diperiksa sebelum rilis.
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
    lint {
        // Pemeriksaan aksesibilitas lint (label hilang dan kawan-
        // kawan) adalah syarat rilis, bukan saran.
        abortOnError = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    testImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.5")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.5")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.documentfile:documentfile:1.0.1")
    // Sambungan ADB saja (TANPA Shizuku): klien ADB bawaan ke HP sendiri
    // lewat debugging nirkabel, dan penyedia TLS yang dibutuhkannya.
    // Disalin dari pola pla-Manager (Pemisah Suara Mode Lanjutan).
    implementation("com.github.MuntashirAkon:libadb-android:3.1.1")
    implementation("org.conscrypt:conscrypt-android:2.5.3")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    testImplementation("junit:junit:4.13.2")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("org.robolectric:robolectric:4.13")
}

// Uji JVM (Robolectric) tidak boleh memuat conscrypt versi Android
// (pustaka native .so untuk HP) yang menimpa conscrypt JVM bawaan
// Robolectric dan gagal dengan UnsatisfiedLinkError. APK produksi
// tidak berubah: conscrypt-android tetap masuk aplikasi.
configurations.matching { it.name == "debugUnitTestRuntimeClasspath" }
    .configureEach {
        exclude(group = "org.conscrypt", module = "conscrypt-android")
    }
